#!/usr/bin/env python3
"""One-time RP-Android-Apps cleanup for GitHub Codespaces. Python 3.10+, git, gh.

    python3 cleanup_merged_branches.py           # preview only, no changes
    python3 cleanup_merged_branches.py --apply   # review again and type confirmation

Run the second command from the repository's main branch in Codespaces. No token
is needed in this file. Uses the signed-in GitHub CLI and Git's existing credentials.
Only exact branch / commit / merged PR triples from the 2026-12-12 review qualify.
A receipt records the names, PRs and SHAs, not a backup of the Git objects.
"""
import argparse
from datetime import datetime, timezone
from pathlib import Path
import re
import subprocess
import sys

REPO = 'universalrp2003/RP-Android-Apps'
REPO_ID = '1418227699'
EXCLUDED = 'arena/44a2db66-rp-android-apps'
URL = f'https://github.com/{REPO}.git'


def run(*args):
    return subprocess.run(args, check=True, stdout=subprocess.PIPE, text=True).stdout.strip()


def api(endpoint, query):
    return run('gh', 'api', '--hostname', 'github.com', '--paginate',
               f'repos/{REPO}/{endpoint}', '--jq', query).splitlines()


def reviewed():
    rows = {}
    for row in REVIEW.splitlines():
        name, sha, pr = row.split()
        if (not re.fullmatch(r'arena/[0-9a-f]{8}-rp-android-apps', name)
                or name == EXCLUDED or name in rows or not re.fullmatch('[0-9a-f]{40}', sha)
                or not pr.isdecimal()):
            raise ValueError('Invalid cleanup list. Use the original file.')
        rows[name] = (sha, pr)
    if len(rows) != 119:
        raise ValueError('Expected exactly 119 reviewed entries.')
    return rows


def repository():
    details = run('gh', 'api', '--hostname', 'github.com', f'repos/{REPO}', '--jq',
                  '[.id, .full_name, .default_branch] | @tsv')
    if details != f'{REPO_ID}\t{REPO}\tmain':
        raise ValueError('Repository or default branch changed. Stopping.')
    return run('git', 'branch', '--show-current')


def branches():
    data = api('branches?per_page=100', '.[] | [.name, .commit.sha, .protected] | @tsv')
    result = {}
    for row in data:
        name, sha, protected = row.split('\t')
        if name in result:
            raise ValueError('Branches changed during pagination. Retry later.')
        result[name] = (sha, protected)
    if 'main' not in result:
        raise ValueError('Missing main branch. Stopping.')
    return result


def plan():
    current = repository()
    merged = set(api('pulls?state=closed&per_page=100',
                     '.[] | select(.merged_at and .base.ref=="main" and .head.repo.id=='
                     + REPO_ID + ') | [.head.ref, .head.sha, .number] | @tsv'))
    opened = set(api('pulls?state=open&per_page=100', '.[] | .base.ref, .head.ref'))
    live = branches()
    approved, skipped = {}, {}
    for name, (sha, pr) in reviewed().items():
        if name == current or name in opened:
            skipped[name] = 'checked out or used by an open PR'
        elif name not in live:
            skipped[name] = 'already absent'
        elif live[name] != (sha, 'false'):
            skipped[name] = 'changed commit or protected branch'
        elif f'{name}\t{sha}\t{pr}' not in merged:
            skipped[name] = 'exact merged PR no longer verified'
        else:
            approved[name] = (sha, pr)
    return approved, skipped, len(live)


def require_codespace():
    import os
    if os.environ.get('CODESPACES') != 'true' or os.environ.get('GITHUB_REPOSITORY') != REPO:
        raise ValueError(f'Open a GitHub Codespace for {REPO} to apply.')
    if not sys.stdin.isatty() or repository() != 'main':
        raise ValueError('Use an interactive terminal on main in Codespaces.')
    # Check Git URL rewriting as well as the Codespace repository before pushing.
    if run('git', 'remote', 'get-url', '--push', '--all', 'origin').removesuffix('.git') != URL[:-4]:
        raise ValueError('Expected a single HTTPS origin for this repository.')


