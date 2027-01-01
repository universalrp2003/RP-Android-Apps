import json
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
STORE = ROOT / 'tamilanstore'

class TamilanStorePreviewTest(unittest.TestCase):
    def test_catalog_has_nineteen_unique_official_pinned_releases(self):
        apps = json.loads((STORE / 'src/main/assets/catalog.json').read_text())['apps']
        self.assertEqual(len(apps), 26)
        self.assertEqual(len({a['packageName'] for a in apps}), 26)
        self.assertIn('phonetophone', {a['id'] for a in apps})
        for app in apps:
            self.assertRegex(app['sha256'], r'^[a-f0-9]{64}$')
            self.assertTrue(app['url'].startswith('https://github.com/universalrp2003/RP-Android-Apps/releases/download/'))
            self.assertGreater(app['size'], 0)

    def test_every_catalog_tag_matches_its_declared_version(self):
        from urllib.parse import urlparse
        for path in (STORE / 'src/main/assets/catalog.json', ROOT / 'site/catalog.json', ROOT / 'site/catalog-v2.json'):
            apps = json.loads(path.read_text())['apps']
            for app in apps:
                download_tag = urlparse(app['url']).path.split('/')[5]
                release_tag = urlparse(app['releaseUrl']).path.rsplit('/', 1)[-1]
                self.assertEqual(release_tag, download_tag, app['id'])
                self.assertTrue(release_tag.endswith('-v' + app['version']), app['id'])

    def test_preview_build_does_not_use_legacy_release_signing_config(self):
        build = (STORE / 'build.gradle.kts').read_text()
        # Debug/preview explicitly stays on Android's generated debug key;
        # release signing is owned by the convention plugin, not a legacy
        # per-module "stable" signing config.
        self.assertRegex(build, r'debug\s*\{[^}]*signingConfig\s*=\s*signingConfigs\.getByName\("debug"\)')
        self.assertIn('release {', build)
        self.assertIn('libs.plugins.rp.application', build)
        self.assertNotIn('"stable"', build)

    def test_permissions_and_provider_are_scoped(self):
        root = ET.parse(STORE / 'src/main/AndroidManifest.xml').getroot()
        ns = '{http://schemas.android.com/apk/res/android}'
        # ACCESS_NETWORK_STATE (normal permission, Store 0.33) is read only for the metered-data
        # download warning; it grants no network access of its own.
        self.assertEqual({e.attrib[ns+'name'] for e in root.findall('uses-permission')}, {
            'android.permission.INTERNET', 'android.permission.REQUEST_INSTALL_PACKAGES',
            'android.permission.POST_NOTIFICATIONS', 'android.permission.WRITE_EXTERNAL_STORAGE',
            'android.permission.ACCESS_NETWORK_STATE'})
        apps = json.loads((STORE / 'src/main/assets/catalog.json').read_text())['apps']
        self.assertEqual(len(root.findall('queries/package')), len(apps))
        self.assertEqual({e.attrib[ns+'name'] for e in root.findall('queries/package')}, {a['packageName'] for a in json.loads((STORE / 'src/main/assets/catalog.json').read_text())['apps']})
        self.assertEqual(root.find('application/provider').attrib[ns+'exported'], 'false')
        paths = ET.parse(STORE / 'src/main/res/xml/apk_paths.xml').getroot()
        self.assertEqual(paths[0].attrib['path'], 'verified-apks/')

    def test_store_only_changes_skip_unrelated_legacy_release_build(self):
        text = (ROOT / '.github/workflows/build-apk.yml').read_text()
        ignored = text.split('paths-ignore:', 1)[1].split('workflow_dispatch:', 1)[0]
        self.assertIn('"tamilanstore/**"', ignored)
        self.assertIn('"tools/tests/test_tamilanstore_preview.py"', ignored)
        self.assertIn('".github/workflows/tamilanstore-preview.yml"', ignored)

    def test_preview_uses_node24_compatible_github_actions(self):
        text = (ROOT / '.github/workflows/tamilanstore-preview.yml').read_text()
        for action in ('actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1',
                       'actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880',
                       'gradle/actions/setup-gradle@e8fca55a592a1b6a1217db26eec54c8faaf5aceb',
                       'actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9'):
            self.assertIn(action, text)
        self.assertNotRegex(text, r'actions/(?:checkout|setup-java|upload-artifact)@v4')

    def test_preview_workflow_cannot_publish(self):
        text = (ROOT / '.github/workflows/tamilanstore-preview.yml').read_text()
        self.assertIn('contents: read', text)
        self.assertIn(':tamilanstore:testDebugUnitTest', text)
        self.assertIn('Surface bounded Gradle diagnostics', text)
        self.assertIn('::error title=Tamilan Store preview::', text)
        self.assertNotIn('gh release', text)
        self.assertNotIn('contents: write', text)

    def test_verification_gates_and_no_silent_install(self):
        text = (STORE / 'src/main/java/com/universalrp/tamilanstore/StoreModel.kt').read_text()
        for gate in ('total <= app.size', 'total == app.size', '== app.sha256',
                     '== app.packageName', '== app.version', '== Catalog.signerFor(app.packageName)', 'newCode >= oldCode'):
            self.assertIn(gate, text)
        self.assertIn('ensureActive()', text)
        managed = (STORE / 'src/main/java/com/universalrp/tamilanstore/ManagedApkDownload.kt').read_text()
        self.assertIn('DownloadManager.Request(Uri.parse(app.url))', managed)
        self.assertIn('Catalog.parse(snapshot)', managed)
        ui = (STORE / 'src/main/java/com/universalrp/tamilanstore/MainActivity.kt').read_text()
        self.assertIn('model.verifiedFile(app)', ui)
        self.assertIn('canRequestPackageInstalls()', ui)
        self.assertNotIn('PackageInstaller.Session', ui)

