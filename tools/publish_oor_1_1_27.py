#!/usr/bin/env python3
"""Publish owner-authorized, CI-tested exact Oor Arivippu 1.1.27 bytes; never rebuild or replace.

Default mode uploads the pinned candidate APK to the pre-created owner-authorized draft at
oor-arivippu-v1.1.27 and publishes it. --verify-only runs every candidate-side assertion
(run, artifact, APK identity, signer, badging) and changes nothing; the draft need not
exist yet in that mode.
"""
import hashlib, json, os, pathlib, subprocess, sys
REPO = 'universalrp2003/RP-Android-Apps'
TAG = 'oor-arivippu-v1.1.27'
NAME = 'Oor-Arivippu-v1.1.27.apk'
SIGNER = '7366d76dc5a9032424f032f1530f661366d880af37657374df85ca7a6299747d'

def cmd(*args): return subprocess.check_output(args, text=True).strip()
def api(path): return json.loads(cmd('gh', 'api', f'repos/{REPO}/{path}'))

def main():
    verify_only = '--verify-only' in sys.argv[1:]
    p = json.loads(pathlib.Path('docs/oor-1.1.27-approved.json').read_text())
    assert p['owner_authorized'] is True
    assert p['signer'] == SIGNER
    run = api(f'actions/runs/{p["run_id"]}')
    assert run['conclusion'] == 'success' and run['head_sha'] == p['source'] and run['run_attempt'] == p['run_attempt'] and run['head_branch'] == p['head_branch']
    artifacts = api(f'actions/runs/{p["run_id"]}/artifacts')['artifacts']
    artifact, = [a for a in artifacts if a['id'] == p['artifact_id'] and a['name'].startswith('oorarivippu-stable-candidate-') and not a['expired']]
    assert artifact['digest'] == p['artifact_digest']
    root = pathlib.Path('/tmp/oor-release')
    apks = sorted(root.rglob('*.apk'))
    assert len(apks) == 1, f'expected exactly one candidate APK under {root}, found {apks}'
    apk = apks[0]
    assert apk.stat().st_size == p['bytes'] and hashlib.sha256(apk.read_bytes()).hexdigest() == p['apk_sha256']
    tools = sorted((pathlib.Path(os.environ['ANDROID_HOME'])/'build-tools').iterdir(), key=lambda f: tuple(int(x) for x in f.name.split('.') if x.isdigit()))[-1]
    assert 'certificate SHA-256 digest: '+SIGNER in cmd(str(tools/'apksigner'),'verify','--print-certs',str(apk))
    badge = cmd(str(tools/'aapt'),'dump','badging',str(apk))
    assert "package: name='com.oorarivippu.voiceannouncer' versionCode='32' versionName='1.1.27'" in badge and 'application-debuggable' not in badge
    if verify_only:
        print('::notice title=Oor candidate verified::'+json.dumps({'verified_only': True,'sha256':p['apk_sha256'],'bytes':p['bytes'],'source':p['source'],'signer':SIGNER}))
        return
    releases = json.loads(cmd('gh','api','--paginate','--slurp',f'repos/{REPO}/releases?per_page=100'))
    matches = [r for page in releases for r in page if r['tag_name'] == TAG]
    # The owner-authorized draft is created before dispatch, targeting the candidate
    # source with no assets. Never create or replace a release or upload onto an unexpected tag.
    assert len(matches) == 1
    release, = matches
    assert not release['prerelease'] and release['target_commitish'] == p['source']
    assert release['draft']
    assert not release['assets'], 'Refusing to replace or append to a nonempty draft'
    staged = pathlib.Path('/tmp')/NAME
    staged.write_bytes(apk.read_bytes())
    assert hashlib.sha256(staged.read_bytes()).hexdigest() == p['apk_sha256']
    upload = subprocess.run(['gh','release','upload',TAG,str(staged),'--repo',REPO], capture_output=True, text=True)
    if upload.returncode:
        raise RuntimeError('Draft asset upload failed: '+(upload.stderr or upload.stdout)[-1500:])
    release = api('releases/'+str(release['id']))
    asset, = [a for a in release['assets'] if a['name'] == NAME]
    assert asset['digest'] == 'sha256:'+p['apk_sha256'] and asset['size'] == p['bytes']
    if release['draft']:
        subprocess.run(['gh','api','--method','PATCH',f'repos/{REPO}/releases/{release["id"]}','-F','draft=false'],check=True)
    published = api('releases/tags/'+TAG)
    assert not published['draft'] and not published['prerelease']
    print('::notice title=Oor public release::'+json.dumps({'url':published['html_url'],'sha256':p['apk_sha256'],'bytes':p['bytes'],'asset_id':asset['id'],'release_id':published['id'],'published_at':published['published_at']}))

if __name__ == '__main__':
    main()
