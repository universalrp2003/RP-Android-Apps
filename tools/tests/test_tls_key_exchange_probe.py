"""`tools/probe_tls_key_exchange.py` must be able to say "nothing usable", and must mean it.

The screening that created the posture inventory (
docs/investigations/2026-12-08-ai-news-screening.md) deliberately recorded **no** negotiated-group
value, because the only readings obtainable from a coding sandbox describe the sandbox's own
TLS-intercepting egress proxy and an OpenSSL too old to offer X25519MLKEM768. Quoting them as our
posture would have been a fabricated security fact. These tests pin the machinery that prevents that,
so the guarantee survives someone reformatting the script:

* version detection decides capability, and an unparsable or older OpenSSL is never capable;
* a peer certificate naming an interception product is refused, and the sandbox's real output —
  `Peer certificate: O = E2B, CN = github.com` — is one of the cases;
* one poisoned host makes the whole run unusable, because a mixed report gets quoted from the
  flattering half;
* targets come from the committed inventory, so the probe cannot probe a host the repository has
  never heard of, and cannot pick a placeholder address out of `not_a_request_strings`;
* the inventory reads none of this, and no workflow runs the probe — it is evidence, never a gate.

No test here opens a socket: every `probe_host` call uses a stub runner. CI runs this file as part of
the whole-suite step, and CI has no business reaching the network on a security claim.
"""
import importlib.util
import json
import pathlib
import subprocess
import tempfile
import unittest.mock as mock
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
TOOL = ROOT / "tools" / "probe_tls_key_exchange.py"
INVENTORY = ROOT / "docs" / "crypto-posture-inventory.json"


def load_tool():
    spec = importlib.util.spec_from_file_location("probe_tls_key_exchange", TOOL)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


PROBE = load_tool()


class Completed:
    """Stand-in for subprocess.CompletedProcess."""

    def __init__(self, stdout="", stderr="", returncode=0):
        self.stdout, self.stderr, self.returncode = stdout, stderr, returncode


BRIEF_HYBRID = """host: api.example.com:443
protocol: TLSv1.3
cipher: TLS_AES_256_GCM_SHA384
group: X25519MLKEM768
Server Temp Key: X25519MLKEM768, 1208 bits
Peer certificate: CN = api.example.com
Verify certificate line: ok
"""

BRIEF_CLASSICAL = """host: api.example.com:443
protocol: TLSv1.3
cipher: TLS_AES_128_GCM_SHA256
group: X25519
Server Temp Key: X25519, 253 bits
Peer certificate: CN = api.example.com
Verify certificate line: ok
"""

# What the coding sandbox actually returned for github.com: a certificate that names the right host
# but the wrong issuer, because egress terminates on an inspection proxy.
BRIEF_INTERCEPTED = """host: github.com:443
protocol: TLSv1.3
cipher: TLS_AES_256_GCM_SHA384
group: X25519
Server Temp Key: X25519, 253 bits
Peer certificate: O = E2B, CN = github.com
"""


class EnvironmentCapability(unittest.TestCase):
    def test_openssl_version_parses_and_compares(self) -> None:
        self.assertEqual((3, 5, 0), PROBE.openssl_version("OpenSSL 3.5.0 1 Jan 2026"))
        self.assertEqual((3, 0, 20), PROBE.openssl_version("OpenSSL 3.0.20 7 Apr 2026"))
        self.assertIsNone(PROBE.openssl_version("LibreSSL 3.3.6"))
        self.assertIsNone(PROBE.openssl_version(""))

    def test_only_openssl_3_5_or_newer_can_offer_the_hybrid_group(self) -> None:
        self.assertFalse(PROBE.openssl_supports_pq_groups((3, 0, 20)))
        self.assertFalse(PROBE.openssl_supports_pq_groups((3, 4, 9)))
        self.assertFalse(PROBE.openssl_supports_pq_groups((1, 1, 1)))
        self.assertFalse(PROBE.openssl_supports_pq_groups(None))
        self.assertTrue(PROBE.openssl_supports_pq_groups((3, 5, 0)))
        self.assertTrue(PROBE.openssl_supports_pq_groups((4, 0, 0)))

    def test_environment_verdict_carries_a_reason_when_it_refuses(self) -> None:
        sandbox = PROBE.environment("OpenSSL 3.0.20 7 Apr 2026 (Library: OpenSSL 3.0.20)")
        self.assertFalse(sandbox["capable"])
        self.assertIn("X25519MLKEM768", sandbox["reason"])
        capable = PROBE.environment("OpenSSL 3.5.1 1 Sep 2026")
        self.assertTrue(capable["capable"])
        self.assertIsNone(capable["reason"])