def delete(approved):
    # Delete-only refspecs; a changed tip rejects the entire transaction. No unguarded retry.
    leases = [f'--force-with-lease=refs/heads/{name}:{sha}' for name, (sha, _) in approved.items()]
    deletes = [f':refs/heads/{name}' for name in approved]
    subprocess.run(['git', 'push', '--atomic', '--no-follow-tags', '--porcelain',
                    *leases, 'origin', *deletes], check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter,
                                     allow_abbrev=False)
    parser.add_argument('--apply', action='store_true', help='Request deletion after interactive confirmation')
    args = parser.parse_args()
    if args.apply:
        require_codespace()
    print(f'Checking {REPO} against GitHub ...', flush=True)
    approved, skipped, total = plan()
    for name, (sha, pr) in approved.items():
        print(f'Eligible  {name}  {sha[:12]}  merged PR #{pr}')
    for name, reason in skipped.items():
        print(f'SKIP      {name}: {reason}')
    count = len(approved)
    print(f'\nBranches now: {total} | Eligible: {count} | Skipped: {len(skipped)} | Would remain: {total-count}')
    if not args.apply or not count:
        print('No branches deleted. Preview only.' if not args.apply else 'Nothing to delete.')
        return
    phrase = f'DELETE {count} MERGED BRANCHES'
    print('This removes remote branch names. Check that no one is still using them.')
    if input(f'Type {phrase} to proceed, or press Enter to cancel: ') != phrase:
        print('Cancelled. No branches deleted.')
        return
    require_codespace()
    if plan()[0] != approved:
        raise ValueError('The eligible list changed. Nothing submitted. Review a new preview.')
    stamp = datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%S%fZ')
    receipt = Path.home() / f'rp-branch-cleanup-{stamp}.tsv'
    with receipt.open('x', encoding='utf-8') as out:
        out.write('branch\tcommit\tmerged_pr\n')
        for name, (sha, pr) in approved.items():
            out.write(f'{name}\t{sha}\t{pr}\n')
    print(f'Pre-deletion list: {receipt}', flush=True)
    delete(approved)
    after = branches()
    remaining = approved.keys() & after.keys()
    if remaining:
        raise ValueError(f'{len(remaining)} targeted names still visible. Preview again before retrying.')
    print(f'Confirmed {count} targeted branches absent. {len(after)} branches remain.')


