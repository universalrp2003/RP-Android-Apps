"""First attachment of approved files to the specific empty draft left by HTTP 500."""
import hashlib
import http.client
import os
from pathlib import Path
import subprocess
import tempfile

from publish_approved_tv_candidates import ROOT, api, verify_candidate

REPO = 'universalrp2003/RP-Android-Apps'
DRAFT = 486637246


def inspect(pin, expected, draft=True):
    tag = api(REPO, 'git/ref/tags/' + pin['tag'])['object']
    if tag['type'] != 'commit' or tag['sha'] != pin['source']:
        raise ValueError('Unexpected tag target')
    release = api(REPO, f'releases/{DRAFT}')
    if (release['id'] != DRAFT or release['draft'] is not draft or release['prerelease']
            or release['tag_name'] != pin['tag'] or release['name'] != pin['title']
            or release['body'].strip() != (ROOT / pin['notes']).read_text().strip()):
        raise ValueError('Unexpected release identity or state')
    assets = release['assets']
    if len(assets) != len(expected) or {a['name'] for a in assets} != set(expected):
        raise ValueError('Unexpected assets; never retry or replace an upload')
    for asset in assets:
        data = expected[asset['name']]
        if asset['state'] != 'uploaded' or asset['size'] != len(data) or asset['digest'] != 'sha256:' + hashlib.sha256(data).hexdigest():
            raise ValueError('Asset metadata mismatch')
        downloaded = subprocess.check_output(['gh', 'api', '-H', 'Accept: application/octet-stream',
                                              f"repos/{REPO}/releases/assets/{asset['id']}"])
        if downloaded != data:
            raise ValueError('Asset download mismatch')


def finish():
    if (os.environ['GITHUB_REF'] != 'refs/heads/main' or os.environ['GITHUB_REPOSITORY'] != REPO
            or os.environ['GITHUB_RUN_ATTEMPT'] != '1'):
        raise ValueError('Only a fresh main dispatch is allowed')
    with tempfile.TemporaryDirectory() as work:
        pin, apk, digest = verify_candidate('voiceengine07', REPO, Path(work))
        checksum = apk.with_name(apk.name + '.sha256')
        checksum.write_text(f'{digest}  {apk.name}\n')
        files = {p.name: p.read_bytes() for p in (apk, checksum)}
        inspect(pin, {})
        print('Verified empty draft and signed candidate:', digest, flush=True)
        if os.environ['ATTACH'] != 'true':
            return
        # Upload once to the numerical draft ID. No overwrite, retry or tag creation.
        for name, data in files.items():
            # Stdin streams use chunked transfer, rejected by the upload host.
            # A fixed host, no redirects and no automatic retries for this POST.
            conn = http.client.HTTPSConnection('uploads.github.com', timeout=120)
            try:
                conn.request('POST', f'/repos/{REPO}/releases/{DRAFT}/assets?name={name}',
                             body=data, headers={
                                 'Authorization': 'Bearer ' + os.environ['GH_TOKEN'],
                                 'Content-Type': 'application/octet-stream',
                                 'Content-Length': str(len(data)),
                                 'User-Agent': 'RP-Voice-Engine-Release',
                             })
                response = conn.getresponse()
                if response.status != 201:
                    raise ValueError(f'Attachment rejected: HTTP {response.status}')
                response.read()
            finally:
                conn.close()
        inspect(pin, files)
        subprocess.run(['gh', 'api', '--silent', '-X', 'PATCH', f'repos/{REPO}/releases/{DRAFT}',
                        '-F', 'draft=false', '-f', 'make_latest=true'], check=True)
        inspect(pin, files, draft=False)
        print('Verified published files:', pin['tag'])


if __name__ == '__main__':
    finish()