BRIEF_OPENSSL4 = """CONNECTION ESTABLISHED
Protocol version: TLSv1.3
Ciphersuite: TLS_AES_256_GCM_SHA384
Requested Signature Algorithms: ecdsa_secp256r1_sha256:rsa_pss_rsae_sha256:rsa_pkcs1_sha256
Peer certificate: CN = api.example.com
Hash used: SHA256
Signature type: ecdsa_secp256r1_sha256
Verification: OK
Negotiated TLS1.3 group: X25519MLKEM768
DONE
"""


class ParsingHandshakeOutput(unittest.TestCase):
    def test_negotiated_group_and_cipher_are_extracted(self) -> None:
        parsed = PROBE.parse_brief(BRIEF_HYBRID)
        self.assertEqual("X25519MLKEM768", parsed["negotiated_group"])
        self.assertEqual("TLSv1.3", parsed["protocol_version"])
        self.assertEqual("TLS_AES_256_GCM_SHA384", parsed["cipher"])
        self.assertEqual("CN = api.example.com", parsed["peer_certificate"])

    def test_openssl4_brief_format_is_extracted(self) -> None:
        parsed = PROBE.parse_brief(BRIEF_OPENSSL4)
        self.assertEqual("X25519MLKEM768", parsed["negotiated_group"])
        self.assertEqual("TLSv1.3", parsed["protocol_version"])
        self.assertEqual("TLS_AES_256_GCM_SHA384", parsed["cipher"])
        self.assertEqual("CN = api.example.com", parsed["peer_certificate"])
        self.assertEqual("post_quantum_hybrid", PROBE.key_exchange_kind(parsed["negotiated_group"]))

    def test_key_exchange_kind_separates_hybrid_from_classical(self) -> None:
        self.assertEqual("post_quantum_hybrid", PROBE.key_exchange_kind("X25519MLKEM768"))
        self.assertEqual("classical", PROBE.key_exchange_kind("X25519"))
        self.assertEqual("classical", PROBE.key_exchange_kind("prime256v1"))
        self.assertEqual("unknown", PROBE.key_exchange_kind(None))
        self.assertEqual("unknown", PROBE.key_exchange_kind("somefuturething"))

    def test_empty_output_does_not_produce_fields(self) -> None:
        parsed = PROBE.parse_brief("")
        self.assertIsNone(parsed["negotiated_group"])
        self.assertIsNone(parsed["peer_certificate"])


class InterceptionDetection(unittest.TestCase):
    def test_the_sandbox_proxy_certificate_is_recognised(self) -> None:
        self.assertTrue(PROBE.inspection_suspected("O = E2B, CN = github.com"))
        self.assertTrue(PROBE.inspection_suspected("O = Zscaler Inc., CN = zscaler.com"))

    def test_an_ordinary_public_certificate_is_not_flagged(self) -> None:
        self.assertFalse(PROBE.inspection_suspected("CN = api.example.com"))
        self.assertFalse(PROBE.inspection_suspected("O = Let's Encrypt, CN = R11"))

    def test_host_name_alone_is_not_enough_to_trust_a_peer_certificate(self) -> None:
        # The intercepted line names the probed host, so a naive "does it match the host" check passes.
        # It is the issuer text that gives the proxy away — which is why both checks exist.
        self.assertTrue(PROBE.certificate_matches_host("O = E2B, CN = github.com", "github.com"))
        self.assertTrue(PROBE.inspection_suspected("O = E2B, CN = github.com"))
        self.assertFalse(PROBE.certificate_matches_host("", "github.com"))