if __name__ == '__main__':
    unittest.main()

class InstalledLifecycleContractTest(unittest.TestCase):
    def test_auto_refresh_and_open_take_precedence(self):
        ui = (STORE / 'src/main/java/com/universalrp/tamilanstore/MainActivity.kt').read_text()
        for action in ('ACTION_PACKAGE_ADDED', 'ACTION_PACKAGE_REPLACED', 'ACTION_PACKAGE_REMOVED'):
            self.assertIn(action, ui)
        self.assertIn('override fun onResume()', ui)
        self.assertIn('getLaunchIntentForPackage(app.packageName)', ui)
        self.assertIn('AppStatus.UPDATE_AVAILABLE', ui)
        self.assertIn('AppStatus.NEWER_INSTALLED', ui)
        self.assertIn('FilterChip(', ui)
        self.assertIn('status == AppStatus.NOT_INSTALLED || status == AppStatus.UPDATE_AVAILABLE', ui)
    def test_model_rejects_downloading_current_or_newer(self):
        model = (STORE / 'src/main/java/com/universalrp/tamilanstore/StoreModel.kt').read_text()
        self.assertIn('status != AppStatus.NOT_INSTALLED && status != AppStatus.UPDATE_AVAILABLE', model)
        self.assertIn('newCode >= oldCode', model)
        self.assertIn('InstalledStatus.resolve(this.installed(app), app.version)', model)

class QuietNotificationsContractTest(unittest.TestCase):
    def test_opt_in_silent_and_rate_limited_snapshot(self):
        text = (STORE / 'src/main/java/com/universalrp/tamilanstore/UpdateNotifications.kt').read_text()
        for check in ('getBoolean("enabled",false)', '24,TimeUnit.HOURS', 'now-last<TimeUnit.HOURS.toMillis(24)',
                      'setSound(null,null)', 'setSilent(true)', 'updates.isEmpty()', 'AppStatus.UPDATE_AVAILABLE',
                      'POST_NOTIFICATIONS', 'cancelUniqueWork'):
            self.assertIn(check, text)
        self.assertNotIn('https://', text)  # no claimed live network feed
    def test_about_and_email_contact(self):
        ui=(STORE/'src/main/java/com/universalrp/tamilanstore/MainActivity.kt').read_text()
        self.assertIn('if (showAbout)',ui)
        self.assertIn('mailto:universalrp2003@gmail.com',ui)
        self.assertIn('Intent.ACTION_SENDTO',ui)

class PerAppSignerPinTest(unittest.TestCase):
    def test_secret_message_uses_its_established_certificate(self):
        pin=(ROOT/'secretmessage/signing/certificate-sha256.txt').read_text().strip()
        text=(STORE/'src/main/java/com/universalrp/tamilanstore/Catalog.kt').read_text()
        self.assertIn(pin,text)
        self.assertIn('packageName == "com.rpideas.secretmessage"',text)
        for name in ('StoreModel.kt','StoreInventory.kt'):
            self.assertIn('Catalog.signerFor(app.packageName)',(STORE/'src/main/java/com/universalrp/tamilanstore'/name).read_text())

