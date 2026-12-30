import copy
import importlib.util
import json
import re
from pathlib import Path
import unittest
ROOT=Path(__file__).resolve().parents[2]
spec=importlib.util.spec_from_file_location('build_store_catalog',ROOT/'tools/build_store_catalog.py')
module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)

class CatalogGenerationTest(unittest.TestCase):
    def setUp(self):
        self.snapshot=json.loads((ROOT/'tools/tests/store-027.json').read_text())
        self.releases=[]
        for app in self.snapshot['apps']:
            self.releases.append(dict(tag_name=app['releaseUrl'].split('/')[-1],draft=False,prerelease=False,assets=[dict(name=app['url'].split('/')[-1],browser_download_url=app['url'],size=app['size'],digest='sha256:'+app['sha256'])]))
    def test_feed_date_tracks_only_selected_public_releases(self):
        self.releases[0]['published_at'] = '2030-01-02T11:00:00Z'
        self.releases.append(dict(self.releases[0], draft=True, published_at='2031-01-01T00:00:00Z'))
        self.assertEqual('2030-01-02', module.generate(self.snapshot, self.releases)['updated'])

    def test_exact_public_metadata(self):
        expected = copy.deepcopy(self.snapshot)
        # Honest-catalog corrections in generate(): these two apps use the network, so live
        # feeds must not inherit the frozen snapshot's offlineOnly flag (see build_store_catalog).
        for app in expected['apps']:
            if app['id'] in ('filemanager', 'appdisabler', 'secretmessage', 'phonetophone', 'tvguard', 'pulseeq', 'oorarivippu', 'dailyvault', 'voicenotes', 'vocalremover', 'smartgallery', 'rpastrology'):
                app['offlineOnly'] = False
        self.assertEqual(expected, module.generate(self.snapshot, self.releases))
    def test_draft_missing_digest_foreign_url_fail_closed(self):
        for field,value in [('digest',None),('browser_download_url','https://evil.example/app.apk')]:
            releases=copy.deepcopy(self.releases);releases[0]['assets'][0][field]=value
            with self.assertRaises(ValueError):module.generate(self.snapshot,releases)
        self.releases[0]['draft']=True
        with self.assertRaises(ValueError):module.generate(self.snapshot,self.releases)
    def test_weeklymoney_stable_feed_excludes_prereleases(self):
        releases=copy.deepcopy(self.releases)
        weekly=next(r for r in releases if r['tag_name'].startswith('weekly-money-v'))
        weekly['prerelease']=True
        with self.assertRaises(ValueError):module.generate(self.snapshot,releases)

    def test_live_test_is_not_deleted_or_silently_ignored(self):
        # SMS Guard's live cloud-voice probe was removed with the cloud engine; the cleaner
        # studio-voice suite remains the repository's one live synthesis task.
        gradle=(ROOT/'cleaner/build.gradle.kts').read_text()
        self.assertIn('tasks.register<Test>("testLiveStudioVoice")',gradle)
        # The task needs the unit-test classes and classpath. Without them it failed before any
        # test in every weekly run from 1 November to 13 December 2026 and probed nothing.
        task=gradle.split('tasks.register<Test>("testLiveStudioVoice")',1)[1].split('\n}\n',1)[0]
        self.assertIn('testClassesDirs = files(provider { tasks.named<Test>("testReleaseUnitTest").get().testClassesDirs })',task)
        self.assertIn('classpath = files(provider { tasks.named<Test>("testReleaseUnitTest").get().classpath })',task)
        flow=(ROOT/'.github/workflows/live-voice-check.yml').read_text()
        # A red run must say why on the run page; the log is not readable from everywhere.
        self.assertIn('::error title=Live voice check::',flow)
        self.assertIn(':cleaner:testLiveStudioVoice',flow)
        smsguard_gradle=(ROOT/'smsguard/build.gradle.kts').read_text()
        self.assertNotIn('testLiveSmsVoice',smsguard_gradle)
        self.assertNotIn('ignoreFailures = true',smsguard_gradle)