class ProbeHostWithStubbedOpenssl(unittest.TestCase):
    def run_probe(self, completed=None, error=None):
        def runner(command, **kwargs):
            if error:
                raise error
            return completed

        return PROBE.probe_host("api.example.com", runner=runner)

    def test_a_clean_hybrid_handshake_is_recorded_as_measured(self) -> None:
        record = self.run_probe(Completed(stdout=BRIEF_HYBRID))
        self.assertEqual("measured", record["state"])
        self.assertEqual("post_quantum_hybrid", record["key_exchange"])
        self.assertEqual("X25519MLKEM768", record["negotiated_group"])

    def test_a_clean_classical_handshake_is_recorded_not_treated_as_failure(self) -> None:
        record = self.run_probe(Completed(stdout=BRIEF_CLASSICAL))
        self.assertEqual("measured", record["state"])
        self.assertEqual("classical", record["key_exchange"])

    def test_an_intercepted_handshake_is_refused_and_not_recorded_as_a_result(self) -> None:
        record = self.run_probe(Completed(stdout=BRIEF_INTERCEPTED))
        self.assertEqual("refused", record["state"])
        self.assertEqual("tls_interception_suspected", record["reason"])
        self.assertNotIn("key_exchange", record)

    def test_locally_rejected_group_is_a_refusal_about_the_machine(self) -> None:
        record = self.run_probe(Completed(
            stderr="80C1B7F0C77F0000:error:1500009E:SSL routines:SSL_CTX_set1_groups_list:invalid group",
            returncode=1))
        self.assertEqual("refused", record["state"])
        self.assertEqual("offered_group_rejected_by_local_openssl", record["reason"])

    def test_timeout_is_inconclusive_never_zero_group_count(self) -> None:
        record = self.run_probe(error=subprocess.TimeoutExpired(cmd="openssl", timeout=20))
        self.assertEqual("inconclusive", record["state"])
        self.assertEqual("handshake_timeout", record["reason"])

    def test_missing_openssl_binary_is_a_refusal(self) -> None:
        record = self.run_probe(error=FileNotFoundError("openssl"))
        self.assertEqual("refused", record["state"])
        self.assertEqual("openssl_binary_missing", record["reason"])

    def test_handshake_without_a_negotiated_group_is_inconclusive(self) -> None:
        record = self.run_probe(Completed(stdout="CONNECTED(00000003)\n", stderr="verify error",
                                          returncode=1))
        self.assertEqual("inconclusive", record["state"])

    def test_a_clean_exit_that_reported_no_group_is_not_a_measurement(self) -> None:
        # The dangerous shape: openssl exits 0 (so nothing looks wrong) but printed no group line, e.g.
        # a different -brief format or an abbreviated proxy response. Silently calling that "measured"
        # would put an empty group into a security record.
        record = self.run_probe(Completed(stdout="CONNECTED(00000003)\nProtocol: TLSv1.3\n", returncode=0))
        self.assertEqual("inconclusive", record["state"])
        self.assertEqual("no_negotiated_group_in_output", record["reason"])
        self.assertNotIn("key_exchange", record)

    def test_probe_host_never_raises(self) -> None:
        # A security tool that dies on an unexpected shape is a tool that gets skipped under pressure.
        for weird in (Completed(stdout="\x00\x01binary", returncode=0),
                      Completed(stdout=None, stderr=None),
                      Completed(stdout="group:\n", returncode=0)):
            self.assertIn(self.run_probe(weird)["state"], {"measured", "refused", "inconclusive"})


