from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]


class FreshInstallMigrationTest(unittest.TestCase):
    def test_site_warns_before_uninstall_in_english_and_tamil(self):
        site = (ROOT / 'site/index.html').read_text()
        self.assertNotIn('class="migration-notice"', site)
        self.assertIn('id="signing-limitation"', site)
        self.assertIn('href="#signing-limitation"', site)
        self.assertIn('Uninstalling may erase local data.', site)
        self.assertIn('Play Protect எச்சரித்தால் நிறுத்துங்கள்', site)
        self.assertIn('docs/fresh-install-signing-migration.md', site)

    def test_website_links_and_mirror_inventory_match_verified_releases(self):
        site = (ROOT / 'site/index.html').read_text()
        pages = (ROOT / '.github/workflows/pages.yml').read_text()
        releases = (
            ('sms-guard-v1.1.28', 'SMS-Guard-v1.1.28.apk', '1.1.28', 1901697, '5bbbd803ee4bfab7b34e1d7b6ef4689dc558b7ae4618339ee6fe2a6014a997b4'),
            ('vasanthi-ai-v1.1.7', 'Vasanthi-AI-v1.1.7.apk', '1.1.7', 38508151, 'f1a8a6ca4c45a5d13e967ef5970346a92896ee8fc313b0eab84a2678fbbe3606'),
            ('oor-arivippu-v1.1.27', 'Oor-Arivippu-v1.1.27.apk', '1.1.27', 1806523, '24b4baa8084cb617ff921b3842957e29a1c29d2bd64cc135ff62c9b2728578f1'),
            ('daily-vault-v0.6', 'DailyVault-v0.6.apk', '0.6', 1313236, '544750a851eb7c15ec539fdc756f86947971366398cd9614cf334e5a8f2b8936'),
            ('tamilan-store-v0.35', 'Tamilan-Store-v0.35.apk', '0.35', 1385267, '04e61e615360d6fcd46165d49038318d2b76a2820599235c51814999a4322b2c'),
            ('elderly-launcher-v1.9', 'Elderly-Launcher-v1.9.apk', '1.9', 1093887, 'dcf6615699624102556a65378242a1318ab91a69087fabff60a8eb9b132dc9bb'),
            ('voice-notes-v1.3.5', 'Voice-Notes-v1.3.5.apk', '1.3.5', 1952870, '913c2f27977a5024377a17ae6160bb9730d292f73b375fbb061139b45102b1fe'),
            ('live-guard-v3.24', 'CleanSweep-v3.24.apk', '3.24', 2924168, '138199c54f80cbcb0aaef0eedb929f02eea9f6609d5c2c18f3856cb6f99fa58f'),
            ('ramesh-radio-v1.35', 'Ramesh-Radio-v1.35.apk', '1.35', 2774741, 'f27eb7adb96dc356e63a951e2500a6ddfd8f8c10838bf607b5910f59e578c0f4'),
            ('pulseeq-v1.15', 'PulseEQ-v1.15.apk', '1.15', 1449946, '8d7f5317949636fcfee5e5d184036161d1b5f0ee41e5c404de34515ea7af9e70'),
            ('rp-vocal-remover-studio-v0.1.17', 'RP-Vocal-Remover-Studio-v0.1.17.apk', '0.1.17', 22773778, '025975e7938cd139ea8c803b2ae2568d7b85495049b90bb7d1555b70fe1959bb'),
        )
        for tag, asset, version, size, digest in releases:
            with self.subTest(asset=asset):
                matching_rows = [m.group(0) for m in re.finditer(r'<tr>.*?</tr>', site[site.index('<section class="latest"'):], re.S) if asset in m.group(0)]
                self.assertEqual(len(matching_rows), 1, asset)
                self.assertIn(f'<td class="lver">v{version}</td>', matching_rows[0])
                self.assertIn(f'data-apk="apks/{asset}"', matching_rows[0])
                self.assertIn(f'data-sha="{digest}"', matching_rows[0])
                self.assertIn(f'releases/download/{tag}/{asset}', matching_rows[0])
                self.assertIn(f'("{tag}", "{asset}", {size}, "{digest}")', pages)
                self.assertIn(f'test -s site/apks/{asset}', pages)
                self.assertNotIn(f'test -s site/apks/{asset[:-4]}.zip', pages)

    def test_owner_requested_localized_display_names(self):
        def string_value(path, name):
            text = (ROOT / path).read_text()
            match = re.search(r'<string name="' + re.escape(name) + r'">([^<]+)</string>', text)
            self.assertIsNotNone(match, path)
            return match.group(1)

        self.assertEqual(string_value('cleaner/src/main/res/values/strings.xml', 'app_name'), 'Live Guard')
        self.assertEqual(string_value('cleaner/src/main/res/values-ta/strings.xml', 'app_name'), 'கைபேசி காவலன்')
        self.assertEqual(string_value('radio/src/main/res/values/strings.xml', 'app_name'), 'Ramesh Radio')
        self.assertEqual(string_value('radio/src/main/res/values-ta/strings.xml', 'app_name'), 'தமிழன் வானொலி')
        self.assertEqual(string_value('vocalremover/src/main/res/values-ta/strings.xml', 'app_name'), 'இசை மட்டும் வேண்டும்')
        self.assertEqual((ROOT / 'cleaner/fastlane/metadata/android/en-US/title.txt').read_text().strip(), 'Live Guard')
        self.assertEqual((ROOT / 'cleaner/fastlane/metadata/android/ta-IN/title.txt').read_text().strip(), 'கைபேசி காவலன்')
        self.assertEqual((ROOT / 'radio/fastlane/metadata/android/ta-IN/title.txt').read_text().strip(), 'தமிழன் வானொலி')
        sister_apps = (ROOT / 'shared/src/main/java/com/universalrp/updates/SisterApps.kt').read_text()
        self.assertIn('tamilName = "தமிழன் வானொலி"', sister_apps)
        self.assertIn('tamilName = "இசை மட்டும் வேண்டும்"', sister_apps)
        catalog = (ROOT / 'tamilanstore/src/main/assets/catalog.json').read_text()
        self.assertIn('"tamilName": "தமிழன் வானொலி"', catalog)
        self.assertIn('"tamilName": "இசை மட்டும் வேண்டும்"', catalog)
        site = (ROOT / 'site/index.html').read_text()
        self.assertIn('(கைபேசி காவலன்)', site)
        self.assertIn('(தமிழன் வானொலி)', site)
        self.assertIn('(இசை மட்டும் வேண்டும்)', site)

    def test_replacement_releases_have_unique_version_codes_and_migration_notes(self):
        modules = {
            # 3.24 is published: the Daily Prices repair (the published file parses on Android's own
            # org.json, one rupee sign per row, an unread price stays unread, the sheet fetches on
            # first open, "Preview speech" checks every enabled category). Its candidate APK was
            # installed on the owner's phone and the price screen checked against live rates; the
            # published zip is a rebuild of the same sources.
            'cleaner': ('3.24', '129', 'live-guard-v3.24'),
            'radio': ('1.35', '35', 'ramesh-radio-v1.35'),
            # 1.15 is the owner-authorized candidate (audio focus and headphone-unplug
            # handling, player-listener and device-effect race fixes, foreground-service
            # type fix for older Android versions).
            'equalizer': ('1.15', '16', 'pulseeq-v1.15'),
            'vocalremover': ('0.1.17', '18', 'rp-vocal-remover-studio-v0.1.17'),
            # 1.1.27 is the owner-authorized candidate (shared TTS utterance listener with
            # per-utterance audio-focus release, guarded foreground-service start, weather
            # check reentrancy guard, API-30+ display rotation for the ball compass).
            'oorarivippu': ('1.1.27', '32', 'oor-arivippu-v1.1.27'),
            # 1.1.26 is published (a received SMS is read aloud, and on time).
            'smsguard': ('1.1.28', '34', 'sms-guard-v1.1.28'),
            'voicenotes': ('1.3.5', '9', 'voice-notes-v1.3.5'),
            'expensetracker': ('1.2', '3', 'expense-tracker-v1.2'),
            'vasanthi': ('1.1.7', '10', 'vasanthi-ai-v1.1.7'),
            'podcast': ('1.6', '8', 'tamil-podcast-v1.6'),
            'launcher': ('1.9', '10', 'elderly-launcher-v1.9'),
            'dailyvault': ('0.6', '6', 'daily-vault-v0.6'),
            'tamilanstore': ('0.35', '37', 'tamilan-store-v0.35'),
        }
        sister_apps = (ROOT / 'shared/src/main/java/com/universalrp/updates/SisterApps.kt').read_text()
        self.assertRegex(sister_apps, r'tagPrefix = "tamilan-store", version = "0\.35", publishedVersion = "0\.35"')
        seen_codes = {}
        for module, (expected_version, expected_code, slug) in modules.items():
            gradle = (ROOT / module / 'build.gradle.kts').read_text()
            version = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
            code = re.search(r'versionCode\s*=\s*(\d+)', gradle)
            self.assertIsNotNone(version, module)
            self.assertIsNotNone(code, module)
            self.assertEqual(version.group(1), expected_version, module)
            self.assertEqual(code.group(1), expected_code, module)
            self.assertNotIn((module, expected_code), seen_codes)
            seen_codes[(module, expected_code)] = slug
            note = (ROOT / 'releases' / f'{slug}.md').read_text()
            self.assertIn('## தமிழ்', note, slug)
            self.assertRegex(note.lower(), r'uninstall|fresh.install|கையொப்ப')
            self.assertRegex(note.lower(), r'local data|uninstalling may erase|without uninstalling or clearing data|தரவு அழிய|தரவு.*அழிய')

    def test_verified_replacement_release_digests_are_recorded(self):
        evidence = (ROOT / 'docs/published-release-digests.md').read_text()
        for release in (
            ('SMS-Guard-v1.1.16.apk', 'db279d30f2ff32606cf808172c91686b3641cdf2f07eb113813a03ddd74ba2df'),
            ('SMS-Guard-v1.1.11.apk', '9fd0aa043eaf261c061b214a27d4427dc73d66eee8a1a23c9dd3697d9f6f0604'),
            ('Vasanthi-AI-v1.1.5.apk', '4b3c98a446f040d5e754eeee22065412ec1e6e756bf427001418e3b100182fa6'),
            ('Vasanthi-AI-v1.1.6.apk', '5b59ba8dbe7cf2624ac3e50000547350dd6b6af846f38a39010e2ba5feadc829'),
            ('Tamilan-Store-v0.16.apk', '7bf87fc4508db6f3e034ddc86fbef2121ce12593259f086efc5e8dadac27c552'),
            ('Tamilan-Store-v0.18.apk', 'e7e84269975c2aa0aa3e5e05d01c424c4dc6d515e40deb910231f7ecf06468b4'),
            ('Oor-Arivippu-v1.1.10.apk', '7a526fc54ac2ed07a5f972cfa030b9eb71ac77c5d1a16151c50803e9b0d7ceaa'),
            ('Tamil-Podcast-Player-v1.6.apk', 'f654c5966d59daf5ff1489e503f97db53e20e202c93eacee91cb5b12597e04ec'),
            ('DailyVault-v0.5.apk', '8842606659442a1e2b8c7d28fd2affac56bb40c0bc679acf86785f3167903d55'),
            ('Tamilan-Store-v0.7.apk', 'b6618ea5e101c23ce4aada39b28820e9840bd1eede03140ff2582255fe4fd8fe'),
            ('Tamilan-Store-v0.6.apk', '7a87496f70977cbc8b3085f5af442247b52abf59fab2723c0290de9b4659653f'),
            ('Expense-Tracker-v1.2.apk', '286ea8027042b014fb2f8a28198ee01b569eb270577993189c2f5d7be3277108'),
            ('Elderly-Launcher-v1.5.apk', 'c4cb41847576be63e78270672fee80b40b872fa5c9a3984482643233988b5f39'),
            ('Voice-Notes-v1.3.3.apk', '71aba878bc85419933f6d8050626bcf19056f76c4cac7806e8f899efca404d35'),
            ('CleanSweep-v2.75.apk', '2e7ccf2123695e990c74eeda082109bd3d5ce7a916bb3ecf0465f8098137fcbf'),
            ('Ramesh-Radio-v1.29.apk', '11cdb90c4919a13ca23247cf9ba505a13b63b3185f78afa2a5568c79a1af210d'),
            ('PulseEQ-v1.11.apk', 'bcfb6a606d831ad935efe024bae4960ed33ececcb67157ae408f57c596c43e4a'),
            ('PulseEQ-v1.14.apk', '720ccf9254b704b7f92054d8b2160ef645d1aef0d405501aae9e7838211b808b'),
            ('PulseEQ-v1.15.apk', '8d7f5317949636fcfee5e5d184036161d1b5f0ee41e5c404de34515ea7af9e70'),
            ('RP-Vocal-Remover-Studio-v0.1.16.apk', '6d0b04cd63f18bcb82bd2512d71c0985737268752007d96ccc4327558d38489e'),
            ('RP-Vocal-Remover-Studio-v0.1.17.apk', '025975e7938cd139ea8c803b2ae2568d7b85495049b90bb7d1555b70fe1959bb'),
        ):
            with self.subTest(asset=release[0]):
                self.assertIn(release[0], evidence)
                self.assertIn(release[1], evidence)

    def test_store_and_vault_workflow_runs_one_candidate_or_release_at_a_time(self):
        workflow = (ROOT / '.github/workflows/new-apps-public-release.yml').read_text()
        self.assertIn('required: true', workflow)
        self.assertIn('default: false', workflow)
        self.assertIn('- tamilanstore', workflow)
        self.assertIn('- dailyvault', workflow)
        self.assertIn("echo 'version=0.27'", workflow)
        self.assertNotIn("echo 'version=0.24'", workflow)
        self.assertIn("echo 'version=0.6'", workflow)
        self.assertIn('app: ${{ fromJSON(', workflow)
        self.assertIn("format('[\"{0}\"]', inputs.app)", workflow)
        self.assertIn("if: ${{ env.PUBLISH_REQUESTED == 'true' }}", workflow)
        self.assertIn('[publish-tamilanstore]', workflow)
        self.assertIn('[publish-dailyvault]', workflow)
        self.assertIn('published_digest', workflow)
        self.assertIn('RP_RELEASE_KEYSTORE_BASE64', workflow)
        self.assertNotIn('specs=("tamilan-store 0.6', workflow)

    def test_build_apk_workflow_requires_one_app_and_defaults_to_candidate(self):
        workflow = (ROOT / '.github/workflows/build-apk.yml').read_text()
        self.assertIn('Build one app. Use "all" to build and check every app together; "all" cannot publish.', workflow)
        self.assertIn('default: false', workflow)
        self.assertIn('APP_TO_PUBLISH: ${{ inputs.app }}', workflow)
        self.assertIn('Publishing exactly one selected app', workflow)
        self.assertIn("github.event_name == 'push' && (contains", workflow)
        self.assertIn('The commit subject must contain exactly one app-specific publish marker', workflow)
        self.assertIn('cleaner) SELECTED_TAG=', workflow)
        self.assertIn('radio) SELECTED_TAG=', workflow)
        self.assertIn('equalizer) SELECTED_TAG=', workflow)
        self.assertIn('vocalremover) SELECTED_TAG=', workflow)
        self.assertIn('if [[ "$APP_TO_PUBLISH" == "cleaner" ]] && [', workflow)
        for marker in ('[publish-liveguard]', '[publish-radio]', '[publish-pulseeq]', '[publish-vocalremover]'):
            self.assertIn(marker, workflow)

    def test_every_standalone_release_workflow_defaults_to_candidate_only(self):
        names = (
            'expensetracker-release.yml', 'launcher-release.yml',
            'oorarivippu-release.yml', 'podcast-release.yml', 'smsguard-release.yml',
            'vasanthi-release.yml', 'voicenotes-release.yml',
        )
        for name in names:
            workflow = (ROOT / '.github/workflows' / name).read_text()
            self.assertIn('workflow_dispatch:', workflow, name)
            self.assertIn('publish:', workflow, name)
            self.assertIn('default: false', workflow, name)
            self.assertIn("github.event_name == 'push'", workflow, name)
            self.assertIn('PUBLISH_REQUESTED:', workflow, name)
            if name == 'smsguard-release.yml':
                self.assertIn('CANDIDATE VERIFIED ONLY:', workflow)
                self.assertLess(workflow.index('if [[ "$PUBLISH_REQUESTED" != "true" ]]'), workflow.index('gh release create'))
            else:
                self.assertIn("if: ${{ env.PUBLISH_REQUESTED == 'true' }}", workflow, name)


if __name__ == '__main__':
    unittest.main()
