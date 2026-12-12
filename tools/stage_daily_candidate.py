"""Stage only the reviewed Daily Collection module in a disposable CI checkout.

Never merge its historical workflows, catalogs or root build into the release tree.
The checked-in production inventory stays intact; the temporary inventory must
match exactly the reviewed delta when the repository checks rescan it.
"""
import json
import os
from pathlib import Path
import subprocess

SOURCE = '50ebb5b71a044939c53aa0a80ff4769ad48cebce'


def stage():
    if os.environ.get('GITHUB_ACTIONS') != 'true' or Path('dailycollection').exists():
        raise SystemExit('Requires a clean, disposable Actions checkout without Daily Collection')
    subprocess.run(['git', 'fetch', '--no-tags', 'https://github.com/universalrp2003/RP-Android-Apps.git', SOURCE], check=True)
    subprocess.run(['git', 'restore', '--source=' + SOURCE, '--worktree', '--', 'dailycollection'], check=True)
    # v3 is frozen for older Store clients. Only v8 includes the new daily identity.
    updater = Path('dailycollection/app/src/main/java/com/universalrp/dailycollection/UpdateCheck.kt')
    source = updater.read_text()
    if source.count('catalog-v3.json') != 1:
        raise ValueError('Unexpected Daily Collection update endpoint')
    updater.write_text(source.replace('catalog-v3.json', 'catalog-v8.json'))
    with Path('settings.gradle.kts').open('a') as settings:
        settings.write('\ninclude(":dailycollection")\nproject(":dailycollection").projectDir = file("dailycollection/app")\n')
    inventory = Path('docs/crypto-posture-inventory.json')
    data = json.loads(inventory.read_text())
    facts = data['facts']
    facts['module_count'] += 1
    facts['kotlin_files_scanned'] += 20
    modules = facts['min_sdk_values']['26']
    modules.append(':dailycollection')
    modules.sort()
    facts['endpoints']['github.com'] += 2
    facts['endpoints']['universalrp2003.github.io'] += 4
    inventory.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n')


if __name__ == '__main__':
    stage()
