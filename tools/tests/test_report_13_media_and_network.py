"""Report 13: the media, sharing, network and explanation fixes the owner asked for.

Four separate complaints, all checked here in the one-second gate rather than after a CI round trip:

 1. *"I need look like same whatsapp chat, the inside image view if clicked open default image
    viewer, video for video player other files to"* — a received file must open in the phone's own
    viewer, through a one-file read grant.
 2. *"share not showing our application"* — the app must be a share target for text and files.
 3. *"I switched wifi and mobile data but it shows both its wifi"* — the screen must say which
    network is carrying traffic and what the open chat is doing about the switch.
 4. *"Still about calculator details"* — Settings must not print a paragraph about notifications.
"""

import pathlib
import re
import unittest
import xml.etree.ElementTree as ElementTree

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / "secretmessage" / "wifi-test" / "app" / "src" / "main" / "java" / "com" / "rpideas" / "secretmessage" / "wifitest"
MANIFEST = ROOT / "secretmessage" / "wifi-test" / "app" / "src" / "main" / "AndroidManifest.xml"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"


class OpenInTheOwnViewerTest(unittest.TestCase):
    def setUp(self):
        self.opener = (SRC / "MediaOpener.kt").read_text(encoding="utf-8")
        self.activity = (SRC / "WifiTestActivity.kt").read_text(encoding="utf-8")
        self.panel = (SRC / "AttachmentPanel.kt").read_text(encoding="utf-8")
        self.controller = (SRC / "AttachmentUiController.kt").read_text(encoding="utf-8")

    def test_a_received_file_is_handed_to_the_phones_own_viewer(self):
        self.assertIn("fun open(", self.opener)
        self.assertIn("Intent.ACTION_VIEW", self.opener)
        self.assertIn("FileProvider.getUriForFile(", self.opener)

    def test_the_grant_is_one_file_and_read_only(self):
        self.assertIn("Intent.FLAG_GRANT_READ_URI_PERMISSION", self.opener)
        # No blanket write grant, and no storage permission asked for to view a file already here.
        self.assertNotIn("FLAG_GRANT_WRITE_URI_PERMISSION", self.opener)
        self.assertNotIn("WRITE_EXTERNAL_STORAGE", self.opener)

    def test_only_a_complete_receive_can_be_opened(self):
        self.assertIn("fun openableFile(", self.controller)
        self.assertIn("receivedFile?.takeIf { it.isFile", self.controller)

    def test_the_mime_type_comes_from_the_file_itself(self):
        self.assertIn("MimeTypeMap.getSingleton()", self.opener)
        self.assertIn("\"*/*\"", self.opener,
                      "an unknown extension must ask the phone rather than claim a wrong viewer")

    def test_no_viewer_is_said_in_words_not_a_crash(self):
        self.assertIn("NoViewer", self.opener)
        self.assertIn("this phone has no app that opens", self.activity.lower())

    def test_the_tap_surface_is_in_the_chat(self):
        self.assertIn("onOpen", self.panel)
        self.assertIn("Tap to open in this phone's own viewer", self.panel)
        self.assertIn("onOpenAttachment", self.activity)

    def test_the_file_provider_is_declared_and_private(self):
        tree = ElementTree.parse(MANIFEST)
        providers = tree.getroot().findall("./application/provider")
        matching = [p for p in providers if p.get(ANDROID_NS + "name") == "androidx.core.content.FileProvider"]
        self.assertEqual(1, len(matching), "exactly one FileProvider is needed")
        provider = matching[0]
        self.assertEqual("false", provider.get(ANDROID_NS + "exported"))
        self.assertEqual("true", provider.get(ANDROID_NS + "grantUriPermissions"))
        self.assertIn("${applicationId}.files", provider.get(ANDROID_NS + "authorities"))

    def test_the_provider_shares_only_the_receive_cache(self):
        paths = (ROOT / "secretmessage" / "wifi-test" / "app" / "src" / "main" / "res" / "xml" / "phone_to_phone_files.xml")
        body = paths.read_text(encoding="utf-8")
        self.assertIn('path="secret-attachments/"', body)
        self.assertIn('path="secret-voice-notes/"', body)
        # Nothing outside the cache: no files-path, no root-path, no external storage.
        for forbidden in ("<root-path", "<files-path", "<external-path"):
            self.assertNotIn(forbidden, body)