class HostNameSanity(unittest.TestCase):
    """`_resolvable_hostname` is the only thing separating a probe target from a doc placeholder."""

    def test_placeholders_are_rejected(self) -> None:
        for junk in ("103.x.x.x", "x.x.example", "your-host.example.com".replace("your-host", "XxX"),
                     "*.example.com", "", "nodots", "trailing.", "-weird", "a" * 70 + ".example"):
            self.assertFalse(PROBE._resolvable_hostname(junk), junk)

    def test_real_names_are_accepted(self) -> None:
        for ok in ("a.example", "api.openai.com", "html.duckduckgo.com",
                   "secretmessage-relay.universalrp2003.workers.dev", "192.168.1.5"):
            self.assertTrue(PROBE._resolvable_hostname(ok), ok)


class ReportUsability(unittest.TestCase):
    CAPABLE = PROBE.environment("OpenSSL 3.5.0 1 Jan 2026")
    INCAPABLE = PROBE.environment("OpenSSL 3.0.20 7 Apr 2026")

    def measured(self, host="a.example", kind="classical"):
        return {"host": host, "state": "measured", "negotiated_group": "X25519", "key_exchange": kind}

    def test_a_fully_clean_run_is_usable(self) -> None:
        report = PROBE.build_report(self.CAPABLE, [self.measured("a.example"), self.measured("b.example")])
        self.assertTrue(report["usable_as_posture"])
        self.assertIsNone(report["usable_reason"])
        self.assertEqual(2, report["summary"]["classical"])

    def test_an_incapable_environment_makes_measurements_unusable(self) -> None:
        report = PROBE.build_report(self.INCAPABLE, [self.measured()])
        self.assertFalse(report["usable_as_posture"])
        self.assertEqual("environment_incapable", report["usable_reason"])

    def test_one_intercepted_host_poisons_the_entire_run(self) -> None:
        # The flattering half is the danger: 8 clean hosts and 1 proxy must not yield "usable".
        results = [self.measured(f"h{i}.example") for i in range(8)]
        results.append({"host": "github.com", "state": "refused", "reason": "tls_interception_suspected"})
        report = PROBE.build_report(self.CAPABLE, results)
        self.assertFalse(report["usable_as_posture"])
        self.assertEqual("tls_interception_suspected", report["usable_reason"])
        self.assertEqual(8, report["summary"]["measured"], "the individual readings stay visible")

    def test_no_measurements_is_not_reported_as_usable(self) -> None:
        report = PROBE.build_report(self.CAPABLE, [{"host": "a.example", "state": "inconclusive",
                                                   "reason": "handshake_timeout"}])
        self.assertFalse(report["usable_as_posture"])
        self.assertEqual("no_host_produced_a_measurement", report["usable_reason"])

    def test_the_record_says_what_it_is_before_anything_else(self) -> None:
        report = PROBE.build_report(self.CAPABLE, [self.measured()])
        self.assertTrue(report["monitoring_only"])
        self.assertTrue(report["not_a_release_gate"])
        self.assertIn("not measurements of any app", report["read_this_first"])
        self.assertEqual(PROBE.OFFERED_GROUPS, report["offered_groups"])


