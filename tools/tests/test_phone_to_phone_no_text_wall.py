"""The owner's 1.2.0 rule: the app must not be a wall of text.

Two separate promises are checked here, because they fail differently:

* **De-texting** — inside the chat, long sentences were replaced by a glyph and a few words. A test
  that only looked for the new symbols would pass just as happily if someone re-added a paragraph
  next to them, so the length of the drawn strings is bounded too.
* **Short is not silent** — shortening what is drawn must not shorten what is conveyed. Each
  shortened notice keeps its full sentence available to a screen reader.

The build-script checks at the bottom exist because of a concrete failure: the script hardcoded
`versionCode='1' versionName='1.0.0'` and rejected the CAMERA permission, so once the app moved to
1.2.0 with video calls the script could only ever fail. It read as "the build is broken" when the
script was the thing that was wrong.
"""

import pathlib
import re
import unittest

REPO = pathlib.Path(__file__).resolve().parents[2]
PRODUCT = REPO / "secretmessage/product/src/main/java/com/rpideas/secretmessage/preview"
WIFI = REPO / "secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest"
P2P = REPO / "secretmessage/phone-to-phone"

CHAT_SCREEN = PRODUCT / "ui/ChatScreen.kt"
REMOVED = PRODUCT / "chat/RemovedNotice.kt"
VIEW_MODEL = PRODUCT / "chat/ChatViewModel.kt"
WIFI_APP = WIFI / "WifiTestApp.kt"
BUILD_SH = P2P / "build-phone-to-phone.sh"

# Strings the chat shows inline. Anything longer than this in the removed-notice or notice paths is
# prose creeping back in.
MAX_DRAWN_NOTICE_CHARS = 46


def strip_non_code(source):
    """Drop comments, string literals and `import` lines so only real references remain.

    Deliberately forgiving: the goal is to remove false alarms, and a false negative here costs
    less than a test that cries wolf on every comment.
    """
    out = []
    i = 0
    n = len(source)
    while i < n:
        if source.startswith("//", i):
            j = source.find("\n", i)
            i = n if j < 0 else j
        elif source.startswith("/*", i):
            j = source.find("*/", i)
            i = n if j < 0 else j + 2
        elif source.startswith('"""', i):
            j = source.find('"""', i + 3)
            i = n if j < 0 else j + 3
            out.append(" ")
        elif source[i] == '"':
            i += 1
            while i < n and source[i] != '"':
                i += 2 if source[i] == "\\" else 1
            i += 1
            out.append(" ")
        else:
            out.append(source[i])
            i += 1
    text = "".join(out)
    return "\n".join(line for line in text.splitlines() if not line.lstrip().startswith("import "))


def string_literals(source):
    return re.findall(r'"((?:[^"\\]|\\.)*)"', source)


class ChatDeleteIsOneTapTest(unittest.TestCase):
    """Feature 15: one tap deletes on both phones, with no confirmation dialog."""

    def setUp(self):
        self.source = CHAT_SCREEN.read_text(encoding="utf-8")

    def test_no_confirmation_dialog_remains(self):
        self.assertNotIn("AlertDialog", self.source,
                         "the delete confirmation dialog must not come back")

    def test_long_press_reveals_delete_rather_than_deleting(self):
        # This test used to pin instant deletion. The owner reversed that: "Long press delete
        # message is not good after long press show delete then click to delete not only long
        # press." A long press must now only *reveal* the control.
        self.assertNotRegex(
            self.source,
            r"onLongClick = \{ onDelete\(message\.id\) \}",
            "long press must not delete on its own; it reveals Delete and a tap deletes",
        )
        self.assertIn("onLongClick = { showDelete = true }", self.source,
                      "long press must select the message and show the Delete control")
        self.assertRegex(
            self.source,
            r"onDelete\(message\.id\) \}",
            "a separate tap on Delete must do the deleting",
        )
        self.assertIn('t("Delete")', self.source,
                      "the revealed control must say Delete")

    def test_no_stale_state_variable_is_left_behind(self):
        self.assertNotIn("confirming", self.source,
                         "leftover state after removing the dialog means dead code")