class StoreGalleryAndSelfUpdateTest(unittest.TestCase):
    def test_real_gallery_counts_and_paths(self):
        index=json.loads((STORE/'src/main/assets/screenshots/index.json').read_text())
        self.assertEqual({app: len(files) for app, files in index.items()},
                         {'smsguard':6,'liveguard':13,'radio':8,'oorarivippu':5,'pulseeq':4,
                          'vocalremover':5,'launcher':3,
                          'vasanthi':5,'voicenotes':3,'secretmessage':5,'dailyvault':7,
                          'appdisabler':4,'animalvoice':6,'kurippu':2,'tamilkeyboard':6,'tvguard':3,'weeklymoney':3,'phonetophone':11,'filemanager':6,'smartgallery':13,'announcer':8,'voiceengine':5,'speechengine':4,'rpastrology':13,'sitekanakku':8})
        for app,files in index.items():
            self.assertGreaterEqual(len(files),2 if app == "kurippu" else 3)
            for name in files:
                self.assertNotIn('/',name)
                self.assertTrue(name.endswith('.webp'), name)
                hosted=ROOT/'site/screenshots'/name
                self.assertTrue(hosted.is_file(), name)
                self.assertTrue(hosted.read_bytes().startswith(b'RIFF'), name)
        gallery=(STORE/'src/main/java/com/universalrp/tamilanstore/AppScreenshots.kt').read_text()
        self.assertIn('Screenshots pending',gallery)
        self.assertIn('Earlier app screens',gallery)
        self.assertIn('AlertDialog(',gallery)
    def test_keyboard_gallery_and_public_release_pins(self):
        index=json.loads((STORE/'src/main/assets/screenshots/index.json').read_text())
        names=['tamil','english','emoji','calculator','settings','landscape']
        self.assertEqual(index['tamilkeyboard'], [f'tamilkeyboard-owner-1.0-{name}.webp' for name in names])
        for name in names:
            # The reviewed website PNGs are retained; the Store serves their WebP conversions.
            self.assertTrue((ROOT/f'site/images/tamilan-keyboard/owner-1.0-{name}.png').is_file(), name)
            hosted=ROOT/f'site/screenshots/tamilkeyboard-owner-1.0-{name}.webp'
            self.assertTrue(hosted.is_file() and hosted.read_bytes().startswith(b'RIFF'), name)
        catalog=json.loads((STORE/'src/main/assets/catalog.json').read_text())
        app=next(app for app in catalog['apps'] if app['id']=='tamilkeyboard')
        self.assertEqual(app['sha256'], '56814665691fb6ef8c1477b22383f401a7d42a9e1f5fbaef883c6a46e7714368')
        self.assertEqual(app['size'], 934786)
        self.assertEqual(app['version'], '1.17')
        self.assertEqual(app['packageName'], 'com.universalrp.tamilkeyboard.experimental')
        gallery=(STORE/'src/main/java/com/universalrp/tamilanstore/AppScreenshots.kt').read_text()
        self.assertIn('Owner-supplied keyboard screens', gallery)

    def test_sms_owner_gallery_matches_privacy_reviewed_web_images(self):
        index=json.loads((STORE/'src/main/assets/screenshots/index.json').read_text())
        web=[ROOT/'site/images/sms-guard.jpg']+[ROOT/f'site/images/sms-guard/{i}.jpg' for i in range(1,6)]
        self.assertEqual(len(index['smsguard']),len(web))
        for name,path in zip(index['smsguard'],web):
            self.assertTrue(path.is_file(), path)
            hosted=ROOT/'site/screenshots'/name
            self.assertTrue(name.endswith('.webp'), name)
            self.assertTrue(hosted.is_file() and hosted.read_bytes().startswith(b'RIFF'), name)
        card=(ROOT/'site/index.html').read_text().split('<h2 id="app-sms-guard"',1)[1].split('</article>',1)[0]
        self.assertIn('View 5 more screenshots',card)
        self.assertIn('These are this phone’s settings, not app defaults',card)
        self.assertIn('Private inbox and financial-summary images are excluded',card)
        for i in (6,7,8):
            self.assertNotIn(f'images/sms-guard/{i}.jpg',card)

    def test_store_website_owner_gallery_has_nine_images_and_redaction_caption(self):
        site=(ROOT/'site/index.html').read_text()
        section=site.split('<h2 id="optional-store-title">',1)[1].split('      <div class="note">',1)[0]
        paths=['images/tamilan-store.jpg']+[f'images/tamilan-store/{i}.jpg' for i in range(1,7)]+['images/tamilan-store/owner-0-17-installer-update.jpg','images/tamilan-store/owner-0-17-about.jpg']
        for path in paths:
            self.assertEqual(section.count(f'src="{path}"'),1)
            self.assertTrue((ROOT/'site'/path).read_bytes().startswith(b'\xff\xd8'))
        self.assertIn('View 8 more screenshots',section)
        self.assertIn('Private message and financial previews are masked',section)
        self.assertIn('not new releases or proof of update/install success',section)

    def test_store_motion_is_optional_local_accessible_and_lifecycle_gated(self):
        ui=(STORE/'src/main/java/com/universalrp/tamilanstore/StoreShowcase.kt').read_text()
        for text in ('basicMarquee', 'Pause scrolling text', 'உரை நகர்வை நிறுத்து',
                     'ValueAnimator.areAnimatorsEnabled()', 'TouchExplorationStateChangeListener',
                     'Lifecycle.State.RESUMED', 'clearAndSetSemantics', 'onDispose',
                     'unregisterContentObserver', 'StoreMotionPolicy.shouldScroll'):
            self.assertIn(text,ui)
        self.assertNotIn('rememberInfiniteTransition',ui)
        main=(STORE/'src/main/java/com/universalrp/tamilanstore/MainActivity.kt').read_text()
        self.assertIn('store_motion_v1',main)
        self.assertIn('StoreShowcase(tamil, model.apps.size',main)

    def test_dailyvault_owner_images_are_shared_and_no_vault_binary_changes(self):
        index=json.loads((STORE/'src/main/assets/screenshots/index.json').read_text())
        web=[ROOT/'site/images/daily-vault.jpg']+[ROOT/f'site/images/daily-vault/{i}.jpg' for i in range(1,7)]
        self.assertEqual(len(index['dailyvault']),7)
        for name,path in zip(index['dailyvault'],web):
            self.assertTrue(path.is_file(), path)
            hosted=ROOT/'site/screenshots'/name
            self.assertTrue(name.endswith('.webp'), name)
            self.assertTrue(hosted.is_file() and hosted.read_bytes().startswith(b'RIFF'), name)

    def test_animal_sounds_owner_gallery_matches_the_pinned_privacy_review(self):
        import hashlib, json as _json
        review=_json.loads((ROOT/'docs/animal-sounds-0.20-gallery-review.json').read_text())
        self.assertIs(review['owner_authorized'],True)
        self.assertIs(review['visual_review_completed'],True)
        index=_json.loads((STORE/'src/main/assets/screenshots/index.json').read_text())
        # Store 0.33: the reviewed JPEGs left the APK (retained in git history); the review now
        # pins the stem sequence, and the hosted WebP conversions carry the same stems.
        self.assertEqual([Path(n).stem for n in index['animalvoice']],
                         [Path(i['file']).stem for i in review['store_images']])
        self.assertEqual(len(review['store_images']),6)
        for image in review['store_images']:
            hosted=ROOT/'site/screenshots'/(Path(image['file']).stem+'.webp')
            data=hosted.read_bytes()
            self.assertTrue(data.startswith(b'RIFF'), hosted)
            self.assertNotIn(b'Exif\x00\x00',data)

    def test_name_request_and_own_release_discovery(self):
        catalog=json.loads((STORE/'src/main/assets/catalog.json').read_text())
        self.assertEqual(next(a for a in catalog['apps'] if a['id']=='liveguard')['tamilName'],'கைபேசி காவலன்')
        ui=(STORE/'src/main/java/com/universalrp/tamilanstore/MainActivity.kt').read_text()
        self.assertIn('open(Catalog.WEBSITE + "#request-app")',ui)
        self.assertIn('SelfUpdateCheck.latestRelease()', (STORE/'src/main/java/com/universalrp/tamilanstore/StoreModel.kt').read_text())
        check=(STORE/'src/main/java/com/universalrp/tamilanstore/SelfUpdateCheck.kt').read_text()
        for token in ['getBoolean("draft")','getBoolean("prerelease")','Tamilan-Store-v$version.apk',
                      'instanceFollowRedirects = false','readBytesLimited(2_000_000)',
                      'for (page in 1..MAX_RELEASE_PAGES)', 'if (releases.length() < PAGE_SIZE)',
                      'error("Release pagination limit reached")']:
            self.assertIn(token,check)


class StoreCompactSearchTest(unittest.TestCase):
    def test_search_is_dialog_not_permanent_list_field(self):
        ui=(STORE/'src/main/java/com/universalrp/tamilanstore/MainActivity.kt').read_text()
        self.assertIn('if (showSearch)',ui)
        self.assertIn('showSearch = true',ui)
        self.assertIn('query = ""; showSearch = false',ui)
        self.assertNotIn('item { OutlinedTextField',ui)
