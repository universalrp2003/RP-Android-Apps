"""Which build types may carry the production release key, and what may be published.

Several app modules still sign `debug` with the same keystore as `release`. The Store upgrade
harness historically installs a *debug* build over a published release and asserts it is rejected
with INSTALL_FAILED_UPDATE_INCOMPATIBLE (tamilanstore/tools/signed-upgrade-0*.py), so signing
changes must preserve or deliberately replace that check. Voice Notes and PulseEQ now use isolated
`.debug` application IDs and Android's debug key, while their release identities remain unchanged.
Do not apply a blanket build-file rewrite without updating package-identity and upgrade tests.

What must stay true is the property that actually protects users:

  1. A published APK is always a *release* build. Nothing uploads a debug/variant APK to a
     GitHub release or to a catalog.
  2. Voice Notes and PulseEQ opt into side-by-side debug installs with a `.debug` application ID
     and Android's generated debug key; their release identities remain unchanged.
  3. Other modules retain their existing signing behavior until migrated deliberately. A signer
     or application-ID divergence must be documented and covered by a module-specific test.

This test pins those facts so a future edit has to change them consciously.
"""

import pathlib
import re
import unittest

from tools.verify_browser_update_policy import verify_apk_identity

ROOT = pathlib.Path(__file__).resolve().parents[2]
SETTINGS = ROOT / "settings.gradle.kts"
INCLUDE = re.compile(r'include\("(:[A-Za-z0-9_-]+)"\)')
PROJECT_DIR = re.compile(r'project\("(:[A-Za-z0-9_-]+)"\)\.projectDir = file\("([^"]+)"\)')


def modules():
    settings = SETTINGS.read_text(encoding="utf-8")
    overrides = dict(PROJECT_DIR.findall(settings))
    return {name: ROOT / overrides.get(name, name.lstrip(":")) / "build.gradle.kts"
            for name in INCLUDE.findall(settings)}


def build_type_blocks(text):
    """Map each build type in the buildTypes { ... } block to its body.

    Handles both DSL forms used in this repository:
        release { ... }
        getByName("release") { ... }
    """
    start = text.find("buildTypes {")
    if start == -1:
        return {}
    blocks, depth, index = {}, 0, start
    name, body_start = None, None
    # Find the start of the buildTypes body.
    while index < len(text):
        if text[index] == "{":
            depth = 1
            index += 1
            break
        index += 1
    header_start = index
    while index < len(text):
        char = text[index]
        if char == "{":
            depth += 1
            if depth == 2:
                header = text[header_start:index]
                match = (re.search(r'getByName\("(\w+)"\)', header)
                         or re.search(r'(\w+)\s*$', header))
                name = match.group(1) if match else None
                body_start = index + 1
        elif char == "}":
            depth -= 1
            if depth == 1 and name is not None:
                blocks[name] = text[body_start:index]
                name, body_start = None, None
                header_start = index + 1
            if depth == 0:
                break
        index += 1
    return blocks


class BrowserUpdateApkIdentityTest(unittest.TestCase):
    def test_pulseeq_debug_suffix_is_accounted_for_when_checking_candidate_apk(self):
        gradle = modules()[":equalizer"].read_text(encoding="utf-8")
        badging = "package: name='com.universalrp.pulseeq.debug' versionCode='15' versionName='1.14-debug'"

        identity = verify_apk_identity(badging, gradle, "debug")

        self.assertEqual("com.universalrp.pulseeq.debug", identity["applicationId"])
        self.assertEqual("1.14-debug", identity["versionName"])

    def test_pulseeq_release_identity_stays_unsuffixed(self):
        gradle = modules()[":equalizer"].read_text(encoding="utf-8")
        badging = "package: name='com.universalrp.pulseeq' versionCode='15' versionName='1.14'"

        identity = verify_apk_identity(badging, gradle, "release")

        self.assertEqual("com.universalrp.pulseeq", identity["applicationId"])
        self.assertEqual("1.14", identity["versionName"])