class NoticesAreShortButSpokenTest(unittest.TestCase):
    """Symbols over sentences, without losing the meaning for a screen reader."""

    def setUp(self):
        self.removed = REMOVED.read_text(encoding="utf-8")

    def test_removed_notice_offers_a_long_spoken_form(self):
        self.assertIn("fun spoken(", self.removed,
                      "the full sentence must stay available to accessibility services")

    def test_drawn_notices_are_short(self):
        body = self.removed.split("fun text(", 1)[1].split("fun spoken(", 1)[0]
        for literal in string_literals(body):
            self.assertLessEqual(
                len(literal), MAX_DRAWN_NOTICE_CHARS,
                f"notice text is prose again ({len(literal)} chars): {literal!r}",
            )

    def test_drawn_notices_carry_a_glyph(self):
        body = self.removed.split("fun text(", 1)[1].split("fun spoken(", 1)[0]
        # Every branch should read as an icon plus a couple of words.
        self.assertTrue(
            any(ord(ch) > 0x2000 for literal in string_literals(body) for ch in literal),
            "removed notices lost their symbols",
        )

    def test_pending_deletion_notice_is_short(self):
        source = VIEW_MODEL.read_text(encoding="utf-8")
        body = source.split("private fun pendingDeletionText()", 1)[1].split("\n", 1)[0]
        literal = string_literals(body)
        self.assertTrue(literal, "the pending-deletion notice disappeared")
        self.assertLessEqual(len(literal[0]), MAX_DRAWN_NOTICE_CHARS,
                             f"pending-deletion notice became a sentence: {literal[0]!r}")


class StatusIsNotACardOfTextTest(unittest.TestCase):
    """The connection strip must read as a dot and one word."""

    def setUp(self):
        self.source = CHAT_SCREEN.read_text(encoding="utf-8")
        self.card = self.source.split("private fun ConnectionStatusCard(", 1)[1]

    def test_status_description_is_not_drawn(self):
        drawn = self.card.split("val spoken", 1)[0]
        self.assertNotRegex(
            drawn, r"Text\(\s*statusDescription",
            "the long status sentence is drawn in the chat again",
        )

    def test_status_description_is_still_spoken(self):
        self.assertIn("statusDescription", self.card.split("val spoken", 1)[1],
                      "dropping the sentence from the screen must not drop it for accessibility")

    def test_status_labels_are_one_word(self):
        labels = re.findall(r'MlsSessionStatus\.\w+ -> t\("([^"]*)"\)', self.card)
        self.assertTrue(labels, "status labels disappeared")
        for label in labels:
            self.assertLessEqual(len(label.split()), 2,
                                 f"status label reads as a sentence: {label!r}")


class WifiNoticesAreShortTest(unittest.TestCase):
    """The send-failure notices shown under the composer."""

    def test_chat_notices_are_short(self):
        source = WIFI_APP.read_text(encoding="utf-8")
        for literal in re.findall(r'chatNotice = tr\("([^"]*)"\)', source):
            self.assertLessEqual(len(literal), MAX_DRAWN_NOTICE_CHARS,
                                 f"chat notice is prose again: {literal!r}")


