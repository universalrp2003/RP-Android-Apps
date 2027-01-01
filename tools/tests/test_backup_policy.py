"""Every shipping app must keep android:allowBackup="false", as PRIVACY.md promises.

This is a source-level gate, not a build: it parses each module's AndroidManifest.xml and
reads the <application android:allowBackup> attribute. It exists because Podcast Player
shipped with allowBackup="true" while PRIVACY.md said every app disables Android backup, so
podcast subscriptions and played progress were eligible for cloud backup and device
transfer. Nothing detected that drift because no test read the manifests.

Fails closed: a manifest that has no <application> tag, or one without an explicit
allowBackup attribute, is reported rather than assumed safe.
"""

import pathlib
import re
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[2]

# Every module that produces an installable APK. Keep in step with settings.gradle.kts.
SHIPPING_MANIFESTS = (
    "cleaner/src/main/AndroidManifest.xml",
    "equalizer/src/main/AndroidManifest.xml",
    "radio/src/main/AndroidManifest.xml",
    "vocalremover/src/main/AndroidManifest.xml",
    "oorarivippu/src/main/AndroidManifest.xml",
    "smsguard/src/main/AndroidManifest.xml",
    "voicenotes/src/main/AndroidManifest.xml",
    "expensetracker/src/main/AndroidManifest.xml",
    "vasanthi/src/main/AndroidManifest.xml",
    "podcast/src/main/AndroidManifest.xml",
    "launcher/src/main/AndroidManifest.xml",
    "tamilanstore/src/main/AndroidManifest.xml",
    "dailyvault/src/main/AndroidManifest.xml",
    "tvguard/app/src/main/AndroidManifest.xml",
    "appdisabler/app/src/main/AndroidManifest.xml",
    "weeklymoney/app/src/main/AndroidManifest.xml",
    "sitekanakku/app/src/main/AndroidManifest.xml",
    "animalvoice/app/src/main/AndroidManifest.xml",
    "kurippu/app/src/main/AndroidManifest.xml",
    "filemanager/app/src/main/AndroidManifest.xml",
    "smartgallery/app/src/main/AndroidManifest.xml",
    "announcer/src/main/AndroidManifest.xml",
    "voiceengine/src/main/AndroidManifest.xml",
    "speechengine/src/main/AndroidManifest.xml",
    "tamilkeyboard/app/src/main/AndroidManifest.xml",
    "rpastrology/app/src/main/AndroidManifest.xml",
    "secretmessage/product/src/main/AndroidManifest.xml",
)

# The isolated candidate must pass the same gate; missing manifests fail too.
if 'include(":dailycollection")' in (ROOT / 'settings.gradle.kts').read_text():
    SHIPPING_MANIFESTS += ('dailycollection/app/src/main/AndroidManifest.xml',)

ANDROID = "{http://schemas.android.com/apk/res/android}"


def manifest_paths():
    """The listed manifests, plus a guard that the list cannot silently go stale."""
    return [ROOT / relative for relative in SHIPPING_MANIFESTS]


def check_manifest(path):
    """Return the allowBackup value, or None when the attribute is absent."""
    root = ET.parse(path).getroot()
    application = root.find("application")
    if application is None:
        raise AssertionError(f"{path}: no <application> element")
    return application.get(f"{ANDROID}allowBackup")


class BackupPolicyTest(unittest.TestCase):
    def test_every_shipping_manifest_disables_backup(self):
        for path in manifest_paths():
            with self.subTest(manifest=str(path.relative_to(ROOT))):
                self.assertTrue(path.is_file(), f"missing manifest: {path}")
                self.assertEqual(
                    check_manifest(path),
                    "false",
                    f"{path.relative_to(ROOT)} must set android:allowBackup=\"false\" "
                    "to match PRIVACY.md",
                )

    def test_manifest_list_covers_every_module_with_an_application_manifest(self):
        """A new app module must be added here, not silently skipped."""
        found = {
            str(p.relative_to(ROOT))
            for p in ROOT.glob("*/src/main/AndroidManifest.xml")
        }
        found |= {str(p.relative_to(ROOT)) for p in ROOT.glob("*/*/src/main/AndroidManifest.xml")}
        # :shared / :shared-voice are libraries, not installable APKs: their
        # (empty) manifests merge into consuming apps, whose own manifests
        # carry allowBackup.
        found.discard("shared/src/main/AndroidManifest.xml")
        found.discard("shared-voice/src/main/AndroidManifest.xml")
        missing = sorted(found - set(SHIPPING_MANIFESTS))
        self.assertEqual(missing, [], f"add these manifests to SHIPPING_MANIFESTS: {missing}")

    def test_privacy_policy_still_states_the_same_rule(self):
        privacy = (ROOT / "PRIVACY.md").read_text(encoding="utf-8")
        self.assertIn("allowBackup=false", privacy)
        self.assertNotRegex(
            privacy,
            re.compile(r"allowBackup=true", re.IGNORECASE),
            "the privacy policy must not claim any app enables Android backup",
        )


if __name__ == "__main__":
    unittest.main()