class ReadOnlyFallbackTest(unittest.TestCase):
    def test_fallback_is_bounded_canonical_and_not_an_installer(self):
        source = (ROOT/'shared/src/main/java/com/universalrp/updates/OfficialReleaseVersion.kt').read_text()
        for gate in ['MAX_RELEASE_PAGES', 'instanceFollowRedirects = false', '4 * 1024 * 1024',
                     'isOfficialReleasePage', 'isOfficialAsset', 'sha256:[a-f0-9]{64}',
                     'No validated public release metadata', 'Release pagination limit reached']:
            self.assertIn(gate, source)
        self.assertNotIn('startActivity', source)
        self.assertNotIn('FileProvider', source)
        notice = (ROOT/'shared/src/main/java/com/universalrp/updates/DailyWebsiteUpdateNotice.kt').read_text()
        self.assertIn('catalog-v2.json', notice)
        self.assertIn('catch (unavailable: java.io.IOException)', notice)
        self.assertIn('OfficialReleaseVersion.latest(app)', notice)
        self.assertIn('openWebsite(context, appId)', notice)

    def test_every_app_reads_an_update_feed_that_names_it(self):
        # catalog-v2.json is held at 13 apps. An app that joined later must read a feed that
        # names it, or its update notice stays silent for ever (Smart File Manager 0.5 did).
        notice = (ROOT/'shared/src/main/java/com/universalrp/updates/DailyWebsiteUpdateNotice.kt').read_text()
        self.assertIn('fun updateFeedFor(appId: String): String = if (appId in appsOfTheLaterFeed) "catalog-v9.json" else "catalog-v2.json"', notice)
        later = set(re.findall(r'"([a-z]+)"', re.search(r'private val appsOfTheLaterFeed = setOf\(([^)]*)\)', notice).group(1)))
        self.assertEqual({'animalvoice', 'filemanager'}, later)
        self.assertIn('SisterApps.OFFICIAL_WEBSITE_URL + updateFeedFor(appId)', notice)
        old = {app['id'] for app in json.loads((ROOT/'site/catalog-v2.json').read_text())['apps']}
        new = {app['id']: app for app in json.loads((ROOT/'site/catalog-v9.json').read_text())['apps']}
        self.assertNotIn('filemanager', old)
        self.assertEqual('com.universalrp.smartfiles', new['filemanager']['packageName'])
        users = [path for path in ROOT.glob('*/**/src/main/**/*.kt') if 'DailyWebsiteUpdateNotice("' in path.read_text(errors='ignore')]
        ids = set()
        for path in users:
            ids.update(re.findall(r'DailyWebsiteUpdateNotice\("([a-z]+)"', path.read_text(errors='ignore')))
        self.assertIn('filemanager', ids)
        self.assertIn('animalvoice', ids)
        # Every app that shows the notice is named in the feed it reads. Animal Sounds 0.21 and
        # 0.22 read catalog-v2.json, which does not name it; 0.23 reads catalog-v9.json.
        for app_id in sorted(ids):
            feed = new if app_id in later else old
            self.assertIn(app_id, feed, app_id + ' reads a feed that does not name it: its update notice would be silent')
        for app_id in sorted(later):
            self.assertNotIn(app_id, old, app_id + ' is named in catalog-v2.json now and needs no later feed')

    def test_the_later_feed_passes_every_check_the_notice_makes(self):
        # websiteReleaseVersion() in DailyWebsiteUpdateNotice.kt throws on the first check that
        # fails, and a thrown check is silent. These are its checks, on the feed in the repository.
        sisters = (ROOT/'shared/src/main/java/com/universalrp/updates/SisterApps.kt').read_text()
        official = (ROOT/'shared/src/main/java/com/universalrp/updates/OfficialReleaseVersion.kt').read_text()
        feed = json.loads((ROOT/'site/catalog-v9.json').read_text())
        self.assertEqual(1, feed['schema'])
        repo = 'https://github.com/universalrp2003/RP-Android-Apps'
        self.assertIn('"' + repo + '"', sisters)
        for app_id in ('animalvoice', 'filemanager'):
            block = re.search(r'SisterApp\(\s*id = "' + app_id + r'".*?\),', sisters, re.S).group(0)
            prefix = re.search(r'tagPrefix = "([a-z-]+)"', block).group(1)
            package = re.search(r'packageName = "([A-Za-z.]+)"', block).group(1)
            asset = re.search(r'"' + app_id + r'" to "([A-Za-z-]+)"', official).group(1)
            entries = [app for app in feed['apps'] if app.get('id') == app_id]
            self.assertEqual(1, len(entries), app_id)
            entry = entries[0]
            self.assertEqual(package, entry['packageName'])
            version = entry['version']
            self.assertRegex(version, r'^[0-9]+(?:\.[0-9]+){1,3}$')
            tag = prefix + '-v' + version
            self.assertEqual(repo + '/releases/tag/' + tag, entry['releaseUrl'])
            self.assertEqual(repo + '/releases/download/' + tag + '/' + asset + '-v' + version + '.apk', entry['url'])
            self.assertTrue(1 <= entry['size'] <= 200_000_000)
            self.assertRegex(entry['sha256'], r'^[a-f0-9]{64}$')


