"""The connection diagram: what the person sees when they tap the ping button.

The owner asked, by name, to see "how both phone connected — drawing and IP and next relay IP and
this phone, full diagram, and used protocol, DNS etc, full real way diagram and details so both
users will know everything". These tests hold the two things that make such a screen worth trusting:
it shows real observed values, and it says so when a value is unknown instead of inventing one.
"""

import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
K = ROOT / "secretmessage" / "wifi-test" / "app" / "src" / "main" / "java" / "com" / "rpideas" / "secretmessage" / "wifitest"
SRC = ROOT / "secretmessage" / "wifi-test" / "app" / "src" / "main" / "java" / "com" / "rpideas" / "secretmessage" / "wifitest"
TEST = ROOT / "secretmessage" / "wifi-test" / "app" / "src" / "test" / "java" / "com" / "rpideas" / "secretmessage" / "wifitest"


class DiagramModelTest(unittest.TestCase):
    def setUp(self):
        self.diagram = (K / "ConnectionDiagram.kt").read_text(encoding="utf-8")

    def test_both_paths_are_modelled_with_real_nodes(self):
        for node in ("THIS_PHONE", "OTHER_PHONE", "ROUTER", "RELAY", "DNS"):
            self.assertIn(node, self.diagram, f"the diagram must have a {node} node")
        self.assertIn("fun picture(", self.diagram)

    def test_the_real_protocols_are_named(self):
        self.assertIn("MLS_128_DHKEMX25519_AES128GCM_SHA256_Ed25519", self.diagram,
                      "the suite must be the one the native engine negotiates")
        self.assertIn("TLS 1.3", self.diagram)
        self.assertIn("stun:stun.cloudflare.com:3478", self.diagram)
        # There is no TURN relay, and saying otherwise would be a lie about how calls work.
        self.assertIn("no TURN", self.diagram)

    def test_the_relay_is_described_as_unable_to_read_anything(self):
        self.assertIn("cannot read", self.diagram)
        self.assertIn("Nothing. It forwards bytes and keeps no copy.", self.diagram)

    def test_an_unknown_address_is_admitted_not_invented(self):
        # The app cannot ask Android's resolver which address it used, so the screen must say that
        # rather than show a number that looks authoritative and is not.
        self.assertIn("does not report", self.diagram)

    def test_nothing_is_logged_or_persisted(self):
        self.assertNotIn("Log.", self.diagram)
        self.assertNotIn("writeText", self.diagram)
        self.assertNotIn("SharedPreferences", self.diagram)
        self.assertNotIn("Log.", (K / "NetworkIdentity.kt").read_text(encoding="utf-8"))


class NetworkIdentityTest(unittest.TestCase):
    def setUp(self):
        self.identity = (K / "NetworkIdentity.kt").read_text(encoding="utf-8")

    def test_it_reads_the_default_network_rather_than_guessing_one(self):
        self.assertIn("activeNetwork", self.identity)
        self.assertIn("getLinkProperties", self.identity)

    def test_name_lookup_is_off_the_main_thread(self):
        # A DNS lookup on the UI thread is an ANR waiting to happen.
        self.assertIn("thread(name = \"diagram-dns\", isDaemon = true)", self.identity)

    def test_loopback_and_link_local_addresses_are_excluded(self):
        self.assertIn("isLoopbackAddress", self.identity)
        self.assertIn("isLinkLocalAddress", self.identity)

    def test_the_relay_host_comes_from_the_real_url(self):
        self.assertIn("RelayLink.RELAY_URL", self.identity)
        self.assertIn("fun relayHost(", self.identity)