class ShareTargetTest(unittest.TestCase):
    def setUp(self):
        self.tree = ElementTree.parse(MANIFEST)
        self.activity = self.tree.getroot().find(
            "./application/activity[@android:name='com.rpideas.secretmessage.wifitest.WifiTestActivity']",
            namespaces={"android": "http://schemas.android.com/apk/res/android"},
        )
        self.inbox = (SRC / "SharedInbox.kt").read_text(encoding="utf-8")
        self.host = (SRC / "WifiTestActivity.kt").read_text(encoding="utf-8")

    def test_the_app_appears_in_the_android_share_sheet(self):
        filters = self.activity.findall("intent-filter")
        actions = {
            action.get(ANDROID_NS + "name")
            for f in filters for action in f.findall("action")
        }
        self.assertIn("android.intent.action.SEND", actions,
                      "without SEND the owner's share sheet has no Phone to Phone row")
        self.assertIn("android.intent.action.SEND_MULTIPLE", actions)

    def test_text_and_files_are_both_accepted(self):
        types = {
            data.get(ANDROID_NS + "mimeType")
            for f in self.activity.findall("intent-filter") for data in f.findall("data")
        }
        for expected in ("text/plain", "image/*", "video/*", "audio/*", "application/*"):
            self.assertIn(expected, types)

    def test_a_share_is_read_and_acted_on_once(self):
        self.assertIn("fun read(", self.inbox)
        self.assertIn("handleShare(", self.host)
        self.assertIn("intent?.setAction(null)", self.host,
                      "a re-created activity must not attach the same shared file twice")

    def test_a_file_with_no_chat_open_says_so_rather_than_vanishing(self):
        self.assertIn("Choose a chat to review the shared item", self.host)
        self.assertIn("pendingShare = received", self.host)

    def test_a_shared_invite_is_still_an_invite(self):
        self.assertIn("fun inviteIn(", self.inbox)
        self.assertIn("InviteLink.SCHEME", self.inbox)