# Frozen targets: branch, exact reviewed head SHA, merged pull request number.
REVIEW = """\
arena/0381bc1e-rp-android-apps f0e2ced6fc0556647d736f8bf6e8a17b117ef900 180
arena/04d6fd88-rp-android-apps 5a24f07c913a522acfad2b1cd962d466ad60886e 134
arena/08451d78-rp-android-apps 80459029e4a83d6325af81eaee4aaea5531af710 37
arena/08d2984e-rp-android-apps bc9b54a883c0a87d71e187471ac6516a7b6888a0 75
arena/09d22d90-rp-android-apps 8219cbc7841e488e922db12d0a11e63f700b9674 97
arena/0b855fd5-rp-android-apps b4312b53d1b155653ab6fcde306ba4f367b9e965 57
arena/0cb2c2a8-rp-android-apps 57bf9378d21d8998a2ccc72c124ad00cb1a1c9da 183
arena/0f8babd4-rp-android-apps 26589d2cedd96a142868151dc738c49632cd16bd 11
arena/10d14182-rp-android-apps 1bc0f5effd09f7440e7e7ce1b593929760d655af 3
arena/12471a95-rp-android-apps 790025f6de5c458b93f23e19d619fe20c669f871 15
arena/12503e6a-rp-android-apps 77b91c004a82dff37ae1a63d8f059b70532951de 107
arena/12712f7b-rp-android-apps 7ddf5b0294a53d15c85adcb6fcdd12410cfc4fdb 77
arena/133b130e-rp-android-apps 76568c938bce6648a62c6a98b56adf5eae49c82d 6
arena/18371591-rp-android-apps 770beb8d043ca5731fd52c3779266745e28f9e8d 48
arena/1aca933a-rp-android-apps 329d35ae064e58e2d9842b786e9aa4e94d2d238d 194
arena/1cd060b0-rp-android-apps d596a5fbd3256cb420f9c436476d6dd8f94c3cd7 182
arena/1cd26efe-rp-android-apps d7b89f5268ba45601ebfdcdb86e33495c07ea67c 50
arena/1cddb1b7-rp-android-apps 0eee726cbdc56f8221d873398f7dda5d0fb3a2ff 96
arena/1d166a3f-rp-android-apps ecc874e110ce27e3373f820e04a59cc4850d3702 105
arena/1e9cafce-rp-android-apps c9a94c929c560325c086010c9adac95c4500e77a 184
arena/2082a99c-rp-android-apps 29ffe028bd70fda1915fda3aec6a5946caa6028b 66
arena/211009c2-rp-android-apps 5b98be5c945154015c7cecb99f960197b2230254 25
arena/21529608-rp-android-apps fb23bb44dcd65a444a7e182ae11a817b0d8f6da9 189
arena/215d8bab-rp-android-apps 82cc639d9441d8c91cc4a6fdf4d1af79614f1195 82
arena/235b3d6f-rp-android-apps b16fb6b60e6fc3da9ffe867aedf95a3243ac8e13 35
arena/239e098d-rp-android-apps 1aaee62f1966a3bd716a591bc250cba74c4b82b6 42
arena/282fce0a-rp-android-apps d483982ea6fcaf91f54ed7db2e366502ae94756a 89
arena/2a11ea7b-rp-android-apps 9dad70f7c79764f86efecc9e1b3cce16cbcf1966 168
arena/2bdaaf62-rp-android-apps d4fc4dc9af64565a68cda342736f58985af2e6a1 137
arena/2c283664-rp-android-apps 5fd51cab07624df9bb674cc39d1d0e5f0326cf24 71
arena/2d1f8f54-rp-android-apps d8f66a0dacc682e4987bd312c8bfa62cc9df5f53 240
arena/2e66ff0a-rp-android-apps 0328cf82709f9703e6e1ec067ec7c9f4dd130886 262
arena/2e7376a1-rp-android-apps 4aae5eeef563f2a7a55776e1f5fcc6cba9edcfdd 125
arena/30198928-rp-android-apps 620706aa5ed143a8fb3669d88bd6acc1c1d24a92 232
arena/30f2829b-rp-android-apps 56e97535140a7a3465bc4769e6457494cedae4cd 190
arena/3a3e0ed0-rp-android-apps 847f7821cb0d12233225828ade1670bd413b83ea 8
arena/3bacc614-rp-android-apps 0cba7446cd21105d82db26daf23ba421e20bc482 120
arena/3c5adaf9-rp-android-apps 3c0dd13435a72c957458a4a930669103bc004650 196
arena/440b6275-rp-android-apps bc83f1f1a09dafdda49381b0f933be1cc325acb6 193
arena/44473c48-rp-android-apps 8bc0b5b30ef989d2301cb9b2c88007caf4c21970 142
arena/45989e94-rp-android-apps d7efb914461f9afddd54ec3dc5f7409fe7eaecbb 146
arena/45c89326-rp-android-apps 05f39ec10e6da21001db9232f4da1c770cd60bfa 74
arena/45d22062-rp-android-apps 17b01570e317ab7af9c122aa4058d3605db32d5f 192
arena/46a2ac57-rp-android-apps 2effe274a5fc5331d64beb029fb71de7494c6bda 94
arena/485365dd-rp-android-apps e34a02b03116dc627f18e230b61c957282747e5a 80
arena/4b22d8c4-rp-android-apps a65339df909cf2d4e09fcb7c1095206fbd25f625 111
arena/4df7efba-rp-android-apps 677fc2871a62a5a61b97ceae1daea8d4589a4c6d 144
arena/50073d93-rp-android-apps 2149d0ae5b48b3324c931e7260ddbe30e7ee7633 121
arena/50ac0d17-rp-android-apps 208659ee2b8e06ad5579cb2ba0f20e7c84cb8660 287
arena/52015e3c-rp-android-apps c006f56f2ac3481d176e167c52ff6d1dab7f22d1 5
arena/531641c2-rp-android-apps 078f38a0d2cc2e73f87f7b15bb3588d86ff08fd6 169
arena/573d0aab-rp-android-apps d498e885e196d930dad70295e65be63d712f2900 141
arena/5a169e29-rp-android-apps c1ccd3d6f57308155c62238072284400a233a3ac 148
arena/5b116b6e-rp-android-apps 507fb6f959d8ce76f7ce47377ea76d7d863473a6 282
arena/5be11c06-rp-android-apps 1f0c2cd2b6c0ba483f77c68b790cccaf6333aaaf 126
arena/5df01e11-rp-android-apps 9f49b56f7c5182c26998234382b17adc3bcfe62e 33
arena/5e7aa3d4-rp-android-apps 96d4fdd40601c1264a2e7b14c854f3951da690cd 7
arena/60062a79-rp-android-apps 3e9d9d88fecc279134392d2a62295da052c83505 122
arena/65ef987f-rp-android-apps b36ea4841178cb1a8ea71ac68bd50ab7b437ec1c 191
arena/68812817-rp-android-apps bd89141d7edee8f7a057b27eaa809aa5f98e0b6c 30
arena/68ea0b28-rp-android-apps 92803ef8f3c3c56680800700c89e870d7ed4daa8 128
arena/6d87e1ec-rp-android-apps b1ace68a57e272c2a0730703398a73fe17b0c33b 53
arena/7036baac-rp-android-apps c62a943780bd04dc872be766c79da3e9ad7e58eb 45
arena/7064a6d8-rp-android-apps 0c19c88f42ecd682b4d7ff67f733a87d8aaaae7f 31
arena/745a8cb3-rp-android-apps 66a25876c6ce7132155328a97261a554cba98550 151
arena/7d673ac8-rp-android-apps f67442c08af8efe54335d66dcb70c029e939b4e3 91
arena/7d74486d-rp-android-apps 3a3f84a81f1eb307917a225bead3b3fde7d17c9f 20
arena/7e1ea4dd-rp-android-apps 2a3af445aaa002374665b9d28361d4edd9d872c7 292
arena/86d1a321-rp-android-apps 3463db5303da247ad1052d41b8bb43bed244dddb 52
arena/8a900841-rp-android-apps 78281286cea3650d7ef0d52352b1561968f2e4fa 29
arena/8c5ad59b-rp-android-apps a080251a11b6bdce453c2e29ec410eeaf85e4d1b 101
arena/8d78dfe1-rp-android-apps 933adb4237eedaadddd37afd8399f26c4570a25d 140
arena/8e433b75-rp-android-apps 725a815666939c6c8d04d9fa469c0e479441607e 56
arena/934fb9d0-rp-android-apps 5ee9e4effdc90d77115a1572087e1e55fef4ef28 26
arena/93916273-rp-android-apps 5eb598c6157eff2c9aa4b6dbd7b67c0d4cfe4f0a 43
arena/99a83466-rp-android-apps b604c77898c01e88f2029b41aca8bf962096d48a 55
arena/9be5e4ce-rp-android-apps 524f809f224e0ae4e2de55f48050681a97df0be8 281
arena/9d1fb01d-rp-android-apps 1d5dc51f73aafc548680a69d1fff41160c5965ec 32
arena/9e6fefe4-rp-android-apps 871b90f3451d068fd6f95617e75baa7f89f1afae 145
arena/9e83fc74-rp-android-apps aeb347b74a6be9effb48c3c7334f26b0ca0f4078 73
arena/9f65a36c-rp-android-apps 299bbec5ed972db44a05e48a1995e8f571b07592 65
arena/a7c60edc-rp-android-apps 2142752e67f4f166108605dc715198596d7c2d6d 24
arena/aa496e0a-rp-android-apps 2c5352b032f17a27abebf73551823a7969d4e322 143
arena/b748ffb8-rp-android-apps 2260ad29ed638eb9659c06ef9f2b6ed0698e5742 51
arena/ba918625-rp-android-apps e7f6d229f3edf10870973e95b6466eb46f46b128 109
arena/bb55d717-rp-android-apps ca68a549364e63d0337c139fcb14ba3e58df377d 2
arena/bb783762-rp-android-apps a47b6a4d8403ef9d6fec4dd39e77343aa1529eb8 69
arena/bbc17b29-rp-android-apps 7202d95e2a1b8ab6a154dc2560e302c0c20b5636 28
arena/bebbbbf5-rp-android-apps f0247ca45a2f9cd428bd4bfa90b544f28f09a57e 197
arena/bfd19787-rp-android-apps 505d79c7b5706647b884a0d52aa48fd754243ba8 139
arena/c1856bf9-rp-android-apps 5854951768d1212740bd89e1af3ebaf8f993da65 198
arena/c228b781-rp-android-apps 79f91c84058f33f5702806d5464d4eedd506c13a 181
arena/c2f4a3a7-rp-android-apps 46599568deab43a865e88d911235244fbcb748de 78
arena/c856a625-rp-android-apps 8c6812753341359143ba45b79907c56b70f05895 199
arena/c8744366-rp-android-apps ad68cf1c76a1fa16f5d0e954e02c443634efe388 118
arena/cbd923f3-rp-android-apps f70baa05e677567035d1ef982aada612e7953f24 119
arena/cbdafd4b-rp-android-apps 58d4065dc5809f5a5d96c6fdd67c65daa3c837f2 135
arena/cbff1d80-rp-android-apps 429e97ef88d905499c6c7b42a48c0e4c9dda0517 103
arena/cc74b439-rp-android-apps 79e9e66103e095e691538e74cfb6843531401fe2 13
arena/ccbc6d8e-rp-android-apps 4d246dbdc6f261fea4ba1701e3c186c73971a952 93
arena/ce358216-rp-android-apps 96c5c6fa68c13f7b21f43c3b913078968f1d804b 104
arena/d01d28b9-rp-android-apps e6ab8564611f6f6e74edc8edb07e803513acf0c8 106
arena/d4187f1d-rp-android-apps 5073240a822f72824e6f4c3cba5561100a7179b0 92
arena/d64b1cd7-rp-android-apps e96dd0b879dbe7ea6804d3208436b4357ea0ccee 270
arena/d72f1f77-rp-android-apps abe5d5f1b467c5be49d1cada248627a9621fa042 147
arena/d8c51dc7-rp-android-apps 72126e9f358ab188d0fc42f76a9c1bcdccf5d6a7 84
arena/dc49fff8-rp-android-apps 53a8a7b58dfe35a201e322d66da832ef05f68f23 186
arena/df0a45da-rp-android-apps 5a1bd012d1ba305b7be3863a4c9f2672bee6904f 130
arena/e24330d5-rp-android-apps 39c71646add141e05c7294990828b7988ad67066 79
arena/e3d867e2-rp-android-apps 9d9b4bf80dc98dab0ecf49b24284412e534b65cc 100
arena/e42be75c-rp-android-apps 448a0e3943a5933409d600d69ce6bbe11a86e71d 72
arena/e4a30e2b-rp-android-apps bbca906e5a1eafc62827db35f96fa9fb6c3613ac 27
arena/e58e5f65-rp-android-apps 169a818874245144aba2bc95fc3be4135dfaf460 99
arena/e6265243-rp-android-apps 7c07b8fc5dbc03289c87288e332eff3a860aabe3 46
arena/e6add6c1-rp-android-apps b3fe4cb81e1cca7b38e314a6bbc968c5d725dc28 95
arena/eb6de80e-rp-android-apps 7c13fa19fe5b97604f971f9423ac27b1b70f3b39 195
arena/f168e0ea-rp-android-apps 2b658fe3fd819fa08692f1bd093914a4b44d467a 117
arena/f42454a6-rp-android-apps 6f23e698c524209d8253ab6882aac17186f626ac 98
arena/f55a827d-rp-android-apps e7dafe024d3cb007e07821620d7df7aeca344017 60
"""

if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, EOFError, KeyboardInterrupt, subprocess.CalledProcessError) as error:
        print(f'Stopped: {error}. Check preview before retrying.', file=sys.stderr)
        sys.exit(1)
