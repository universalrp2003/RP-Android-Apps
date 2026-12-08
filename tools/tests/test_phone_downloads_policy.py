"""Source-level guardrails; runtime MediaStore behavior is tested on Android emulators."""
import pathlib
import subprocess
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / 'secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest'

class PhoneDownloadsPolicy(unittest.TestCase):
    def test_scoped_and_legacy_exports_are_transactional(self):
        source = (SRC / 'PhoneDownloads.kt').read_text()
        self.assertIn('Download/Phone to Phone/', source)
        self.assertIn('MediaStore.Downloads.IS_PENDING, 1', source)
        self.assertIn('MediaStore.Downloads.IS_PENDING, 0', source)
        self.assertIn('copyVerified(input, it, offer)', source)
        self.assertIn('OsConstants.O_EXCL', source)
        self.assertIn('OsConstants.O_NOFOLLOW', source)
        self.assertIn('Os.rename(temporary.absolutePath, target.absolutePath)', source)
        self.assertIn('Os.fstat(reserved).st_ino', source)
        self.assertIn('resolver.delete(uri', source)
        self.assertNotIn('FLAG_GRANT_WRITE_URI_PERMISSION', source)
        self.assertIn('VERSION_CODES.P', source)

    def test_phone_candidate_requires_android_ten_and_tests_scoped_storage(self):
        build = (ROOT / 'secretmessage/phone-to-phone/app/build.gradle.kts').read_text()
        manifest = (ROOT / 'secretmessage/phone-to-phone/app/src/main/AndroidManifest.xml').read_text()
        script = (ROOT / 'secretmessage/phone-to-phone/run-scoped-download-emulator.sh').read_text()
        gate = (ROOT / '.github/workflows/secret-message-wifi-test.yml').read_text()
        self.assertIn('minSdk = 29', build)
        self.assertIn('versionName = "1.3.6"', build)
        self.assertIn('versionCode = 10', build)
        for permission in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
            self.assertIn(f'android:name="android.permission.{permission}" tools:node="remove"', manifest)
        self.assertIn('system-images;android-29;google_apis;x86_64', script)
        self.assertIn('completedCopyRecoversAfterCrashAndNeverRecreatesDeletedCopy', script)
        self.assertIn('failedVerificationDoesNotExposeIncompleteDownload', script)
        self.assertIn('run-scoped-download-emulator.sh', gate)

    def test_android_sdk_badging_guard_accepts_both_aapt2_field_names_only_for_29(self):
        pattern = r"^(min)?sdkversion:[[:space:]]*'29'$"
        for line in ("sdkVersion:'29'", "minSdkVersion:'29'"):
            self.assertEqual(0, subprocess.run(['grep', '-Eiq', pattern], input=line, text=True).returncode)
        for line in ("minSdkVersion:'28'", "targetSdkVersion:'29'", "sdkVersion:'30'", ''):
            self.assertNotEqual(0, subprocess.run(['grep', '-Eiq', pattern], input=line, text=True).returncode)
        script = (ROOT / 'secretmessage/phone-to-phone/build-phone-to-phone.sh').read_text()
        self.assertIn(pattern, script)

    def test_restart_retry_and_privacy_notice(self):
        mailbox = (SRC / 'AttachmentMailbox.kt').read_text()
        panel = (SRC / 'AttachmentMailboxPanel.kt').read_text()
        session = (SRC / 'LanChatSession.kt').read_text()
        self.assertIn('storage.completedPeerPins()', mailbox)
        self.assertIn('storage.openCompleted(peerPin, offer)', mailbox)
        self.assertIn('PhoneDownloads.export(app, offer)', mailbox)
        self.assertIn('attachmentMailbox.retryDownloads(pin)', session)
        self.assertIn('They remain after chat deletion or expiry.', panel)
        self.assertIn('permission.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))', panel)
        self.assertIn('PhoneDownloads.enabled(context)', panel)

    def test_publisher_checks_exact_source_and_only_creates_draft_when_requested(self):
        workflow = (ROOT / '.github/workflows/phone-to-phone-publish-tested.yml').read_text()
        self.assertIn("'merge-base', '--is-ancestor', candidate, checkout", workflow)
        self.assertIn("assert changed <= allowed", workflow)
        allowed = workflow.split("allowed = {", 1)[1].split("}", 1)[0]
        self.assertNotIn("secretmessage/", allowed)
        self.assertNotIn("**", allowed)
        self.assertIn("versionCode='$code'", workflow)
        for title in ('Create the draft release', 'Verify the draft asset'):
            block = workflow.split('- name: ' + title, 1)[1].split('- name:', 1)[0]
            self.assertIn("if: ${{ env.PUBLISH == 'true' }}", block)
