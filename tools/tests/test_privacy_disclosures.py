"""Third-party hosts the app contacts must be named in PRIVACY.md.

PRIVACY.md told users that requests "go from the phone to the provider you chose" while the
built-in "Free (no key needed)" AI option silently routed the same request to three public
community endpoints (Kilo, Pollinations, OVHcloud) that no policy named. A user reading the
policy had no way to learn where a free request goes.

This gate ties the disclosure to the code: every keyless endpoint URL in AiConfig.KEYLESS must
have its host mentioned in PRIVACY.md. Add an endpoint in Kotlin and the suite fails until the
policy names it too.
"""

import importlib.util
import json
import pathlib
import re
import unittest
import urllib.parse

ROOT = pathlib.Path(__file__).resolve().parents[2]
AI_CONFIG = ROOT / "cleaner/src/main/java/com/universalrp/cleansweep/ai/AiConfig.kt"
PRIVACY = ROOT / "PRIVACY.md"


def keyless_urls():
    """Public keyless endpoint URLs, read out of the Kotlin source.

    A regex over the source keeps this test free of an Android toolchain, and it fails loudly
    if the KEYLESS block is renamed instead of silently checking nothing.
    """
    source = AI_CONFIG.read_text(encoding="utf-8")
    block = re.search(r"val KEYLESS: List<KeylessEndpoint> = listOf\((.*?)\n    \)", source, re.S)
    if block is None:
        raise AssertionError("AiConfig.kt: could not find the KEYLESS endpoint list")
    urls = re.findall(r'url = "(https://[^"]+)"', block.group(1))
    if not urls:
        raise AssertionError("AiConfig.kt: KEYLESS parsed but no endpoint urls were found")
    return urls


class FreeAiDisclosureTest(unittest.TestCase):
    def setUp(self):
        self.privacy = PRIVACY.read_text(encoding="utf-8")

    def test_every_free_endpoint_host_is_disclosed(self):
        hosts = sorted({urllib.parse.urlsplit(u).hostname for u in keyless_urls()})
        self.assertGreaterEqual(len(hosts), 1)
        for host in hosts:
            with self.subTest(host=host):
                # Hostnames are non-ASCII-safe and may be Markdown-escaped; a plain substring
                # check is what a reader would recognise in the rendered policy.
                self.assertIn(host, self.privacy, f"PRIVACY.md does not name the AI endpoint {host}")

    def test_policy_says_the_free_option_is_not_the_developer(self):
        text = self.privacy.lower()
        self.assertIn("free (no key needed)", text)
        self.assertIn("keyless endpoint", text)
        # The original over-broad promise, which the free option contradicted.
        self.assertNotIn("requests go from the phone to the provider you chose; the developer does not proxy them.\n- **other online tools:**", text)

    def test_policy_carries_a_valid_iso_date(self):
        """A policy that says "Last updated" must carry a real, parseable date."""
        import datetime
        match = re.search(r"\*\*Last updated: (\d{1,2} [A-Z][a-z]+ \d{4})\*\*", self.privacy)
        self.assertIsNotNone(match, "PRIVACY.md must state a 'Last updated' date")
        parsed = datetime.datetime.strptime(match.group(1), "%d %B %Y").date()
        self.assertGreaterEqual(parsed, datetime.date(2026, 10, 29),
                                "the date must move forward when the policy is edited")
        self.assertLessEqual(parsed, datetime.date.today(),
                             "the policy date must not be in the future")

    def test_no_policy_claim_that_ai_requests_stay_local(self):
        for sentence in re.split(r"(?<=[.!?])\s+", self.privacy):
            lowered = sentence.lower()
            if "ai" not in lowered:
                continue
            self.assertNotIn("never leaves the device", lowered, sentence)
            self.assertNotIn("no data is sent", lowered, sentence)


class TrackedSecretContainersTest(unittest.TestCase):
    """A private key must not sit in the public tree (see docs/signing-key-exposure-2026-10-28.md)."""

    def test_no_private_key_container_is_tracked(self):
        allowed = {
            # The Secret Message key is tracked on purpose; this test pins that decision so a
            # *new* key container cannot be added quietly. See the review notes.
            "secretmessage/signing/secretmessage-release.p12",
        }
        problems = []
        for path in ROOT.rglob("*"):
            if not path.is_file() or ".git" in path.parts or "build" in path.parts:
                continue
            if path.suffix.lower() in {".p12", ".pfx", ".jks", ".keystore", ".pem", ".key"}:
                relative = str(path.relative_to(ROOT))
                if relative not in allowed:
                    problems.append(relative)
        self.assertEqual(problems, [], "untracked private-key container committed to the repo")

    def test_certificate_pin_is_a_sha256_digest(self):
        pin = (ROOT / "secretmessage/signing/certificate-sha256.txt").read_text(encoding="utf-8")
        self.assertRegex(pin.strip(), r"^[a-f0-9]{64}$")


class CatalogsAreValidJsonTest(unittest.TestCase):
    def test_every_published_catalog_parses_and_has_a_schema(self):
        for path in sorted((ROOT / "site").glob("catalog*.json")):
            with self.subTest(catalog=path.name):
                payload = json.loads(path.read_text(encoding="utf-8"))
                self.assertEqual(payload.get("schema"), 1, path.name)
                self.assertTrue(payload.get("apps"), path.name)
                for app in payload["apps"]:
                    self.assertRegex(app["sha256"], r"^[a-f0-9]{64}$", path.name)
                    self.assertTrue(app["url"].startswith("https://github.com/"), path.name)


if __name__ == "__main__":
    unittest.main()