class DiagramScreenTest(unittest.TestCase):
    def setUp(self):
        self.screen = (K / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")

    def test_the_diagram_is_drawn_on_the_ping_screen(self):
        self.assertIn("ConnectionDiagramCard(", self.screen)
        self.assertIn("picture.route()", self.screen)
        self.assertIn("DiagramNodeRow(", self.screen)
        # Every hop is drawn as its own box with its addresses.
        self.assertIn("picture.nodes.forEachIndexed", self.screen)
        self.assertIn("node.addresses.forEach", self.screen)

    def test_each_link_shows_its_protocol_and_arrow(self):
        self.assertIn("picture.links.getOrNull(index)", self.screen)
        self.assertIn("link.protocol", self.screen)


class AddressesSayWhoseTheyAreTest(unittest.TestCase):
    """The owner could not tell whose address was whose, so every one is labelled."""

    def setUp(self):
        self.diagram = (SRC / "ConnectionDiagram.kt").read_text(encoding="utf-8")
        self.identity = (SRC / "NetworkIdentity.kt").read_text(encoding="utf-8")
        self.screen = (SRC / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")

    def test_each_address_says_which_device_it_belongs_to(self):
        for label in ("Wi-Fi · this phone · ", "Internet · this phone · ",
                      "relay IP · ", "answer · "):
            self.assertIn(label, self.diagram,
                          f"an address shown without the label {label!r} is ambiguous")

    def test_the_public_address_is_masked(self):
        self.assertIn("fun maskAddress(", self.identity)
        self.assertIn(".x\"", self.identity,
                      "the last group must be replaced by x rather than shown")
        self.assertIn("NetworkIdentity.maskAddress(", self.diagram,
                      "the public address must go through the masker")
        # A full public address must not reach the model: the diagram takes it, masks it, and the
        # raw value is never put into a node's addresses.
        self.assertNotIn("thisPublicAddress)", self.diagram,
                         "the unmasked public address must not be listed directly")

    def test_the_public_address_comes_from_a_real_server(self):
        self.assertIn("fun publicAddress()", self.identity)
        self.assertIn("DatagramSocket", self.identity,
                      "the address must be what a STUN server reports, not a guess")
        self.assertIn("STUN_SERVERS", self.identity,
                      "the lookup must reuse the STUN servers the app already names")
        self.assertIn("publicAddressAsync", self.screen,
                      "the lookup must run off the main thread")

    def test_no_private_address_is_dressed_up_as_public(self):
        # When nothing answers, the node says so; it must never fall back to a LAN address.
        self.assertIn("No STUN server answered", self.diagram)


class DeviceDetailsAreHonestTest(unittest.TestCase):
    """The details card: everything readable, and an honest word where Android gives nothing."""

    def setUp(self):
        self.identity = (SRC / "NetworkIdentity.kt").read_text(encoding="utf-8")
        self.screen = (SRC / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")

    def test_details_cover_what_android_really_reports(self):
        for label in ("Network type", "Connected", "Metered", "Interface", "All addresses",
                      "Router", "DNS servers", "Private DNS", "Relay", "Calls use STUN"):
            self.assertIn(f'add("{label}" to', self.identity,
                          f"the details card must state {label}")

    def test_details_state_the_gaps_instead_of_filling_them(self):
        # Where Android gives an app nothing, the line says so rather than showing a guess.
        self.assertIn("Other phone's address", self.identity)
        self.assertIn("not readable since Android 6", self.identity,
                      "a MAC address is not obtainable and must not be invented")
        self.assertIn("not reported", self.identity)

    def test_details_do_not_block_the_main_thread(self):
        self.assertIn("withContext(Dispatchers.IO) { identity.details(", self.screen,
                      "reading link properties and interfaces is I/O")

    def test_the_public_address_is_asked_once_for_the_whole_screen(self):
        body = self.screen.split("internal fun ConnectionDiagnosticsScreen(", 1)[1].split("Scaffold(", 1)[0]
        self.assertEqual(body.count("publicAddressAsync"), 1,
                         "two lookups could disagree with each other on one screen")

    def test_the_details_card_is_on_the_screen(self):
        self.assertIn("DeviceDetailsCard(facts = facts, publicAddress = publicAddress)", self.screen)


class KotlinAssertionsCompileTest(unittest.TestCase):
    """
    JUnit's assertTrue/assertFalse take no message argument.

    Passing one is a compile error, which costs a full CI round trip to find. This catches it in
    the one-second gate instead, before the build is ever pushed.
    """

    def test_no_kotlin_assert_passes_a_message(self):
        offenders = []
        for path in pathlib.Path(ROOT / "secretmessage").rglob("*Test.kt"):
            lines = path.read_text(encoding="utf-8").splitlines()
            for index, line in enumerate(lines):
                if not re.search(r"assert(True|False|Null|NotNull)\(", line):
                    continue
                call, depth, cursor = line, 0, index
                while True:
                    depth += call.count("(") - call.count(")")
                    if depth <= 0 or cursor + 1 >= len(lines):
                        break
                    cursor += 1
                    call += "\n" + lines[cursor]
                if re.search(r',\s*"[^"]*"\s*\)\s*$', call):
                    offenders.append(f"{path.name}:{index + 1}")
        self.assertEqual([], offenders,
                         "assertTrue/assertFalse/assertNull take no message argument: " + ", ".join(offenders))


class DiagramTestsExistTest(unittest.TestCase):
    def test_the_pure_logic_has_unit_tests(self):
        tests = (TEST / "ConnectionDiagramTest.kt").read_text(encoding="utf-8")
        for name in (
            "theSameWifiRouteIsPhoneRouterPhoneWithNoServer",
            "theInternetRouteShowsRelayAndAddressesButNeverTheeOtherAddress",
            "everyLinkCarriesTheRealProtocolAndIsMarkedSealed",
            "anUnknownRelayAddressSaysSoInsteadOfGuessing",
            "theProtocolListNamesWhatIsReallyUsed",
            "thisPhonesPublicAddressIsShownMaskedAndLabelled",
            "noStunAnswerIsStatedRatherThanFaked",
            "aPublicAddressKeepsItsNetworkAndLosesItsLastGroup",
            "anUnknownPeerAddressIsStatedRatherThanLeftBlank",
            "theRelayHandshakeIsShownFieldByField",
            "aSilentHandshakeShowsNothingRatherThanUnknowns",
            "theRelayNodeCarriesTheHandshakeDetail",
        ):
            self.assertIn(f"fun {name}(", tests)


if __name__ == '__main__':
    unittest.main()