class BuildScriptMatchesTheAppTest(unittest.TestCase):
    """The build script must describe the app it is actually building."""

    def setUp(self):
        self.script = BUILD_SH.read_text(encoding="utf-8")
        self.gradle = (P2P / "app/build.gradle.kts").read_text(encoding="utf-8")

    def test_no_hardcoded_version_assertion(self):
        # A literal version pin looks like versionName='1.0.0'; a variable is what we want, so the
        # pattern demands a digit after the quote rather than matching the substitution itself.
        self.assertNotRegex(
            self.script, r"versionName='\d",
            "the script pins a literal version instead of reading the app's",
        )
        self.assertNotIn("versionCode='1'", self.script,
                         "a pinned versionCode makes the script fail on the next bump")

    def test_version_is_read_from_gradle(self):
        self.assertIn("app/build.gradle.kts", self.script)
        self.assertIn("echo \"version=$VERSION_NAME\"", self.script)

    def test_camera_permission_is_allowed_for_video_calls(self):
        self.assertNotIn(
            "Phone to Phone unexpectedly requests CAMERA", self.script,
            "video calls need CAMERA; rejecting it fails every build",
        )

    def test_camera_hardware_stays_optional(self):
        self.assertIn("android.hardware.camera", self.script)
        manifest = (P2P / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertNotRegex(manifest, r'<uses-feature[^>]*camera[^>]*required="true"',
                            "a TV has no camera; requiring one would lock TV users out")

    def test_gradle_version_is_a_plain_literal_the_script_can_read(self):
        # The script parses `versionName = "x"`. A computed value would silently yield "".
        self.assertRegex(self.gradle, r'versionName = "[^"$]+"')
        self.assertRegex(self.gradle, r"versionCode = \d+")


if __name__ == "__main__":
    unittest.main()


class DeclarationsResolveTest(unittest.TestCase):
    """Everything a file names should be declared somewhere, or imported.

    This is not a compiler. It catches the specific mistake that broke the 1.2.0 build: a class
    (`PreviewSettingsStore`) used in `ChatViewModel.kt` with no import and no same-package
    declaration. Kotlin reported it as eight unrelated "unresolved reference" errors downstream,
    which is why the local source-assertion suite could not see it and only CI could.
    """

    MODULES = [
        PRODUCT,
        WIFI,
    ]

    def _packages(self):
        """Map simple name -> set of packages declaring it, plus each file's own package."""
        declared = {}
        files = {}
        for module in self.MODULES:
            for path in module.rglob("*.kt"):
                source = path.read_text(encoding="utf-8")
                match = re.search(r"^package ([\w.]+)", source, re.MULTILINE)
                package = match.group(1) if match else ""
                files[path] = (package, source)
                for name in re.findall(r"^(?:internal |private |abstract |open |sealed |data |enum |value )*"
                                      r"(?:class|object|interface) (\w+)", source, re.MULTILINE):
                    declared.setdefault(name, set()).add(package)
        return declared, files

    def test_classes_used_are_imported_or_local(self):
        declared, files = self._packages()
        offenders = []
        for path, (package, source) in files.items():
            imported = set(re.findall(r"^import [\w.]+\.(\w+)$", source, re.MULTILINE))
            local = set(re.findall(r"^(?:internal |private |abstract |open |sealed |data |enum |value )*"
                                   r"(?:class|object|interface) (\w+)", source, re.MULTILINE))
            for name in declared:
                if name in local or name in imported or len(name) < 6:
                    continue
                # Only the case that breaks compilation: the name is used and nothing brings it
                # in. Strip better-than-nothing matches first — a name that only appears in a
                # comment, a string, or as the tail of a fully qualified reference is fine.
                code = strip_non_code(source)
                if not re.search(rf"(?<![\w.]){name}\b", code):
                    continue
                if declared[name] <= {package}:
                    continue
                offenders.append(f"{path.name}: {name}")
        self.assertEqual([], offenders,
                         "these names are used but neither imported nor declared locally; Kotlin "
                         "will refuse to compile:\n  " + "\n  ".join(offenders))


class LockScreenAnswerTest(unittest.TestCase):
    """A call must be answerable without unlocking the phone first.

    These two attributes are static manifest declarations, so they are asserted here rather than in
    the instrumentation test: ActivityInfo exposes no such fields, and an earlier version of that
    test asserted them anyway and therefore never compiled.
    """

    def setUp(self):
        self.manifest = (REPO / "secretmessage/wifi-test/app/src/main/AndroidManifest.xml").read_text(
            encoding="utf-8")

    def _activity(self):
        match = re.search(r"<activity[^>]*WifiTestActivity.*?>", self.manifest, re.DOTALL)
        self.assertIsNotNone(match, "the chat activity is gone from the manifest")
        return match.group(0)

    def test_activity_shows_when_locked(self):
        self.assertIn('android:showWhenLocked="true"', self._activity(),
                      "without this a call cannot be answered on a locked phone")

    def test_activity_turns_the_screen_on(self):
        self.assertIn('android:turnScreenOn="true"', self._activity(),
                      "a ringing call must light the screen")

    def test_activity_keeps_single_top(self):
        self.assertIn('android:launchMode="singleTop"', self._activity(),
                      "a second ring must reuse the open activity, not stack another")


class InstrumentationTestUsesRealApisTest(unittest.TestCase):
    """The instrumentation test must only assert what the platform actually exposes."""

    def test_no_invented_activity_info_fields(self):
        source = (P2P / "app/src/androidTest/java/com/rpideas/secretmessage/wifitest/"
                         "PhoneToPhoneBrandNativeTest.kt").read_text(encoding="utf-8")
        for field in ("activity.showWhenLocked", "activity.turnScreenOn"):
            self.assertNotIn(field, source,
                             f"{field} does not exist on ActivityInfo; it will not compile")

    def test_no_duplicate_test_methods(self):
        # A slice-based edit left two copies of one @Test, which Kotlin rejects outright.
        source = (P2P / "app/src/androidTest/java/com/rpideas/secretmessage/wifitest/"
                         "PhoneToPhoneBrandNativeTest.kt").read_text(encoding="utf-8")
        names = re.findall(r"@Test fun (\w+)", source)
        self.assertEqual(len(names), len(set(names)), f"duplicate test methods: {names}")

    def test_gradle_does_not_configure_tasks_inside_on_variants(self):
        # Resolving tasks by name inside onVariants is not dependable and failed the build in 10s.
        gradle = (P2P / "app/build.gradle.kts").read_text(encoding="utf-8")
        if "androidComponents" in gradle:
            body = gradle.split("androidComponents", 1)[1]
            self.assertNotIn("tasks.named(", body,
                             "resolving tasks during variant configuration fails the build")


class EmulatorTestCountsMatchTest(unittest.TestCase):
    """The emulator script asserts an exact test count per instrumentation class.

    That is a reasonable check, but a pinned count silently stops matching when a test is added —
    and then a fully green run fails the step. It happened: the script waited for "OK (1 test)" in a
    class that had two, so every run looked broken at the last step even though both tests passed.

    This keeps the two in step. When a test is added to one of these classes, the script must be
    updated in the same commit.
    """

    SCRIPT = REPO / "secretmessage/wifi-test/run-wifi-test-on-emulator.sh"
    SEARCH_ROOTS = [
        REPO / "secretmessage/wifi-test/app/src/androidTest",
        REPO / "secretmessage/phone-to-phone/app/src/androidTest",
        REPO / "secretmessage/product/src/androidTest",
    ]

    def _declared_counts(self):
        counts = {}
        for root in self.SEARCH_ROOTS:
            for path in root.rglob("*.kt"):
                n = len(re.findall(r"^\s*@Test\b", path.read_text(encoding="utf-8"), re.MULTILINE))
                counts[path.stem] = n
        return counts

    def test_every_pinned_count_matches_its_class(self):
        script = self.SCRIPT.read_text(encoding="utf-8")
        counts = self._declared_counts()
        mismatches = []
        # Pair each `-e class <name>` with the OK (n test) assertion that follows it.
        for match in re.finditer(
            r"-e class (?:\S+\.)?(\w+)\s(?:(?!-e class ).)*?grep -q 'OK \((\d+) tests?\)'",
            script,
            re.DOTALL,
        ):
            klass, expected = match.group(1), int(match.group(2))
            actual = counts.get(klass)
            if actual is not None and actual != expected:
                mismatches.append(f"{klass}: script expects {expected}, class declares {actual}")
        self.assertEqual([], mismatches, "\n".join(mismatches))

    def test_the_brand_test_count_is_not_pinned_any_more(self):
        script = self.SCRIPT.read_text(encoding="utf-8")
        block = script.split("PhoneToPhoneBrandNativeTest", 1)
        self.assertEqual(2, len(block), "the brand test invocation disappeared")
        after = block[1].split("\nfi\n", 1)[0]
        self.assertIn("BRAND_TESTS", after,
                      "the brand test count should be derived from the source, not pinned")