class CatalogEndpointCompatibilityTest(unittest.TestCase):
    def test_old_store_keeps_twelve_entries_new_store_gets_dailyvault(self):
        import tempfile
        snapshot=json.loads((ROOT/'tools/tests/store-027.json').read_text())
        with tempfile.TemporaryDirectory() as directory:
            module.write_catalogs(snapshot,directory)
            legacy=json.loads((Path(directory)/'catalog.json').read_text())
            current=json.loads((Path(directory)/'catalog-v2.json').read_text())
            v3=json.loads((Path(directory)/'catalog-v3.json').read_text())
            v4=json.loads((Path(directory)/'catalog-v4.json').read_text())
        self.assertEqual(10,len(legacy['apps']))
        self.assertEqual(13,len(current['apps']))
        # Each newer endpoint is the previous id set plus exactly the app that release added.
        self.assertEqual(14,len(v3['apps']))
        self.assertEqual(15,len(v4['apps']))
        self.assertEqual({a['id'] for a in current['apps']}|{'weeklymoney'},{a['id'] for a in v3['apps']})
        self.assertEqual({a['id'] for a in v3['apps']}|{'animalvoice'},{a['id'] for a in v4['apps']})
        for added in ('dailyvault','tvguard','appdisabler'):
            self.assertNotIn(added,{a['id'] for a in legacy['apps']})
            self.assertIn(added,{a['id'] for a in current['apps']})
        # Served feeds advance from public releases without changing the APK's bundled fallback.
        served_current=json.loads((ROOT/'site/catalog-v2.json').read_text())
        served_legacy=json.loads((ROOT/'site/catalog.json').read_text())
        self.assertEqual(10,len(served_legacy['apps']))
        self.assertEqual(13,len(served_current['apps']))
        # The live generation date advances independently of the frozen APK fallback.
        dates = json.loads((ROOT/'site/release-dates.json').read_text())['releases']
        live = json.loads((ROOT/'site/catalog-v13.json').read_text())
        newest = max(dates[app['releaseUrl'].split('/')[-1]][:10] for app in live['apps'])
        self.assertEqual(max(snapshot['updated'], newest), served_current['updated'])
        self.assertEqual(served_legacy,dict(served_current,updated=served_legacy['updated'],apps=[a for a in served_current['apps'] if a['id'] not in ('dailyvault','tvguard','appdisabler')]))
        self.assertEqual({a['id'] for a in snapshot['apps'] if a['id'] not in ('weeklymoney','animalvoice','kurippu','tamilkeyboard','phonetophone','dailycollection','filemanager')},{a['id'] for a in served_current['apps']})
        bundled={a['id']:a for a in snapshot['apps']}
        for app in served_current['apps']:
            before=bundled[app['id']]
            for key in ('id','name','tamilName','packageName'):
                self.assertEqual(before[key],app[key])
            numeric=lambda v:tuple(map(int,v.split('.')))+(0,)*(4-len(v.split('.')))
            self.assertGreaterEqual(numeric(app['version']),numeric(before['version']))
        source=(ROOT/'tamilanstore/src/main/java/com/universalrp/tamilanstore/LiveCatalog.kt').read_text()
        # The v9 endpoint falls back through frozen v8, v7, v6 and v5 catalogs for older deployments.
        self.assertIn('Catalog.WEBSITE + "catalog-v8.json"',source)
        self.assertIn('Catalog.WEBSITE + "catalog-v5.json"',source)

    def test_new_store_v3_adds_owner_notebook_without_changing_old_id_sets(self):
        snapshot=json.loads((ROOT/'tools/tests/store-027.json').read_text())
        current=json.loads((ROOT/'site/catalog-v3.json').read_text())
        old=json.loads((ROOT/'site/catalog-v2.json').read_text())
        self.assertEqual(14, len(current['apps']))
        self.assertEqual({a['id'] for a in old['apps']} | {'weeklymoney'}, {a['id'] for a in current['apps']})
        preview=next(a for a in current['apps'] if a['id']=='weeklymoney')
        self.assertEqual('Weekly Money',preview['name'])
        self.assertEqual('com.universalrp.weeklymoney.preview.notebook',preview['packageName'])
        source=(ROOT/'tamilanstore/src/main/java/com/universalrp/tamilanstore/LiveCatalog.kt').read_text()
        self.assertIn('Catalog.WEBSITE + "catalog-v5.json"', source)
        self.assertIn('connection.responseCode == 404 && fallbacks.isNotEmpty()', source)

    def test_new_store_v4_adds_animal_sounds_without_changing_old_id_sets(self):
        bundled=json.loads((ROOT/'tools/tests/store-027.json').read_text())['apps']
        current=json.loads((ROOT/'site/catalog-v4.json').read_text())
        old=json.loads((ROOT/'site/catalog-v3.json').read_text())
        self.assertEqual(15, len(current['apps']))
        self.assertEqual(14, len(old['apps']))
        self.assertEqual({a['id'] for a in old['apps']} | {'animalvoice'}, {a['id'] for a in current['apps']})
        sounds=next(a for a in current['apps'] if a['id']=='animalvoice')
        self.assertEqual('Animal Sounds',sounds['name'])
        self.assertEqual('com.universalrp.animalvoice.experimental',sounds['packageName'])
        # The Store 0.18 fallback is frozen at Radio 1.31 and Secret Message 1.1.3; the live feed may safely advance.
        # Animal Sounds 0.26 was published after Store 0.27 shipped; the snapshot bundled entry stays 0.22.
        self.assertEqual((next(a for a in bundled if a['id'] == 'animalvoice')['version'], sounds['version']), ('0.22', '0.26'))
        self.assertEqual((sounds['size'], sounds['sha256']),
                         (21887356, '9020cc91d663afbf8bdb2e3885927149984aa4cc5c1da2a31067c35566ce84bb'))
        dynamic_ids = ('radio', 'pulseeq', 'oorarivippu', 'tvguard', 'appdisabler', 'secretmessage', 'liveguard', 'animalvoice', 'smsguard', 'launcher', 'vasanthi', 'weeklymoney', 'dailyvault', 'voicenotes', 'vocalremover')
        self.assertEqual([a for a in bundled if a['id'] not in ('kurippu', 'tamilkeyboard', 'phonetophone', 'dailycollection', 'filemanager', *dynamic_ids)],
                         [a for a in current['apps'] if a['id'] not in dynamic_ids])
        bundled_secret = next(a for a in bundled if a['id'] == 'secretmessage')
        live_secret = next(a for a in current['apps'] if a['id'] == 'secretmessage')
        self.assertEqual((bundled_secret['version'], live_secret['version']), ('1.1.3', '1.3.1'))
        for key in ('id', 'name', 'tamilName', 'packageName'):
            self.assertEqual(bundled_secret[key], live_secret[key])
        self.assertEqual((live_secret['size'], live_secret['sha256']),
                         (40597933, '9b495320492bdc18c7435ee7f03b5226eda4c6e06c1373b3709711008ff02c3d'))
        bundled_pulse = next(a for a in bundled if a['id'] == 'pulseeq')
        live_pulse = next(a for a in current['apps'] if a['id'] == 'pulseeq')
        self.assertEqual((bundled_pulse['version'], live_pulse['version']), ('1.14', '1.15'))
        for key in ('id', 'name', 'tamilName', 'packageName'):
            self.assertEqual(bundled_pulse[key], live_pulse[key])
        self.assertEqual((live_pulse['size'], live_pulse['sha256'], live_pulse['offlineOnly']),
                         (1449946, '8d7f5317949636fcfee5e5d184036161d1b5f0ee41e5c404de34515ea7af9e70', False))
        # Vocal Remover honest-catalog correction: it downloads its AI model over
        # INTERNET, so live feeds are not offline-only; the frozen snapshot keeps its flag.
        live_vocal = next(a for a in current['apps'] if a['id'] == 'vocalremover')
        self.assertFalse(live_vocal['offlineOnly'])
        # Voice Notes 1.3.5 honest-catalog correction: live feeds are not offline-only
        # (online HD neural playback plus automatic update checks); frozen snapshot keeps flag.
        live_notes = next(a for a in current['apps'] if a['id'] == 'voicenotes')
        self.assertFalse(live_notes['offlineOnly'])
        # DailyVault 0.6 honest-catalog correction: live feeds are not offline-only
        # (daily release-metadata check); the frozen snapshot keeps its flag.
        live_vault = next(a for a in current['apps'] if a['id'] == 'dailyvault')
        self.assertFalse(live_vault['offlineOnly'])
        bundled_radio = next(a for a in bundled if a['id'] == 'radio')
        live_radio = next(a for a in current['apps'] if a['id'] == 'radio')
        self.assertEqual((bundled_radio['version'], live_radio['version']), ('1.31', '1.35'))
        for key in ('id', 'name', 'tamilName', 'packageName'):
            self.assertEqual(bundled_radio[key], live_radio[key])
        source=(ROOT/'tamilanstore/src/main/java/com/universalrp/tamilanstore/LiveCatalog.kt').read_text()
        self.assertIn('const val URL = Catalog.WEBSITE + "catalog-v13.json"',source)
        self.assertIn('Catalog.WEBSITE + "catalog-v6.json"', source)
        self.assertIn('Catalog.WEBSITE + "catalog-v5.json"', source)

    def test_store_v5_adds_kurippu_and_keeps_old_feed_frozen(self):
        import tempfile
        snapshot = json.loads((ROOT/'tools/tests/store-027.json').read_text())
        with tempfile.TemporaryDirectory() as directory:
            module.write_catalogs(snapshot, directory)
            v4 = json.loads((Path(directory)/'catalog-v4.json').read_text())
            v5 = json.loads((Path(directory)/'catalog-v5.json').read_text())
        self.assertEqual(15, len(v4['apps']))
        self.assertEqual(16, len(v5['apps']))
        self.assertEqual({a['id'] for a in v4['apps']} | {'kurippu'}, {a['id'] for a in v5['apps']})
        self.assertEqual([a for a in snapshot['apps'] if a['id'] not in ('tamilkeyboard', 'phonetophone', 'dailycollection', 'filemanager')], v5['apps'])

    def test_store_v6_adds_verified_keyboard_without_changing_v5_identity_set(self):
        import tempfile
        snapshot = json.loads((ROOT/'tools/tests/store-027.json').read_text())
        with tempfile.TemporaryDirectory() as directory:
            module.write_catalogs(snapshot, directory)
            v5 = json.loads((Path(directory)/'catalog-v5.json').read_text())
            v6 = json.loads((Path(directory)/'catalog-v6.json').read_text())
        self.assertEqual(len(v5['apps']), 16)
        self.assertEqual(len(v6['apps']), 17)
        self.assertEqual({a['id'] for a in v5['apps']} | {'tamilkeyboard'}, {a['id'] for a in v6['apps']})
        frozen_v6 = dict(snapshot, apps=[a for a in snapshot['apps'] if a['id'] not in ('phonetophone', 'dailycollection', 'filemanager')])
        self.assertEqual(v6, frozen_v6)
        keyboard = next(a for a in v6['apps'] if a['id'] == 'tamilkeyboard')
        self.assertEqual((keyboard['packageName'], keyboard['version'], keyboard['size'], keyboard['sha256']),
                         ('com.universalrp.tamilkeyboard.experimental', '1.1', 178088, '264e1f8b5d513066609dc467d0bd35950aac137300be5ef9ebec8fc71c396c5a'))

    def test_store_v8_adds_only_daily_collection(self):
        import tempfile
        snapshot = json.loads((ROOT/"tools/tests/store-027.json").read_text())
        with tempfile.TemporaryDirectory() as directory:
            module.write_catalogs(snapshot, directory)
            v8 = json.loads((Path(directory)/'catalog-v8.json').read_text())
            v7 = json.loads((Path(directory)/'catalog-v7.json').read_text())
        self.assertEqual(v8, dict(snapshot, apps=[a for a in snapshot['apps'] if a['id'] != 'filemanager']))
        self.assertEqual([a for a in v8['apps'] if a['id'] != 'dailycollection'], v7['apps'])
        self.assertEqual(len(v8['apps']), 19)
        daily = next(a for a in v8['apps'] if a['id'] == 'dailycollection')
        self.assertEqual(daily['packageName'], 'com.universalrp.dailycollection.preview.notebook')
        self.assertIn(daily, json.loads((ROOT/'site/catalog-v8.json').read_text())['apps'])
        with tempfile.TemporaryDirectory() as directory, self.assertRaises(ValueError):
            module.write_catalogs(v7, directory)

    def test_store_v9_adds_only_smart_file_manager(self):
        import tempfile
        snapshot = json.loads((ROOT/"tools/tests/store-027.json").read_text())
        with tempfile.TemporaryDirectory() as directory:
            module.write_catalogs(snapshot, directory)
            v9 = json.loads((Path(directory)/'catalog-v9.json').read_text())
            v8 = json.loads((Path(directory)/'catalog-v8.json').read_text())
        self.assertEqual(v9, snapshot)
        self.assertEqual([a for a in v9['apps'] if a['id'] != 'filemanager'], v8['apps'])
        self.assertEqual((len(v8['apps']), len(v9['apps'])), (19, 20))
        files = next(a for a in v9['apps'] if a['id'] == 'filemanager')
        self.assertEqual((files['packageName'], files['version'], files['size'], files['sha256']),
                         ('com.universalrp.smartfiles', '0.5', 8845770,
                          'c3039848194d6c4358db01245f5b19abc931d1bf649cf9d6dd5b1c4d0c424aa6'))
        # Store 0.27 carries 0.5 in its own list. The feed it reads names what is published now:
        # 0.11 since 29 December 2026. Only the
        # version fields differ.
        live = next(a for a in json.loads((ROOT/'site/catalog-v9.json').read_text())['apps'] if a['id'] == 'filemanager')
        self.assertEqual((live['packageName'], live['version'], live['size'], live['sha256']),
                         ('com.universalrp.smartfiles', '0.11', 8881857,
                          'f10f6006a60d3fea62fd3b162e894c6838c7ce61d9c18d976f0c60ce9365a682'))
        self.assertEqual(live['url'], 'https://github.com/universalrp2003/RP-Android-Apps/releases/download/smart-file-manager-v0.11/Smart-File-Manager-v0.11.apk')
        self.assertEqual(live['releaseUrl'], 'https://github.com/universalrp2003/RP-Android-Apps/releases/tag/smart-file-manager-v0.11')
        # Presentation metadata (category/whatsNew, Store 0.33+) is outside the identity comparison;
        # the 0.27-era fixture predates it while the live feed carries the bundled snapshot's values.
        presentation = ('category', 'offlineOnly', 'whatsNewEn', 'whatsNewTa')
        self.assertEqual({k: v for k, v in live.items() if k not in ('version', 'url', 'size', 'sha256', 'releaseUrl') + presentation},
                         {k: v for k, v in files.items() if k not in ('version', 'url', 'size', 'sha256', 'releaseUrl') + presentation})
        # Store 0.26 refuses a feed with an app it does not know: its endpoint must not carry it.
        self.assertNotIn('filemanager', {a['id'] for a in json.loads((ROOT/'site/catalog-v8.json').read_text())['apps']})
        with tempfile.TemporaryDirectory() as directory, self.assertRaises(ValueError):
            module.write_catalogs(v8, directory)

    def test_store_v7_adds_phone_to_phone_and_preserves_v6(self):
        import tempfile
        snapshot = json.loads((ROOT/'tools/tests/store-027.json').read_text())
        with tempfile.TemporaryDirectory() as directory:
            module.write_catalogs(snapshot, directory)
            v6 = json.loads((Path(directory)/'catalog-v6.json').read_text())
            v7 = json.loads((Path(directory)/'catalog-v7.json').read_text())
        self.assertEqual(17, len(v6['apps']))
        self.assertEqual(18, len(v7['apps']))
        self.assertEqual({a['id'] for a in v6['apps']} | {'phonetophone'}, {a['id'] for a in v7['apps']})
        self.assertNotIn('phonetophone', {a['id'] for a in v6['apps']})
        app = next(a for a in v7['apps'] if a['id'] == 'phonetophone')
        # Regenerated from this snapshot, so v7 carries the snapshot's own pin: the published 1.3.3
        # that the bundled fallback also points at.
        self.assertEqual((app['packageName'], app['version'], app['size'], app['sha256']),
                         ('com.rpideas.phonetophone', '1.3.3', 78563783, '75f00a88ff8a9a100f3b6a3e5b3b7826ff7cebfc92cdbe3c3fdea255cf839e87'))
        source = (ROOT/'tamilanstore/src/main/java/com/universalrp/tamilanstore/LiveCatalog.kt').read_text()
        self.assertIn('const val URL = Catalog.WEBSITE + "catalog-v13.json"', source)
        self.assertIn('Catalog.WEBSITE + "catalog-v6.json"', source)
        self.assertIn('Catalog.WEBSITE + "catalog-v5.json"', source)

    def test_served_catalog_uses_exact_website_and_mirror_receipts(self):
        current=json.loads((ROOT/'site/catalog-v2.json').read_text())
        site=(ROOT/'site/index.html').read_text()
        pages=(ROOT/'.github/workflows/pages.yml').read_text()
        for app in current['apps']:
            asset=app['url'].split('/')[-1]
            tag=app['releaseUrl'].split('/')[-1]
            self.assertRegex(app['sha256'],r'^[a-f0-9]{64}$')
            self.assertEqual(app['url'],f'https://github.com/universalrp2003/RP-Android-Apps/releases/download/{tag}/{asset}')
            self.assertIn(f'data-name="{asset}" data-sha="{app["sha256"]}"',site)
            receipt = f'("{tag}", "{asset}", {app["size"]}, "{app["sha256"]}")'
            if tag == 'secret-message-v1.3.1':
                self.assertNotIn(receipt, pages)
                self.assertIn(f'releases/download/{tag}/{asset}', site)
            else:
                self.assertIn(receipt, pages)