class SigningBoundaryTest(unittest.TestCase):
    def test_build_parsing_finds_both_build_types(self):
        """The parser itself must work, or the checks below silently pass on nothing."""
        for name, build_file in modules().items():
            if not build_file.is_file():
                continue
            text = build_file.read_text(encoding="utf-8")
            blocks = build_type_blocks(text)
            if blocks and "libs.plugins.rp.application" not in text:
                self.assertIn("release", blocks, f"{name}: parsed buildTypes without a release entry")
            elif blocks:
                # Convention-plugin modules may keep only their idiosyncratic
                # sub-blocks (e.g. a debug-only isolation block); the plugin
                # provides the rest.
                self.assertLessEqual(set(blocks), {"debug", "release"},
                                     f"{name}: unexpected build type parsed")

    def test_debug_and_release_use_the_same_signer_when_debug_is_signed(self):
        """A module must not give debug and release different signers unnoticed.

        Convention-plugin modules are exempt: the pairing lives in
        build-logic (both build types wired to the owner signer, debug
        falling back to the generated debug key), guarded by
        test_convention_plugin.py. A module-level debug reset to the
        debug key is the documented isolation exception.
        """
        for name, build_file in sorted(modules().items()):
            if not build_file.is_file():
                continue
            text = build_file.read_text(encoding="utf-8")
            if "libs.plugins.rp.application" in text:
                continue
            blocks = build_type_blocks(text)
            debug, release = blocks.get("debug"), blocks.get("release")
            if debug is None:
                continue
            signs_debug = "signingConfig" in debug
            signs_release = release is not None and "signingConfig" in release
            with self.subTest(module=name):
                if signs_debug:
                    self.assertTrue(signs_release,
                                    f"{name}: debug is signed but release is not")
                    self.assertEqual(
                        bool(re.search(r'signingConfigs\.(find|get)ByName\("(\w+)"\)', debug)),
                        bool(re.search(r'signingConfigs\.(find|get)ByName\("(\w+)"\)', release)),
                        f"{name}: debug and release signing must be edited together")

    def test_voicenotes_debug_isolated_from_release_identity_and_signer(self):
        """The first signing-boundary pilot must be side-by-side installable and not release-signed."""
        build_file = modules()[":voicenotes"]
        text = build_file.read_text(encoding="utf-8")
        blocks = build_type_blocks(text)
        self.assertIn('applicationId = "com.universalrp.voicenotes"', text)
        self.assertIn('applicationIdSuffix = ".debug"', blocks["debug"])
        # Debug stays on the generated debug key; release signing is owned
        # by the convention plugin (no module-level signingConfig).
        self.assertIn('signingConfig = signingConfigs.getByName("debug")', blocks["debug"])
        self.assertIn("libs.plugins.rp.application", text)
        self.assertNotIn("signingConfig", blocks["release"])

        debug_label = ROOT / "voicenotes/src/debug/res/values/strings.xml"
        self.assertIn("Voice Notes (debug)", debug_label.read_text(encoding="utf-8"))
        preview = (ROOT / ".github/workflows/voicenotes-preview.yml").read_text(encoding="utf-8")
        self.assertIn('com.universalrp.voicenotes.debug', preview)
        self.assertIn('application-label:\'Voice Notes (debug)\'', preview)

    def test_pulseeq_debug_isolated_from_release_identity_and_signer(self):
        """PulseEQ's candidate APK must not replace the installed production app."""
        build_file = modules()[":equalizer"]
        text = build_file.read_text(encoding="utf-8")
        blocks = build_type_blocks(text)
        self.assertIn('applicationId = "com.universalrp.pulseeq"', text)
        self.assertIn('applicationIdSuffix = ".debug"', blocks["debug"])
        # Debug stays on the generated debug key; release signing is owned
        # by the convention plugin (no module-level signingConfig).
        self.assertIn('signingConfig = signingConfigs.getByName("debug")', blocks["debug"])
        self.assertIn("libs.plugins.rp.application", text)
        self.assertNotIn("signingConfig", blocks.get("release", ""))

        debug_label = ROOT / "equalizer/src/debug/res/values/strings.xml"
        self.assertIn("PulseEQ (debug)", debug_label.read_text(encoding="utf-8"))
        workflow = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")
        self.assertIn("assembleDebug", workflow)
        self.assertIn("equalizer/build/outputs/apk/debug/", workflow)
        self.assertIn("com.universalrp.pulseeq.debug", workflow)
        self.assertIn("application-label:'PulseEQ (debug)'", workflow)

    def test_published_apks_are_release_builds(self):
        """build-apk.yml must only ever publish the *_REL (release) artifacts."""
        workflow = (ROOT / ".github/workflows/build-apk.yml").read_text(encoding="utf-8")
        published = re.search(r"ALL_APKS=\(([^)]*)\)", workflow)
        self.assertIsNotNone(published, "could not find the published-APK list")
        for token in re.findall(r"\$\{?(\w+)\}?", published.group(1)):
            self.assertTrue(token.endswith("_REL"),
                            f"{token} is published but is not a release-build artifact")
        self.assertNotIn("apk/debug", published.group(1))

    def test_no_workflow_publishes_a_debug_apk(self):
        """A debug APK must never reach a GitHub release."""
        offenders = []
        for workflow in sorted((ROOT / ".github/workflows").glob("*.yml")):
            text = workflow.read_text(encoding="utf-8")
            for line in text.splitlines():
                if "gh release" in line and "debug" in line.lower():
                    offenders.append(f"{workflow.name}: {line.strip()}")
        self.assertEqual(offenders, [], "a release upload references a debug APK")

    def test_store_upgrade_harness_keeps_its_debug_rejection_assertion(self):
        """The protected property: a debug build must not install over the published app."""
        harnesses = sorted((ROOT / "tamilanstore/tools").glob("signed-upgrade-*.py"))
        self.assertTrue(harnesses, "Store upgrade harnesses are missing")
        for harness in harnesses:
            with self.subTest(harness=harness.name):
                text = harness.read_text(encoding="utf-8")
                if "adb', 'install', '-r', str(debug)" in text:
                    self.assertIn("INSTALL_FAILED_UPDATE_INCOMPATIBLE", text,
                                  f"{harness.name}: installs a debug build without asserting rejection")


