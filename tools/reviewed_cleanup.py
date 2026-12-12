#!/usr/bin/env python3
"""RP Android Apps: frozen 12 Dec 2026 review. Default is a read-only preview.

From a GitHub Codespace on main: run --backup, save the bundle outside Codespaces,
then --apply 1 and --apply 2 separately. Neither phase targets Daily Collection,
main, the active review session or the two unmerged experiments. The bundle contains
private historical material. Do not publish it or commit it back to GitHub.
"""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile

REPO = 'universalrp2003/RP-Android-Apps'
URL = f'https://github.com/{REPO}.git'
BACKUP = Path('continuity-backup-staging/rp-branches-20261212.bundle').absolute()
DAILY = 'arena/e0909660-rp-android-apps'
KEEP = {DAILY, 'arena/dca50fe3-rp-android-apps', 'arena/2f924db3-rp-android-apps'}
CURRENT = 'arena/44a2db66-rp-android-apps'


def run(*args):
    return subprocess.run(args, check=True, stdout=subprocess.PIPE, text=True).stdout.strip()


def api(path, query):
    return run('gh', 'api', '--hostname', 'github.com', '--paginate',
               f'repos/{REPO}{path}', '--jq', query).splitlines()


def reviewed():
    rows = {}
    for row in REVIEW.splitlines():
        phase, name, sha = row.split()
        if (name in rows or name == CURRENT or phase not in ('1', '2', 'keep')
                or not re.fullmatch(r'arena/(?:[a-f0-9]{8}-rp-android-apps|d4fb2344-internetradio)', name)
                or not re.fullmatch('[0-9a-f]{40}', sha)):
            raise ValueError('Invalid review record')
        rows[name] = (sha, phase)
    if ({name for name, (_, phase) in rows.items() if phase == 'keep'} != KEEP or
            [sum(p == i for _, p in rows.values()) for i in ('1', '2')] != [38, 10]):
        raise ValueError('Incomplete or incorrect review list')
    return rows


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


def plan(phase):
    if phase not in ('1', '2'):
        raise ValueError('Unknown phase')
    rows = reviewed()
    live = remote()
    active = set(api('/pulls?state=open&per_page=100', '.[]|.head.ref,.base.ref'))
    for status in ('in_progress', 'queued', 'waiting', 'pending', 'requested'):
        active.update(api(f'/actions/runs?status={status}&per_page=100', '.workflow_runs[].head_branch // empty'))
    active.add(run('git', 'branch', '--show-current'))
    eligible = {}
    for name, (sha, group) in rows.items():
        if group != phase:
            continue
        if name in active or live.get(name) != (sha, 'false'):
            print('Skip (absent, active, protected or changed):', name)
        else:
            eligible[name] = sha
    return eligible


def require_workspace():
    if (os.getenv('CODESPACES') != 'true' or os.getenv('GITHUB_REPOSITORY') != REPO
            or run('git', 'branch', '--show-current') != 'main'
            or Path(run('git', 'rev-parse', '--show-toplevel')).resolve() != Path.cwd().resolve()
            or run('git', 'remote', 'get-url', '--push', '--all', 'origin').removesuffix('.git') != URL[:-4]):
        raise ValueError('Use the RP-Android-Apps Codespace terminal at repository root on main.')


def archive_refs():
    return {'refs/archive/' + name: sha for name, (sha, _) in reviewed().items()}