class GalleryCatalogTest(unittest.TestCase):
    def test_current_store_and_legacy_feed(self):
        import tempfile
        current = json.loads((ROOT/'tamilanstore/src/main/assets/catalog.json').read_text())
        live = json.loads((ROOT/"site/catalog-v10.json").read_text())
        expected = current["apps"][:-4]
        sounds = next(app for app in expected if app["id"] == "animalvoice")
        # Honest-catalog correction: live feeds mark Animal Sounds not-offline-only (INTERNET
        # reference photos, BirdNET+ download, daily update check); the shipped fallback keeps its flag.
        sounds["offlineOnly"] = False
        guard = next(app for app in expected if app["id"] == "liveguard")
        self.assertEqual(guard["version"], "3.19")  # immutable Store 0.30 fallback
        receipt = json.loads((ROOT/"docs/live-guard-3.22-publication-receipt.json").read_text())
        guard.update(version=receipt["version"], size=receipt["bytes"], url=receipt["url"],
                     sha256=receipt["apk_sha256"], releaseUrl=guard["releaseUrl"].replace("v3.19", "v3.22"))
        keyboard = next(a for a in expected if a["id"] == "tamilkeyboard")
        pin = json.loads((ROOT/"docs/tamilan-keyboard-1.23-publication-receipt.json").read_text())
        keyboard.update(version=pin["version"], size=pin["bytes"], url=pin["url"], sha256=pin["apk_sha256"], releaseUrl=pin["release_url"])
        sms = next(a for a in expected if a["id"] == "smsguard")
        receipt = json.loads((ROOT/"docs/sms-guard-1.1.28-publication-receipt.json").read_text())
        self.assertEqual(sms["version"], "1.1.26")  # shipped Store fallback remains immutable
        sms.update(version="1.1.28", size=receipt["bytes"], sha256=receipt["sha256"],
                   url=sms["url"].replace("1.1.26", "1.1.28"),
                   releaseUrl=sms["releaseUrl"].replace("1.1.26", "1.1.28"))
        radio = next(a for a in expected if a["id"] == "radio")
        receipt = json.loads((ROOT/"docs/ramesh-radio-v1.35-publication-receipt.json").read_text())
        radio.update(version=receipt["version"], size=receipt["bytes"], sha256=receipt["sha256"],
                     url=receipt["url"], releaseUrl=receipt["release_url"])
        kurippu = next(app for app in expected if app["id"] == "kurippu")
        receipt = json.loads((ROOT/"docs/kurippu/approved-1.5.json").read_text())
        self.assertEqual(kurippu["version"], "1.4")  # shipped Store fallback remains immutable
        kurippu.update(version="1.5", size=receipt["bytes"], sha256=receipt["apk_sha256"],
                       url=receipt["url"], releaseUrl=receipt["release_url"])
        pulseeq = next(app for app in expected if app["id"] == "pulseeq")
        receipt = json.loads((ROOT/"docs/pulseeq/approved-1.15.json").read_text())
        self.assertEqual(pulseeq["version"], "1.14")  # shipped Store fallback remains immutable
        pulseeq.update(version="1.15", size=receipt["bytes"], sha256=receipt["apk_sha256"],
                       url=receipt["url"], releaseUrl=receipt["release_url"])
        # Honest-catalog correction: live feeds mark PulseEQ not-offline-only (daily
        # release-metadata check over INTERNET); the shipped fallback keeps its flag.
        pulseeq["offlineOnly"] = False
        oor = next(app for app in expected if app["id"] == "oorarivippu")
        receipt = json.loads((ROOT/"docs/oor-1.1.27-publication.json").read_text())
        self.assertEqual(oor["version"], "1.1.26")  # shipped Store fallback remains immutable
        oor.update(version="1.1.27", size=receipt["bytes"], sha256=receipt["apk_sha256"],
                   url=receipt["url"], releaseUrl=receipt["release_url"])
        # Honest-catalog correction: live feeds mark Oor Arivippu not-offline-only (network
        # weather/geocoding plus the daily update check); the shipped fallback keeps its flag.
        oor["offlineOnly"] = False
        tv = next(a for a in expected if a["id"] == "tvguard")
        receipt = json.loads((ROOT/"docs/tvguard-v1.5.13-publication-receipt.json").read_text())
        tv.update(version=receipt["version"], size=receipt["bytes"], sha256=receipt["apk_sha256"],
                  url=receipt["url"], releaseUrl=receipt["release_url"])
        # Honest-catalog correction: live feeds mark TV Guard not-offline-only (local web
        # transfer server on the home network); the shipped Store fallback keeps its flag.
        tv["offlineOnly"] = False
        gallery = next(a for a in expected if a["id"] == "smartgallery")
        authorization = json.loads((ROOT / "docs/smart-gallery-v0.12-publication-authorization.json").read_text())
        self.assertEqual(gallery["version"], "0.10")  # shipped Store fallback remains immutable
        gallery.update(version="0.12", size=authorization["apk_bytes"], sha256=authorization["apk_sha256"],
                       url=gallery["url"].replace("0.10", "0.12"),
                       releaseUrl=gallery["releaseUrl"].replace("v0.10", "v0.12"))
        # Honest-catalog correction: live feeds mark Smart Gallery not-offline-only
        # (INTERNET in its manifest); the shipped Store fallback keeps its flag.
        gallery["offlineOnly"] = False
        secret = next(a for a in expected if a["id"] == "secretmessage")
        self.assertEqual(secret["version"], "1.2.0")  # shipped Store fallback remains immutable
        secret.update(version="1.3.1", size=40597933, sha256="9b495320492bdc18c7435ee7f03b5226eda4c6e06c1373b3709711008ff02c3d",
                      url=secret["url"].replace("1.2.0", "1.3.1"),
                      releaseUrl=secret["releaseUrl"].replace("v1.2.0", "v1.3.1"))
        # Honest-catalog corrections: live feeds mark Secret Message and Phone to Phone
        # not-offline-only (network chat/calls plus the daily update check); the shipped
        # Store fallback snapshot keeps its original flag.
        secret["offlineOnly"] = False
        phone = next(a for a in expected if a["id"] == "phonetophone")
        phone.update(version="1.3.7", size=74763386, sha256="2b9030082d6e5bffc1de2f61461d2127e111dca9f491663b465af09079587768",
                     url=phone["url"].replace("1.3.6", "1.3.7"),
                     releaseUrl=phone["releaseUrl"].replace("v1.3.6", "v1.3.7"))
        phone["offlineOnly"] = False
        disabler = next(a for a in expected if a["id"] == "appdisabler")
        pin = json.loads((ROOT / "docs/appdisabler-0.6.0-publication-authorization.json").read_text())
        self.assertEqual(disabler["version"], "0.5.5")  # shipped Store fallback remains immutable
        disabler.update(version="0.6.0", size=9011468, sha256=pin["apk_sha256"],
                        url=disabler["url"].replace("0.5.5", "0.6.0"),
                        releaseUrl=disabler["releaseUrl"].replace("v0.5.5", "v0.6.0"))
        # Honest-catalog correction: live feeds mark System App Disabler not-offline-only
        # (daily read-only HTTPS update check); the shipped Store fallback keeps its flag.
        disabler["offlineOnly"] = False
        fm = next(a for a in expected if a["id"] == "filemanager")
        # Honest-catalog correction (owner, 2026-12-29): live feeds mark Smart File Manager
        # not-offline-only (local Wi-Fi transfer + daily release check); the shipped Store
        # fallback snapshot keeps its original flag.
        fm["offlineOnly"] = False
        # Honest-catalog correction (DailyVault 0.6): live feeds mark DailyVault
        # not-offline-only (daily foreground release-metadata check over INTERNET);
        # the shipped Store fallback snapshot keeps its original flag.
        vault = next(a for a in expected if a["id"] == "dailyvault")
        self.assertEqual(vault["version"], "0.5")  # shipped Store fallback remains immutable
        vault.update(version="0.6", size=1313236, sha256="544750a851eb7c15ec539fdc756f86947971366398cd9614cf334e5a8f2b8936",
                     url=vault["url"].replace("0.5", "0.6"),
                     releaseUrl=vault["releaseUrl"].replace("v0.5", "v0.6"),
                     whatsNewEn="Stale error text no longer appears in newly opened dialogs, language now syncs with the other RP apps, times follow your phone clock setting, and Help / About lists our apps and links.",
                     whatsNewTa="புதிதாகத் திறக்கும் உரையாடல்களில் பழைய பிழைச் செய்தி தெரியாது; மொழி மற்ற RP செயலிகளுடன் ஒத்திருக்கும்; நேரம் போனின் அமைப்பைப் பின்பற்றும்; உதவி / பற்றியில் செயலிப் பட்டியலும் இணைப்புகளும் சேர்ந்தன.")
        vault["offlineOnly"] = False
        # Honest-catalog correction (Voice Notes 1.3.5): live feeds mark Voice Notes
        # not-offline-only (online HD neural playback + automatic update checks);
        # the shipped Store fallback snapshot keeps its original flag.
        # Honest-catalog correction: live feeds mark Vocal Remover not-offline-only
        # (one-time AI model download over INTERNET); shipped fallback keeps its flag.
        vocal = next(a for a in expected if a["id"] == "vocalremover")
        self.assertEqual(vocal["version"], "0.1.16")  # shipped Store fallback remains immutable
        vocal.update(version="0.1.17", size=22773778, sha256="025975e7938cd139ea8c803b2ae2568d7b85495049b90bb7d1555b70fe1959bb",
                     url=vocal["url"].replace("0.1.16", "0.1.17"),
                     releaseUrl=vocal["releaseUrl"].replace("v0.1.16", "v0.1.17"),
                     whatsNewEn="Vocals-only, Both stems, and Karaoke guide modes, multi-format audio & MP4 video input, seek/speed/pitch player controls, and Android 15/16 service timeout fix.",
                     whatsNewTa="குரல் மட்டும், இரண்டும் மற்றும் கரோக்கி வழிகாட்டி வகைகள், பல ஒலி மற்றும் MP4 உள்ளீடு, தேடல்/வேகம்/சுருதி கட்டுப்பாடுகள் மற்றும் Android 15/16 சேவை பாதுகாப்பு.")
        vocal["offlineOnly"] = False
        notes = next(a for a in expected if a["id"] == "voicenotes")
        self.assertEqual(notes["version"], "1.3.4")  # shipped Store fallback remains immutable
        notes.update(version="1.3.5", size=1952870, sha256="913c2f27977a5024377a17ae6160bb9730d292f73b375fbb061139b45102b1fe",
                     url=notes["url"].replace("1.3.4", "1.3.5"),
                     releaseUrl=notes["releaseUrl"].replace("v1.3.4", "v1.3.5"),
                     whatsNewEn="Swapped Tamil/English labels fixed, language switches apply at once while dictating, leaving the app releases the microphone, deleting a note now asks first, and cleartext traffic is off.",
                     whatsNewTa="மாறிய தமிழ்/ஆங்கிலச் சொற்கள் சரி செய்யப்பட்டன; பேசும்போது மொழி மாற்றம் உடனே செயல்படும்; செயலியை விட்டு வெளியேறினால் மைக் உடனே நிற்கும்; குறிப்பை நீக்குவதற்கு முன் உறுதிப்படுத்தல் கேட்கும்; மறைகுறியில்லா இணையம் முடக்கப்பட்டது.")
        notes["offlineOnly"] = False
        pin = json.loads((ROOT / "docs/smart-file-manager-v0.11-publication-authorization.json").read_text())
        self.assertEqual(fm["version"], "0.10")  # shipped Store fallback remains immutable
        fm.update(version="0.11", size=pin["apk_bytes"], sha256=pin["apk_sha256"],
                  url=fm["url"].replace("0.10", "0.11"),
                  releaseUrl=fm["releaseUrl"].replace("v0.10", "v0.11"))
        self.assertEqual(expected, live["apps"])
        self.assertEqual(live["apps"][-1]["version"], "0.12")
        self.assertEqual(live["apps"][-1]["sha256"], "6840ea24867c975f201045eb4dce6237e61836b5a6b6acf11daeacaab39c05d7")
        with tempfile.TemporaryDirectory() as directory:
            self.assertEqual([a["version"] for a in current["apps"][-4:-2]], ["0.10", "0.7"])
            latest = json.loads((ROOT/"site/catalog-v13.json").read_text())
            self.assertEqual([a["version"] for a in latest["apps"][-4:-2]], ["0.15", "0.11"])
            module.write_catalogs(latest, directory)
            for v in (9, 10, 11, 12, 13):
                name = f'catalog-v{v}.json'
                self.assertEqual(json.loads((Path(directory)/name).read_text())["apps"], json.loads((ROOT/'site'/name).read_text())["apps"])
