#!/usr/bin/env python3
"""Manual, one-time Codespaces retirement of two reviewed experiments only.

No options: preview. --apply: require verified backup and interactive consent.
No scheduled cleanup. Do not change the pins to bypass a failed check.
"""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import sys
import tempfile

REPO = 'universalrp2003/RP-Android-Apps'
URL = f'https://github.com/{REPO}.git'
BACKUP = Path('continuity-backup-staging/rp-branches-20261212.bundle').absolute()
DAILY = 'arena/e0909660-rp-android-apps'
DAILY_SHA = '50ebb5b71a044939c53aa0a80ff4769ad48cebce'
EXPERIMENTS = {
    'arena/dca50fe3-rp-android-apps': '93850e0ead9140ae8223ec8658957bac0cb53951',
    'arena/2f924db3-rp-android-apps': 'e06b18953c43942a66c0f4a8e229b55715109b1f',
}
REPAIRS = '2f0c2c7b738e2a95057a2795dccf528c2514988b'
SNAPSHOT = {**EXPERIMENTS, DAILY: DAILY_SHA}


def run(*args):
    return subprocess.run(args, check=True, stdout=subprocess.PIPE, text=True).stdout.strip()


def api(path, query):
    return run('gh', 'api', '--hostname', 'github.com', '--paginate',
               f'repos/{REPO}{path}', '--jq', query).splitlines()


def remote():
    if api('', '[.id,.full_name,.default_branch] | @tsv') != [f'1418227699\t{REPO}\tmain']:
        raise ValueError('Unexpected repository or default branch')
    live = {}
    for row in api('/branches?per_page=100', '.[]|[.name,.commit.sha,.protected]|@tsv'):
        name, sha, protected = row.split('\t')
        if name in live:
            raise ValueError('Branch list changed during review')
        live[name] = (sha, protected)
    if 'main' not in live or DAILY not in live:
        raise ValueError('Missing main or Daily Collection. Check GitHub before continuing.')
    return live


def check_ready():
    live = remote()
    if live[DAILY][0] != DAILY_SHA or any(live.get(n) != (sha, 'false') for n, sha in EXPERIMENTS.items()):
        raise ValueError('A reviewed branch is missing, protected or changed. Stop and re-audit.')
    if run('git', 'rev-parse', 'HEAD') != live['main'][0]:
        raise ValueError('Use the latest main after the repair PR is merged')
    run('git', 'merge-base', '--is-ancestor', REPAIRS, 'HEAD')
    active = set(api('/pulls?state=open&per_page=100', '.[]|.head.ref,.base.ref'))
    for status in ('in_progress', 'queued', 'waiting', 'pending', 'requested'):
        active.update(api(f'/actions/runs?status={status}&per_page=100', '.workflow_runs[].head_branch // empty'))
    active.add(run('git', 'branch', '--show-current'))
    if active.intersection(EXPERIMENTS):
        raise ValueError('An experiment is active or in an open PR')
    return live['main'][0]


def require_workspace():
    if (os.getenv('CODESPACES') != 'true' or os.getenv('GITHUB_REPOSITORY') != REPO
            or run('git', 'branch', '--show-current') != 'main'
            or Path(run('git', 'rev-parse', '--show-toplevel')).resolve() != Path.cwd().resolve()
            or run('git', 'remote', 'get-url', '--push', '--all', 'origin').removesuffix('.git') != URL[:-4]):
        raise ValueError('Use the RP-Android-Apps Codespace terminal at repository root on main.')


def verify(path):
    # Verify against an empty repository: no local object can hide an incomplete bundle.
    expected = {'refs/archive/' + n: sha for n, sha in SNAPSHOT.items()}
    with tempfile.TemporaryDirectory() as tmp:
        run('git', 'init', '--bare', '-q', tmp)
        run('git', '-C', tmp, 'bundle', 'verify', str(path))
        actual = {}
        for row in run('git', '-C', tmp, 'bundle', 'unbundle', str(path)).splitlines():
            sha, ref = row.split()
            actual[ref] = sha
        if not expected.items() <= actual.items():
            raise ValueError('Archive does not contain the exact reviewed commits')
        run('git', '-C', tmp, 'fsck', '--no-progress', '--no-dangling', *actual.values())
    with path.open('rb') as f:
        digest = hashlib.sha256()
        for chunk in iter(lambda: f.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


def backup():
    # The downloaded December bundle already covers all three. In a fresh
    # Codespace restore-test a second, smaller snapshot of those same commits.
    if BACKUP.exists():
        return BACKUP
    path = BACKUP.with_name('rp-experiments-20261212.bundle')
    if not path.exists():
        run('git', 'check-ignore', '--', str(path))
        path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        with tempfile.TemporaryDirectory(dir=path.parent) as tmp:
            run('git', 'init', '--bare', '-q', tmp)
            specs = [f'refs/heads/{n}:refs/archive/{n}' for n in SNAPSHOT]
            run('git', '-C', tmp, 'fetch', '--no-tags', '--quiet', URL, *specs)
            staged = Path(tmp) / 'snapshot.bundle'
            run('git', '-C', tmp, 'bundle', 'create', str(staged), '--all')
            verify(staged)
            staged.chmod(0o600)
            os.link(staged, path)
    return path


def apply():
    require_workspace()
    if not sys.stdin.isatty():
        raise ValueError('Interactive terminal required')
    main_sha = check_ready()
    path = backup()
    digest = verify(path)
    print('Verified backup:', path, 'SHA-256:', digest)
    print('Confirm only if you still have your external RP-Backup.zip with both experiments.')
    phrase = 'RETIRE 2 EXPERIMENTS'
    if input(f'Type {phrase} to confirm, or Enter to cancel: ') != phrase:
        print('Cancelled. No deletion requested.')
        return
    require_workspace()
    if verify(path) != digest or check_ready() != main_sha:
        raise ValueError('Backup or branch list changed. Preview again.')
    leases = [f'--force-with-lease=refs/heads/{n}:{sha}' for n, sha in EXPERIMENTS.items()]
    deletes = [f':refs/heads/{n}' for n in EXPERIMENTS]
    subprocess.run(['git', 'push', '--atomic', '--no-follow-tags', '--porcelain', *leases,
                    'origin', *deletes], check=True)
    live = remote()
    if EXPERIMENTS.keys() & live.keys():
        raise ValueError('Some names are still present. Check the live list.')
    print(f'Confirmed {len(EXPERIMENTS)} names absent. {len(live)} branches remain. Daily Collection is present.')


def main():
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument('--apply', action='store_true')
    args = parser.parse_args()
    for name, sha in EXPERIMENTS.items():
        print('Retirement target:', name, sha)
    print('Keep main and', DAILY)
    if args.apply:
        apply()
    else:
        check_ready()
        print('Preview only; no changes.')


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, EOFError, KeyboardInterrupt, subprocess.CalledProcessError) as error:
        print(f'Stopped: {error}. Check the preview before retrying.', file=sys.stderr)
        sys.exit(1)