def verify(path):
    # Verify against an empty repository: no local object can hide an incomplete bundle.
    expected = archive_refs()
    with tempfile.TemporaryDirectory() as tmp:
        run('git', 'init', '--bare', '-q', tmp)
        run('git', '-C', tmp, 'bundle', 'verify', str(path))
        actual = {}
        for row in run('git', '-C', tmp, 'bundle', 'unbundle', str(path)).splitlines():
            sha, ref = row.split()
            actual[ref] = sha
        if actual != expected:
            raise ValueError('Archive does not contain the exact reviewed commits')
        run('git', '-C', tmp, 'fsck', '--no-progress', '--no-dangling', *actual.values())
    with path.open('rb') as f:
        digest = hashlib.sha256()
        for chunk in iter(lambda: f.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


def backup():
    if not BACKUP.exists():
        if run('git', 'check-ignore', '--', str(BACKUP)) == '':
            raise ValueError('Use ignored private staging')
        BACKUP.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        live = remote()
        if any(live.get(n, (None,))[0] != sha for n, (sha, _) in reviewed().items()):
            raise ValueError('A reviewed tip is missing or changed. Re-audit before creating a backup.')
        with tempfile.TemporaryDirectory(dir=BACKUP.parent) as tmp:
            run('git', 'init', '--bare', '-q', tmp)
            specs = ['refs/heads/' + n + ':refs/archive/' + n for n in reviewed()]
            run('git', '-C', tmp, 'fetch', '--no-tags', '--quiet', URL, *specs)
            staged = Path(tmp) / 'snapshot.bundle'
            run('git', '-C', tmp, 'bundle', 'create', str(staged), '--all')
            verify(staged)
            staged.chmod(0o600)
            os.link(staged, BACKUP)
    print('Verified 51 reviewed tips, including Daily Collection and both experiments.')
    print('SHA-256:', verify(BACKUP))
    print('Save a private copy outside Codespaces before proceeding:', BACKUP)


def check_phase(phase):
    if phase == '2':
        live = remote()
        if any(n in live for n, (_, p) in reviewed().items() if p == '1'):
            raise ValueError('Complete phase 1 first; do not override skipped changes.')
        listing = api('/git/trees/' + live['main'][0] + '?recursive=1',
                      'if .truncated then error("incomplete tree") else .tree[].path end')
        old = 'publish-weekly-money-1.1.yml'
        evidence = [p for p in listing if p.startswith('docs/archive/release-verification-2026-11/') and p.endswith('.json')]
        if '.github/workflows/' + old in listing or 'docs/archive/ci/' + old not in listing or len(evidence) < 5:
            raise ValueError('Wait until the retirement and receipt archive are on main.')


def apply(phase, targets):
    require_workspace()
    if not sys.stdin.isatty() or not targets:
        raise ValueError('No eligible targets or no interactive terminal')
    check_phase(phase)
    digest = verify(BACKUP)
    print('Backup:', BACKUP, 'SHA-256:', digest)
    print('Some branches have unmerged changes. Confirm only after saving the backup externally.')
    phrase = f'BACKED UP DELETE {len(targets)} PHASE {phase}'
    if input(f'Type {phrase} to confirm, or Enter to cancel: ') != phrase:
        print('Cancelled. No deletion requested.')
        return
    require_workspace()
    check_phase(phase)
    if verify(BACKUP) != digest or plan(phase) != targets:
        raise ValueError('Backup or branch list changed. Preview again.')
    leases = [f'--force-with-lease=refs/heads/{n}:{sha}' for n, sha in targets.items()]
    deletes = [f':refs/heads/{n}' for n in targets]
    subprocess.run(['git', 'push', '--atomic', '--no-follow-tags', '--porcelain', *leases,
                    'origin', *deletes], check=True)
    live = remote()
    if targets.keys() & live.keys():
        raise ValueError('Some names are still present. Check the live list.')
    print(f'Confirmed {len(targets)} names absent. {len(live)} branches remain. Daily Collection is present.')


def main():
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--backup', action='store_true')
    mode.add_argument('--apply', choices=['1', '2'])
    args = parser.parse_args()
    if args.backup:
        require_workspace()
        backup()
        return
    for phase in ([args.apply] if args.apply else ['1', '2']):
        targets = plan(phase)
        print(f'Phase {phase}: {len(targets)} eligible')
        for name, sha in targets.items():
            print(' ', name, sha[:12])
        if args.apply:
            apply(phase, targets)
    if not args.apply:
        print('Preview only. No branches deleted. Keep main, Daily Collection, current session and both experiments.')


REVIEW = """\
1 arena/05a52d45-rp-android-apps a1bae1cd6ed192cedc150fbd3c1da8bebfb497f4
1 arena/0d14de64-rp-android-apps 7bb87ccc963339184f22ecdc4d20a2b2a3f9d637
2 arena/172dd090-rp-android-apps fe6ffe6ebc175d8a68ce50b90443c9711b1ca202
1 arena/1bf15d77-rp-android-apps b0a32f2467ebd7925035a5b6ba01edecdc5d8320
1 arena/1c17a6e2-rp-android-apps 517216d4cd242229afad01ee2b2a687475942b41
1 arena/1d5058a9-rp-android-apps 0ea5bc89f6ef0e0f20ab638fc47faab726d006fd
1 arena/25b5c343-rp-android-apps 12d3b874b7752de8582149fa58e6c3df44086a0c
1 arena/2d496ad3-rp-android-apps 2ec368defa01716e9cb71609e5901885444f2830
keep arena/2f924db3-rp-android-apps e06b18953c43942a66c0f4a8e229b55715109b1f
1 arena/314c5ecc-rp-android-apps a92d4088125d9959ea0579d42c9b41aabfae8d12
1 arena/377705d8-rp-android-apps 6f6b8a17663c093a8ed729d7d06a6c581325b95b
1 arena/38d6db56-rp-android-apps e80bd1e87d599dd4ab5b080a5ad747894fd898ab
1 arena/3afa41eb-rp-android-apps 2874cdd4b94c0237470dca8b1e07fdbc5d526346
1 arena/3ed689fe-rp-android-apps f3e90711b1023bac7c5c858cc5f5c260af114034
1 arena/43450e74-rp-android-apps e828315cb752f80ad3e63eb8abbb3fa118f3bd6e
1 arena/4b520ab6-rp-android-apps 4ea23f1cf648362af2992120234d33d83f335529
1 arena/4dfa3a21-rp-android-apps 83750ea85d0be832454b03df117e21ab54966214
1 arena/5090b560-rp-android-apps 0c5fe34fbc19a598c6218531be6524f5b6056c96
1 arena/5642fac8-rp-android-apps 671f14a314b8a7b3916fc94a757a287d070d43a8
2 arena/5714b42a-rp-android-apps 249a706a5388a076cb6a5de50093e0754c2eee8a
1 arena/58c47797-rp-android-apps e8dacda5946c59048b35e750b552c2d55690e4c9
1 arena/5b3f10e0-rp-android-apps 5f9a25549684fe2a9ca290da2243d0152492b2a2
1 arena/5b7dbdfa-rp-android-apps f885e3a78cfc4feae0104e3798fc81c233aaf744
2 arena/67db566e-rp-android-apps 6e75d732c594feb3e17933121f28a85f6ddf795c
1 arena/6a9a32a4-rp-android-apps cde182e756c889b923efe3ddfdf280b3254b855b
1 arena/74fc0d89-rp-android-apps 642912a255c3e782bd06daf7cbf2f3bfaa59d636
1 arena/7b3fcf50-rp-android-apps 65e67e91629cec95284fff6bb742540a6f010fe2
1 arena/7b7dd467-rp-android-apps 8b0afa10eb570aed7a51ec11dd8e1a0f984892a4
2 arena/929c3918-rp-android-apps 67008980498ccafe0ec667f46e69d0eede6d27db
2 arena/9659e7ce-rp-android-apps 623529504546d610f726d10d06af042a56c0743d
1 arena/99613e25-rp-android-apps ac515a43d06489f7aee26c6dc320b5d2141432ef
1 arena/a2dfe5ca-rp-android-apps c7787f876e9fb667a22e33caee88d9bfc0a22cd5
2 arena/a37668f4-rp-android-apps 200522f8687b9902e337630a36a03ca3aea4156a
1 arena/a6a2fdd3-rp-android-apps 907601a77a03d74482761f3f63541c3a4ebfb46e
1 arena/aaa560d4-rp-android-apps ec4b02c042b6f70e61e369420a6c9bb58599963f
1 arena/ad072193-rp-android-apps 3b923a0f218b405d846e7891d8bba20420f56c30
1 arena/ae58b18b-rp-android-apps d95889c7e7f700253d6cbd5e6754301ca2b65f77
1 arena/b0ad87e2-rp-android-apps 8c68306999387db7977a5aec7d9ae13c1586ce0a
1 arena/b0b465b9-rp-android-apps 868b2484c8a98067201b0bcaeaea4832df4caea9
1 arena/c1f26e56-rp-android-apps 70b658ccebc6ce45e3909379f484cf8ddddea6cd
1 arena/c6aa42a2-rp-android-apps a5dae440f0c2373ab31abce6b4dad61bafaeb6cd
2 arena/d4f4c9b6-rp-android-apps 40b2a8c8aeb0ee0d0213fc7339f222f39c64b8de
1 arena/d4fb2344-internetradio 3df75aa7cd49fcb56b321a755f26f1d7979543d9
keep arena/dca50fe3-rp-android-apps 93850e0ead9140ae8223ec8658957bac0cb53951
1 arena/ded1e847-rp-android-apps 8b2dfd450fd76adf8e76a7680acc889f7647db74
keep arena/e0909660-rp-android-apps 50ebb5b71a044939c53aa0a80ff4769ad48cebce
2 arena/e319d5ab-rp-android-apps 5a1f5a0ab27b7fcd73f96adbc9f50a6d6c33f3fc
2 arena/e6ccb9f0-rp-android-apps b0e945651810e0f3d4b44ec56d68f0aafb9fc48d
2 arena/efc7db09-rp-android-apps 1ad32484a0301e62f1ae2c98ad47d5285df179c0
1 arena/fa6998d6-rp-android-apps f44da731177efb8c6328e7462764a15128ec5fde
1 arena/fd83520c-rp-android-apps 0d37b0f26bf2cc7fb2cea42de95819bb8625a0f1
"""

if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, EOFError, KeyboardInterrupt, subprocess.CalledProcessError) as error:
        print(f'Stopped: {error}. Check the preview before retrying.', file=sys.stderr)
        sys.exit(1)