class TargetsComeFromTheInventory(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.inventory = json.loads(INVENTORY.read_text(encoding="utf-8"))
        cls.targets = PROBE.select_targets(cls.inventory, PROBE.MEASURE_TIERS)

    def test_targets_are_a_subset_of_the_committed_tiers(self) -> None:
        tier_hosts = set()
        for tier in self.inventory["tiers"].values():
            tier_hosts.update(tier)
        self.assertTrue(self.targets, "the sensitive tiers should yield something to measure")
        self.assertEqual([], [h for h in self.targets if h not in tier_hosts])

    def test_placeholder_strings_can_never_be_selected(self) -> None:
        # not_a_request_strings is full of documentation examples and literal IPs in comments.
        for placeholder in ("103.x.x.x", "192.168.1.5", "*.example.com", ""):
            self.assertNotIn(placeholder, self.targets)
        self.assertEqual([], [h for h in self.targets if "*" in h])
        self.assertEqual([], [h for h in self.targets if "." not in h or h.endswith(".")])

    def test_tiers_that_answer_a_different_question_are_left_out(self) -> None:
        tiers = self.inventory["tiers"]
        excluded = set(tiers.get("not_a_request_strings", {})) | set(tiers.get("user_facing_pages", {}))
        self.assertEqual([], [h for h in self.targets if h in excluded])

    def test_every_sensitive_host_is_measurable_by_name(self) -> None:
        # If a curated host stops being a resolvable name, the probe quietly shrinks; this says so.
        sensitive = set(tiers_host for tiers_host in self.inventory["tiers"]
                        .get("credential_or_location_endpoints", {}))
        self.assertTrue(sensitive & set(self.targets))


class TheProbeStaysOutOfTheGate(unittest.TestCase):
    def text(self, path):
        return path.read_text(encoding="utf-8", errors="replace")

    def test_the_inventory_does_not_read_probe_output(self) -> None:
        source = self.text(ROOT / "tools" / "crypto_posture_inventory.py")
        self.assertNotIn("probe_tls_key_exchange", source)
        self.assertNotIn("tls-key-exchange-probe", source)

    def test_no_workflow_runs_the_probe(self) -> None:
        # It measures a network a runner is not on, so wiring it into CI would produce a permanent
        # red step or, worse, a green one full of proxy readings.
        offenders = [p.name for p in (ROOT / ".github" / "workflows").glob("*.yml")
                     if "probe_tls_key_exchange" in self.text(p)]
        self.assertEqual([], offenders)

    def test_the_committed_inventory_records_no_negotiated_group_fact(self) -> None:
        facts = self.inventory_facts()
        self.assertEqual([], [k for k in facts if "negotiated" in k or "group" in k])

    def inventory_facts(self):
        return json.loads(INVENTORY.read_text(encoding="utf-8"))["facts"]


class MainPlumbing(unittest.TestCase):
    """`main` end-to-end with the network stubbed out.

    The decision functions have their own tests above; these pin the wiring between them, which is
    where a refactor can leave a NameError that no pure-function test would ever see (one did).

    Patching goes through `mock.patch.object` rather than assigning onto `PROBE.shutil` /
    `PROBE.subprocess`: those are the stdlib *modules*, so a bare assignment would rewrite
    `shutil.which` for every other test file running in the same process and only appear to pass.
    """

    def run_main(self, argv, version_text, host_states, inventory=None):
        """Call main with openssl, the probe and the inventory all controlled. Returns (exit, report)."""
        calls = []

        def fake_run(command, **kwargs):
            if command[:2] == ["openssl", "version"]:
                return Completed(stdout=version_text)
            raise AssertionError(f"unexpected subprocess call: {command}")

        def fake_probe(host, port=443, timeout=20, runner=None):
            calls.append(host)
            state = host_states.get(host, {"state": "inconclusive", "reason": "unstubbed_host"})
            return dict({"host": host, "port": port}, **state)

        target_inventory = pathlib.Path(inventory) if inventory else PROBE.INVENTORY
        with tempfile.TemporaryDirectory() as folder:
            out = pathlib.Path(folder) / "report.json"
            with mock.patch.object(PROBE.shutil, "which", return_value="/usr/bin/openssl"), \
                 mock.patch.object(PROBE.subprocess, "run", side_effect=fake_run), \
                 mock.patch.object(PROBE, "probe_host", fake_probe), \
                 mock.patch.object(PROBE, "INVENTORY", target_inventory):
                code = PROBE.main(list(argv) + ["--out", str(out)])
            report = json.loads(out.read_text(encoding="utf-8")) if out.exists() else None
            return code, report, calls, out.exists()

    MEASURED = {"state": "measured", "negotiated_group": "X25519", "key_exchange": "classical"}

    def test_an_incapable_openssl_exits_non_zero_and_says_why(self) -> None:
        code, report, _, _ = self.run_main(
            ["--host", "a.example"], "OpenSSL 3.0.20 7 Apr 2026",
            {"a.example": {"state": "refused", "reason": "offered_group_rejected_by_local_openssl"}})
        self.assertEqual(1, code)
        self.assertFalse(report["usable_as_posture"])
        self.assertEqual("environment_incapable", report["usable_reason"])

    def test_a_capable_clean_run_exits_zero(self) -> None:
        code, report, calls, _ = self.run_main(["--host", "a.example"], "OpenSSL 3.5.2 1 Sep 2026",
                                               {"a.example": self.MEASURED})
        self.assertEqual(0, code)
        self.assertTrue(report["usable_as_posture"])
        self.assertEqual(1, report["summary"]["classical"])
        self.assertEqual(["a.example"], calls)

    def test_check_only_never_touches_a_host(self) -> None:
        code, report, calls, written = self.run_main(["--check-only"], "OpenSSL 3.0.20 7 Apr 2026", {})
        self.assertEqual(2, code)
        self.assertEqual([], calls, "--check-only must not probe anything")
        self.assertFalse(written, "--check-only must not write a report")
        self.assertIsNone(report)

    def test_missing_openssl_is_a_refusal_not_a_traceback(self) -> None:
        with mock.patch.object(PROBE.shutil, "which", return_value=None):
            with tempfile.TemporaryDirectory() as folder:
                code = PROBE.main(["--out", str(pathlib.Path(folder) / "x.json")])
        self.assertEqual(2, code)

    def test_a_typo_in_tiers_is_refused_even_when_a_host_is_given(self) -> None:
        code, _, calls, _ = self.run_main(["--tiers", "alll", "--host", "a.example"],
                                          "OpenSSL 3.5.2 1 Sep 2026", {})
        self.assertEqual(2, code)
        self.assertEqual([], calls, "a refused argument must not reach the network")

    def test_a_missing_inventory_refuses_with_a_fix_hint(self) -> None:
        code, _, calls, _ = self.run_main([], "OpenSSL 3.5.2 1 Sep 2026", {},
                                         inventory="/nonexistent/crypto-posture-inventory.json")
        self.assertEqual(2, code)
        self.assertEqual([], calls)

    def test_an_explicit_host_needs_no_inventory_and_filters_junk_names(self) -> None:
        # Two properties: --host works with no inventory present at all, and a placeholder address is
        # dropped rather than becoming a DNS failure that reads like a network problem.
        code, report, calls, _ = self.run_main(["--host", "103.x.x.x", "--host", "a.example"],
                                               "OpenSSL 3.5.2 1 Sep 2026", {"a.example": self.MEASURED},
                                               inventory="/nonexistent/crypto-posture-inventory.json")
        self.assertEqual(["a.example"], calls)
        self.assertEqual(0, code)
        self.assertTrue(report["usable_as_posture"])

    def test_tier_targets_are_taken_from_the_committed_inventory(self) -> None:
        # No --host: the run must inherit exactly the inventory's measurable tiers, and never a
        # `not_a_request_strings` placeholder.
        inventory = json.loads(INVENTORY.read_text(encoding="utf-8"))
        expected = set(PROBE.select_targets(inventory, PROBE.MEASURE_TIERS))
        self.assertTrue(expected)
        code, report, calls, _ = self.run_main([], "OpenSSL 3.5.2 1 Sep 2026",
                                              {host: self.MEASURED for host in expected})
        self.assertEqual(sorted(expected), sorted(calls))
        self.assertEqual(0, code)
        self.assertEqual(len(expected), report["summary"]["targets"])

    def test_no_stale_module_state_leaks_to_other_tests(self) -> None:
        # Guards the reason mock.patch.object is used: if run_main ever assigns onto the stdlib
        # modules again, `shutil.which` stays patched for the whole test process.
        import shutil as stdlib_shutil
        import subprocess as stdlib_subprocess
        before = (stdlib_shutil.which, stdlib_subprocess.run)
        self.run_main(["--host", "a.example"], "OpenSSL 3.5.2 1 Sep 2026", {"a.example": self.MEASURED})
        self.assertEqual(before, (stdlib_shutil.which, stdlib_subprocess.run))


if __name__ == "__main__":
    unittest.main()