class WhichNetworkIsReallyInUseTest(unittest.TestCase):
    def setUp(self):
        self.choice = (SRC / "NetworkChoice.kt").read_text(encoding="utf-8")
        self.screen = (SRC / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")
        self.facts = (SRC / "ConnectionFacts.kt").read_text(encoding="utf-8")

    def test_the_default_network_is_marked_not_just_listed(self):
        self.assertIn("isDefault", self.choice)
        self.assertIn("manager.activeNetwork", self.choice)

    def test_every_network_that_is_up_is_named_with_its_address(self):
        self.assertIn("allNetworks", self.choice)
        self.assertIn("interfaceName", self.choice)
        self.assertIn("TRANSPORT_CELLULAR", self.choice)

    def test_the_screen_says_nothing_has_picked_a_network_yet(self):
        self.assertIn("No chat is open, so nothing has picked a network yet.", self.choice)
        self.assertIn("fun hasChat()", self.facts)
        self.assertIn("NetworkChoice.sentence(", self.screen)

    def test_it_does_not_claim_a_bound_socket_it_does_not_have(self):
        # The app does not bind sockets to a network, so the screen must not pretend it does.
        self.assertNotIn("bindProcessToNetwork", self.choice)
        self.assertNotIn("bindSocket", self.choice)


class OneRealMapTest(unittest.TestCase):
    """The owner: "Maybe you can draw one real map diagram to show how each phone connected"."""

    def setUp(self):
        self.diagram = (SRC / "ConnectionDiagram.kt").read_text(encoding="utf-8")

    def test_the_internet_route_starts_at_the_way_out_of_this_network(self):
        self.assertIn('title = when (onWifiNetwork)', self.diagram)
        self.assertIn('true -> "Wi-Fi router"', self.diagram)
        self.assertIn('false -> "Mobile network"', self.diagram)

    def test_the_lookup_is_not_drawn_as_a_message_hop(self):
        self.assertIn('lookups = listOf(dns)', self.diagram)
        self.assertIn('Link(router, relay, tls, true)', self.diagram)
        self.assertIn("Link(relay, otherPhone,", self.diagram)
        self.assertNotIn('Link(dns, relay', self.diagram)

    def test_the_duplicate_dns_box_is_gone(self):
        self.assertNotIn('dns.copy(title = "DNS (other side)"', self.diagram)

    def test_address_ownership_comes_from_registry_evidence_not_a_hop_guess(self):
        self.assertIn('relay IP · fresh lookup', self.diagram)
        screen = (SRC / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")
        owners = (SRC / "NetworkOwners.kt").read_text(encoding="utf-8")
        self.assertIn("NetworkOwners.owners(", screen)
        self.assertIn("liveRelay = facts.tls", screen)
        self.assertIn("RDAP network registration", owners)
        self.assertNotIn("NetworkOwners.blockOwner", self.diagram)


class NothingImportantIsBuriedTest(unittest.TestCase):
    def test_the_ready_notification_paragraph_is_behind_a_drop_down(self):
        settings = (SRC / "AppSettings.kt").read_text(encoding="utf-8")
        self.assertIn("Why a notification appears, and the Xiaomi step", settings)
        self.assertIn("readyDetailsShown = !readyDetailsShown", settings)
        # The one sentence that used to be a paragraph is still readable, one tap in.
        self.assertIn("If you forget it", (SRC / "CalculatorSettings.kt").read_text(encoding="utf-8"))


class EveryKotlinFileDeclaresItsPackageTest(unittest.TestCase):
    """
    A file with no package line cannot see its own neighbours.

    This cost a CI round trip in 1.3.3: a new unit-test file had no package declaration, and every
    name in it — NetworkChoice, ConnectionFacts, SharedInbox — came back "unresolved".
    """

    def test_no_source_file_starts_without_a_package(self):
        offenders = []
        for pattern in ("*.kt", "*.java"):
            for path in (ROOT / "secretmessage").rglob(pattern):
                if "/build/" in str(path):
                    continue
                text = path.read_text(encoding="utf-8", errors="ignore")
                if not re.search(r"^\s*package\s+[a-zA-Z0-9_.]+", text, re.MULTILINE):
                    offenders.append(path.name)
        self.assertEqual([], offenders, "these files declare no package: " + ", ".join(offenders))


class KotlinCommentsDoNotCloseThemselvesTest(unittest.TestCase):
    """
    A `*/` inside a KDoc closes the comment, and the words after it become code.

    This cost a full CI round trip in 1.3.3: the MIME wildcard written as `*/*` inside a comment
    ended the comment and produced six syntax errors forty lines away from the cause. It is a
    one-second check here.
    """

    def test_no_block_comment_contains_a_comment_terminator_mid_line(self):
        offenders = []
        for path in (ROOT / "secretmessage").rglob("*.kt"):
            for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
                stripped = line.strip()
                if not (stripped.startswith("*") or stripped.startswith("/*")):
                    continue
                if stripped in ("*/", "/*"):
                    continue
                if "*/" in stripped and not stripped.endswith("*/"):
                    offenders.append(f"{path.name}:{number}")
                # "***" style separators also close a comment when they run three deep.
                if stripped.startswith("*") and not stripped.startswith("*/") and "**/" in stripped:
                    offenders.append(f"{path.name}:{number}")
        self.assertEqual([], offenders, "a comment terminator inside a comment ends it early")


if __name__ == "__main__":
    unittest.main()
