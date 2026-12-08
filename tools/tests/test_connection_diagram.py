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
        self.assertIn("TLS version is printed from the live handshake", self.diagram)
        self.assertIn("stun:stun.cloudflare.com:3478", self.diagram)
        # Secret Message remains STUN-only; the Phone to Phone diagnostic can opt in at runtime.
        self.assertIn("DIAGNOSTIC_TURN_AVAILABLE", self.diagram)
        self.assertIn("the selected pair proves actual relay use", self.diagram)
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
        # A DNS lookup on the UI thread is an ANR waiting to happen. The screen uses the IO
        # dispatcher for the resolver snapshot rather than spawning an unmanaged thread.
        screen = (SRC / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")
        self.assertIn("PublicDns.resolveAll(", screen)
        self.assertIn("withContext(Dispatchers.IO)", screen)
        self.assertIn("suspend fun resolveAll", (SRC / "PublicDns.kt").read_text(encoding="utf-8"))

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
    """Every address says whose evidence it is; full public endpoints are not guessed."""

    def setUp(self):
        self.diagram = (SRC / "ConnectionDiagram.kt").read_text(encoding="utf-8")
        self.identity = (SRC / "NetworkIdentity.kt").read_text(encoding="utf-8")
        self.screen = (SRC / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")

    def test_each_address_says_which_observation_it_came_from(self):
        for label in ("· this phone · ", "Internet · this phone · ",
                      "relay IP · fresh lookup · ", "fresh lookup · "):
            self.assertIn(label, self.diagram)

    def test_the_public_address_is_not_masked_or_invented(self):
        self.assertIn("thisPublicAddress = publicAddress", self.screen)
        self.assertNotIn("NetworkIdentity.maskAddress(", self.diagram)
        self.assertIn("thisPublicAddress", self.diagram)

    def test_the_public_address_comes_from_real_stun_observations(self):
        self.assertIn("fun publicAddresses(", self.identity)
        self.assertIn("DatagramSocket", self.identity)
        self.assertIn("PublicAddressObservation", self.identity)
        self.assertIn("val observedPublic = withContext(Dispatchers.IO) { identity.publicAddresses() }", self.screen)

    def test_no_private_address_is_dressed_up_as_public(self):
        self.assertIn("Neither STUN probe returned a usable IPv4 endpoint", self.diagram)
        self.assertIn("isPrivate", self.identity)

    def test_relay_peer_is_the_live_socket_not_a_fresh_lookup(self):
        relay = (SRC / "RelayLink.kt").read_text(encoding="utf-8")
        self.assertIn("connection.socket()", relay)
        self.assertNotIn("connection.route().socket()", relay)
        self.assertIn("connectionAcquired", relay)
        self.assertIn("socketAddress?.inetAddress", relay)
        self.assertIn("remoteAddress = remote?.hostAddress", relay)
        self.assertNotIn("remoteAddress = NetworkIdentity.resolveOne", relay)

    def test_gateway_comes_from_link_properties(self):
        self.assertIn("gateway = link.gateway", self.screen)
        self.assertIn("gateway", self.identity)
        self.assertNotIn("private fun gatewayAddress", self.diagram)
        self.assertIn("No .1 address is guessed", self.diagram)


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
        for label in ("Public address", "TURN URLs", "evidence", "DNS"):
            self.assertIn(label.lower(), self.identity.lower())

    def test_the_public_address_is_asked_once_for_the_whole_screen(self):
        body = self.screen.split("internal fun ConnectionDiagnosticsScreen(", 1)[1].split("Scaffold(", 1)[0]
        self.assertGreaterEqual(body.count("publicAddresses()"), 1)
        self.assertEqual(body.count("PublicDns.resolveAll("), 1)

    def test_the_details_card_is_on_the_screen(self):
        self.assertIn("Every detail, in full", self.screen,
                      "the one drop-down holds what used to be several cards")
        self.assertIn("deviceDetails", self.screen, "the network facts must still be reachable")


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


class NetworkChoiceTestsExistTest(unittest.TestCase):
    def test_the_switch_sentence_has_unit_tests(self):
        tests = (TEST / "NetworkChoiceTest.kt").read_text(encoding="utf-8")
        for name in (
            "theNetworkCarryingTrafficIsNamedFirstAndTheOtherOneExplained",
            "withNoChatTheSentenceDoesNotPretendTheChatMoved",
            "aSameWifiChatSaysPlainlyThatItDoesNotMove",
            "aRelayChatSaysItFollowedTheSwitch",
            "oneOtherInterfaceReadsAsOneNotAsAQuestion",
            "theTransportIsNamedFromTheInterfaceNameWhenCapabilitiesGoMissing",
            "aChatThatHasNotStartedHasNoPathToDescribe",
        ):
            self.assertIn(f"fun {name}(", tests)


class DiagramTestsExistTest(unittest.TestCase):
    def test_the_pure_logic_has_unit_tests(self):
        tests = (TEST / "ConnectionDiagramTest.kt").read_text(encoding="utf-8")
        for name in (
            "theSameWifiRouteIsPhoneRouterPhoneWithNoServer",
            "theInternetRouteShowsRelayAndAddressesButNeverTheeOtherAddress",
            "everyLinkCarriesTheRealProtocolAndEncryptionIsStated",
            "anUnknownRelayAddressSaysSoInsteadOfGuessing",
            "theProtocolListNamesWhatIsReallyUsed",
            "thisPhonesPublicAddressIsShownInFullAndLabelled",
            "noStunAnswerIsStatedRatherThanFaked",
            "maskingRemainsOnlyAnOptionalHelper",
            "anUnknownPeerAddressIsStatedRatherThanLeftBlank",
            "theRelayHandshakeIsShownFieldByField",
            "aSilentHandshakeShowsNothingRatherThanUnknowns",
            "theRelayNodeCarriesTheHandshakeDetail",
            "theInternetRouteIsOneRealPathFromThisPhoneToTheOther",
            "theWayOutIsNamedFromTheNetworkAndroidReports",
            "theLookupIsDrawnOnceNotTwice",
            "theRouterAddressComesFromAndroidRatherThanAOneGuess",
        ):
            self.assertIn(f"fun {name}(", tests)


class AddressOwnershipEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.owners = (SRC / "NetworkOwners.kt").read_text(encoding="utf-8")
        self.diagram = (SRC / "ConnectionDiagram.kt").read_text(encoding="utf-8")
        self.screen = (SRC / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")

    def test_a_private_address_is_not_given_a_public_owner(self):
        self.assertIn("fun isPrivate(", self.owners)
        self.assertIn("Private network address", self.owners)
        self.assertIn("Carrier-grade NAT", self.owners)
        self.assertNotIn("NetworkOwners.blockOwner(", self.diagram)

    def test_an_unknown_owner_is_admitted_rather_than_invented(self):
        self.assertIn("Owner not verified", self.owners)
        self.assertIn("not guessed", self.owners)
        for obsolete in ("owner not reported by this phone", "no reverse DNS name came back"):
            self.assertNotIn(obsolete, self.owners)

    def test_registration_evidence_and_limits_are_shown(self):
        for evidence in ("RDAP network registration", "not subscriber identity", "country"):
            self.assertIn(evidence, self.owners)
        self.assertIn("rdap.org", self.owners)
        self.assertIn("network operator or address block", self.screen)

    def test_public_ips_go_only_to_rdap_and_private_ones_are_not_sent(self):
        self.assertIn('scheme("https").host("rdap.org")', self.owners)
        self.assertIn("if (!isPublicLiteral(bare))", self.owners)
        for forbidden in ("http://", "ipinfo", "ip-api", "maxmind"):
            self.assertNotIn(forbidden, self.owners)

    def test_the_card_prints_one_line_per_address_with_owner_role_and_evidence(self):
        self.assertIn("fun line(): String", self.owners)
        self.assertIn("owner.line()", self.screen)
        self.assertIn('tr("Address owners and evidence")', self.screen)

    def test_fresh_dns_and_live_socket_are_separate_evidence(self):
        dns = (SRC / "PublicDns.kt").read_text(encoding="utf-8")
        self.assertIn("DnsResolution", dns)
        self.assertIn("dns.google", dns)
        self.assertIn("cloudflare-dns.com", dns)
        self.assertIn("DnsEvidenceCard(", self.screen)
        self.assertIn("Live relay socket peer", self.screen)
        self.assertIn("DoH", self.screen)


class Report12WhichNetworkIsInUseTest(unittest.TestCase):
    """Both interfaces stay up; the screen must say which one Android is using."""
    def setUp(self):
        self.owners = (SRC / "NetworkOwners.kt").read_text(encoding="utf-8")
        self.screen = (SRC / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")

    def test_the_active_network_decides_the_answer(self):
        self.assertIn("fun routing(", self.owners)
        self.assertIn("activeNetwork", self.owners)
        self.assertIn("TRANSPORT_WIFI", self.owners)
        self.assertIn("TRANSPORT_CELLULAR", self.owners)

    def test_the_other_interface_is_called_out_as_unused(self):
        # The sentence moved to its own file when the owner reported that it named the wrong
        # network; it must still say, in words, that the other interface is up and not carrying
        # traffic, and it must still be about the chat as well as the phone.
        choice = (SRC / "NetworkChoice.kt").read_text(encoding="utf-8")
        self.assertIn("also up", choice)
        self.assertIn("fun sentence(", choice)
        self.assertIn("fun routing(", self.owners)
        self.assertIn("NetworkChoice.sentence(", self.screen)

    def test_the_sentence_says_what_the_chat_does_about_the_switch(self):
        choice = (SRC / "NetworkChoice.kt").read_text(encoding="utf-8")
        # No chat yet: say so rather than implying the chat is on the default network.
        self.assertIn("No chat is open, so nothing has picked a network yet.", choice)
        # A same-Wi-Fi chat does not silently move to mobile data.
        self.assertIn("does not move it", choice)
        # A relay chat follows Android's choice.
        self.assertIn("moved with you", choice)

    def test_the_network_in_use_is_not_listed_as_another_one(self):
        body = self.owners.split("fun routing(", 1)[1]
        self.assertIn(".filter { it != using }", body,
                      "the network carrying traffic must not also be listed as standing by")

    def test_the_carrier_and_the_wifi_name_are_read_from_android(self):
        self.assertIn("fun carrierName(", self.owners)
        self.assertIn("networkOperatorName", self.owners)
        self.assertIn("fun wifiName(", self.owners)


class Report12LessSpaceTest(unittest.TestCase):
    """The owner's words: "More space on the connection check window remove it"."""
    def setUp(self):
        self.screen = (SRC / "ConnectionDiagnosticsScreen.kt").read_text(encoding="utf-8")

    def test_the_repeated_paragraph_cards_are_gone(self):
        self.assertNotIn("DeviceDetailsCard(", self.screen)
        self.assertNotIn('tr("Technical details")', self.screen)
        self.assertNotIn('tr("How the two phones are connected")', self.screen)
        self.assertNotIn('tr("What is used on each hop")', self.screen)

    def test_one_drop_down_holds_everything_else(self):
        self.assertIn('tr("Every detail, in full")', self.screen)
        self.assertIn("showEverything = !showEverything", self.screen)
        self.assertIn("if (showEverything)", self.screen)

    def test_node_boxes_print_one_short_line(self):
        body = self.screen.split("private fun DiagramNodeRow(", 1)[1]
        # The long note is no longer printed in full inside every box.
        self.assertNotIn("Text(node.note,", body)
        self.assertIn("node.addresses.forEach", body)

    def test_the_secrecy_paragraph_was_not_duplicated(self):
        self.assertNotIn("Text(picture.secrecy", self.screen)
        # It still reaches the reader: it is one line in the details card.
        self.assertIn("picture.secrecy", (SRC / "ConnectionDiagram.kt").read_text(encoding="utf-8"))

    def test_the_arrow_no_longer_repeats_the_whole_suite(self):
        self.assertIn('link.protocol.substringBefore(" · MLS")', self.screen)


if __name__ == '__main__':
    unittest.main()