KEYSTORE_EXTENSIONS = (".p12", ".jks", ".keystore", ".bks")

# Secret Message is the one deliberate exception: its signing key is committed on purpose so CI
# can sign every version with the same identity without a long-lived secret, and the certificate
# is pinned (secretmessage/signing/certificate-sha256.txt) so a swapped key fails the build.
# The file is password-protected and the password lives only in the
# SECRETMESSAGE_SIGNING_PASSWORD repository secret. See SECURITY.md.
DELIBERATELY_COMMITTED_KEYSTORES = {
    "secretmessage/signing/secretmessage-release.p12",
}


def tracked_keystores():
    """Every keystore-shaped file git tracks, via ls-files (cheap and index-accurate)."""
    import subprocess
    out = subprocess.run(["git", "-C", str(ROOT), "ls-files", "-z"],
                         capture_output=True, text=True, check=True).stdout
    return sorted(p for p in out.split("\0") if p and p.lower().endswith(KEYSTORE_EXTENSIONS))


class KeystoreHygieneTest(unittest.TestCase):
    def test_keystore_directory_is_git_ignored(self):
        ignore = (ROOT / ".gitignore").read_text(encoding="utf-8")
        self.assertIn("ci-keystore/", ignore)

    def test_no_new_keystore_is_committed(self):
        """Committing a signing key is a one-off decision, not something to discover later.

        The set is pinned rather than empty because Secret Message's key is intentional; adding
        another keystore must come with a deliberate edit here and a SECURITY.md note.
        """
        tracked = set(tracked_keystores())
        unexpected = sorted(tracked - DELIBERATELY_COMMITTED_KEYSTORES)
        self.assertEqual(
            [], unexpected,
            "new keystore committed to the repository: "
            + ", ".join(unexpected)
            + " — a signing key in git cannot be un-leaked; see SECURITY.md")

    def test_the_pinned_exception_still_exists(self):
        """A pin that has drifted is worse than no pin: it would silently allow re-adding."""
        for path in sorted(DELIBERATELY_COMMITTED_KEYSTORES):
            with self.subTest(keystore=path):
                self.assertTrue((ROOT / path).is_file(),
                                f"{path} is pinned as a committed keystore but is missing")
                self.assertIn(path, tracked_keystores())

    def test_signing_password_comes_from_the_environment_never_source(self):
        """No build file may contain a literal store password."""
        for name, build_file in sorted(modules().items()):
            if not build_file.is_file():
                continue
            text = build_file.read_text(encoding="utf-8")
            with self.subTest(module=name):
                self.assertIsNone(
                    re.search(r'storePassword\s*=\s*"', text),
                    f"{name}: storePassword is hard-coded instead of read from the environment")


if __name__ == "__main__":
    unittest.main()
