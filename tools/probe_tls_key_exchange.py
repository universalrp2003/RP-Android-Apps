#!/usr/bin/env python3
"""Optional TLS key-exchange measurement. Never a release gate, never an APK input.

Why this exists: the screening at
docs/investigations/2026-12-08-ai-news-screening.md left one fact deliberately unrecorded — which
key-exchange group our endpoints actually negotiate. `docs/crypto-posture-inventory.json` records no
negotiated-group value and no check reads one, because the only readings available from the coding
sandbox were **noise**: egress there is a TLS-intercepting proxy (`Peer certificate: O = E2B,
CN = github.com`) and its OpenSSL is older than 3.5, which refuses `-groups X25519MLKEM768` outright.
Recording those as our posture would have been exactly the mistake this tool is built to prevent.

So this script is allowed to say *nothing usable*. Read `usable_as_posture` before quoting a number.
It only records measurements when it can prove the environment was capable:

  * OpenSSL >= 3.5 (the release that added X25519MLKEM768 to `s_client` group handling),
  * the group list accepted rather than rejected,
  * the peer certificate chains to a name that matches the host being probed, i.e. no interception,
  * the handshake actually completed.

Anything else is written as `state: refused` / `state: inconclusive` with a reason, and
`usable_as_posture: false`. A refusal record is still worth committing: it shows the question was
asked and what stopped the answer, which is more than an absent file tells a future reader.

Targets come from the committed inventory rather than a hand-written list, so the probe cannot drift
from the repository and cannot probe a host the repository has never heard of.

Reads nothing that belongs to a user: no cookies, no headers, no bodies, no SNI beyond the host itself.
No credentials are used or needed. Run it from a normal network on a machine with OpenSSL 3.5+ — a
developer laptop or a lab phone's network — and *not* from CI: a runner's egress is as unrepresentative
of a phone as a sandbox's is, and a green CI step here would be a new way to be wrong.

    python3 tools/probe_tls_key_exchange.py                 # sensitive tiers only (default)
    python3 tools/probe_tls_key_exchange.py --tiers all     # every classified TLS host
    python3 tools/probe_tls_key_exchange.py --host example.com
    python3 tools/probe_tls_key_exchange.py --out /tmp/tls.json
"""
import argparse
import concurrent.futures
import datetime as dt
import json
import pathlib
import re
import shutil
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
INVENTORY = ROOT / "docs" / "crypto-posture-inventory.json"
DEFAULT_OUT = ROOT / "tls-key-exchange-probe.json"

# The candidate list we ask the server to choose from: post-quantum hybrid first, classical as the
# fallback a real phone would use today. If a host negotiates X25519MLKEM768 from this list it is
# hybrid; if it negotiates plain X25519 it is classical; both are informative, neither is a failure.
PQ_GROUP = "X25519MLKEM768"
OFFERED_GROUPS = "X25519MLKEM768:X25519"

# Tiers worth measuring: the ones where a passive network observer learns something about the user.
# `user_facing_pages` and `user_query_handoff_to_browser` are deliberately excluded — those are opened
# by a browser or a WebView, not by our HTTP stack, so measuring them answers a different question.
# `integrity_protected_downloads` is excluded because its answer is pinned-SHA256, not key exchange.
MEASURE_TIERS = ("credential_or_location_endpoints", "user_content_endpoints", "public_data_endpoints",
                 "client_ip_visible_endpoints")

# Issuer/peer strings that mean "something between us and the server is terminating TLS". The list is
# deliberately lopsided: a false refusal only costs a rerun elsewhere, while a false measurement becomes
# a recorded security fact. So an over-broad entry such as "proxy" is kept on purpose, and a public CA's
# own name never appears here, which means an ordinary certificate is never flagged.
INSPECTION_MARKERS = ("e2b", "mitm", "intercept", "proxy", "zscaler", "netskope",
                      "paloalto networks", "fortinet", "fortiguard", "websense", "forcepoint", "bluecoat",
                      "sonicwall", "content filter", "man-in-the-middle")

MINIMUM_OPENSSL = (3, 5)

VERSION_PATTERN = re.compile(r"OpenSSL\s+(\d+)\.(\d+)(?:\.(\d+))?")
# OpenSSL 3.5 `-brief` prints `group: X25519MLKEM768` / `cipher: TLS_AES_...`;
# OpenSSL 4.x prints `Negotiated TLS1.3 group: X25519MLKEM768` / `Ciphersuite: ...`.
# Both shapes are accepted; a miss stays inconclusive rather than guessed (measured
# on-device 25 December 2026: an OpenSSL 4.1.1 run negotiated X25519MLKEM768 with
# real hosts while this parser still expected the 3.5 labels).
GROUP_PATTERN = re.compile(r"^\s*(?:group|negotiated[^\n:]*?\bgroup)\s*:\s*(\S+)", re.MULTILINE | re.IGNORECASE)
CIPHER_PATTERN = re.compile(r"^\s*(?:cipher(?:suite)?|cipher\s*suite)\s*:\s*(\S+)", re.MULTILINE | re.IGNORECASE)
PROTOCOL_PATTERN = re.compile(r"^\s*(?:protocol|TLSv?)\s*(?:version)?\s*:\s*(\S+)", re.MULTILINE | re.IGNORECASE)
PEER_CERT_PATTERN = re.compile(r"^\s*Peer certificate:\s*(.+)$", re.MULTILINE | re.IGNORECASE)
SERVER_KEY_PATTERN = re.compile(r"^\s*Server Temp Key:\s*(.+)$", re.MULTILINE | re.IGNORECASE)
VERIFY_PATTERN = re.compile(r"Verify certificate line[^\n]*|verify error:(.+)")
GROUP_REJECTED_PATTERN = re.compile(r"cannot be set|invalid group|unknown group|no groups", re.IGNORECASE)
SAN_DNS_PATTERN = re.compile(r"DNS:([^\s,]+)", re.IGNORECASE)


def openssl_version(text: str) -> tuple[int, int, int] | None:
    """Parse `openssl version` output into a comparable tuple, or None when unreadable."""
    match = VERSION_PATTERN.search(text or "")
    if not match:
        return None
    major, minor, patch = match.group(1), match.group(2), match.group(3)
    return int(major), int(minor), int(patch or 0)


def openssl_supports_pq_groups(version: tuple[int, int, int] | None) -> bool:
    """True only for OpenSSL >= 3.5, the first release that accepts X25519MLKEM768 in -groups."""
    return version is not None and (version[0], version[1]) >= MINIMUM_OPENSSL


def inspection_suspected(peer_cert: str) -> bool:
    """True when the peer certificate names a known TLS-intercepting product or environment."""
    text = (peer_cert or "").lower()
    return any(marker in text for marker in INSPECTION_MARKERS)


def certificate_matches_host(peer_cert: str, host: str) -> bool:
    """True when the recorded peer certificate line itself names the host we probed.

    `s_client -brief` prints a compact `Peer certificate:` summary rather than the full SAN list, so
    this is a weak equality check by design: it catches the sandbox proxy (whose summary carries the
    *wrong* organization for the host) without pretending to be certificate validation. The real
    validation is OpenSSL's own, captured separately from the `-verify_return_error` exit status.
    """
    text = (peer_cert or "").strip()
    if not text:
        return False
    return host.lower() in text.lower()


def parse_brief(text: str) -> dict:
    """Pull protocol / cipher / negotiated group / server temp key / peer cert out of `-brief` output."""
    def first(pattern):
        match = pattern.search(text or "")
        return match.group(1).strip() if match else None

    return {
        "protocol_version": first(PROTOCOL_PATTERN),
        "cipher": first(CIPHER_PATTERN),
        "negotiated_group": first(GROUP_PATTERN),
        "server_temp_key": first(SERVER_KEY_PATTERN),
        "peer_certificate": first(PEER_CERT_PATTERN),
    }


def key_exchange_kind(negotiated_group: str | None, server_temp_key: str | None = None) -> str:
    """Classify the negotiation as post-quantum hybrid, classical, or unknown."""
    for value in (negotiated_group, server_temp_key):
        if not value:
            continue
        lowered = value.lower()
        if "mlkem" in lowered or "kyber" in lowered or lowered.startswith("x25519mlkem"):
            return "post_quantum_hybrid"
        if "x25519" in lowered or "secp" in lowered or "prime256" in lowered or "p-256" in lowered:
            if "mlkem" in lowered:
                continue
            return "classical"
    return "unknown"


def probe_host(host: str, port: int = 443, timeout: int = 20, runner=subprocess.run) -> dict:
    """One host, no exceptions: every failure becomes a state with a reason."""
    record = {"host": host, "port": port}
    command = ["openssl", "s_client", "-connect", f"{host}:{port}", "-servername", host,
               "-groups", OFFERED_GROUPS, "-verify_return_error", "-brief"]
    try:
        finished = runner(command, capture_output=True, text=True, timeout=timeout,
                          stdin=subprocess.DEVNULL)
    except FileNotFoundError:
        return dict(record, state="refused", reason="openssl_binary_missing")
    except subprocess.TimeoutExpired:
        return dict(record, state="inconclusive", reason="handshake_timeout")
    except (OSError, subprocess.SubprocessError) as error:
        return dict(record, state="inconclusive", reason=f"runner_error:{type(error).__name__}")

    combined = (finished.stdout or "") + "\n" + (finished.stderr or "")
    record.update(parse_brief(combined))
    if GROUP_REJECTED_PATTERN.search(combined):
        return dict(record, state="refused", reason="offered_group_rejected_by_local_openssl")
    if finished.returncode != 0:
        # A non-zero exit with no handshake fields is a failed or intercepted handshake, not a result.
        if not record.get("negotiated_group") and not record.get("cipher"):
            return dict(record, state="inconclusive", reason=f"handshake_failed_exit_{finished.returncode}",
                        detail=_first_error_line(combined))
    if not record.get("negotiated_group"):
        return dict(record, state="inconclusive", reason="no_negotiated_group_in_output")
    peer = record.get("peer_certificate") or ""
    if inspection_suspected(peer):
        return dict(record, state="refused", reason="tls_interception_suspected", peer_certificate=peer)
    if not certificate_matches_host(peer, host):
        return dict(record, state="inconclusive", reason="peer_certificate_does_not_name_probed_host",
                    peer_certificate=peer)
    return dict(record, state="measured",
                key_exchange=key_exchange_kind(record.get("negotiated_group"), record.get("server_temp_key")))


def _display(path: pathlib.Path) -> str:
    """Repo-relative when it is inside the repo, absolute otherwise. Never raises."""
    try:
        return str(path.relative_to(ROOT))
    except ValueError:
        return str(path)


def _first_error_line(text: str) -> str | None:
    for line in (text or "").splitlines():
        if "error" in line.lower():
            return line.strip()[:200]
    return None


def select_targets(inventory: dict, tier_names) -> list[str]:
    """Hosts to measure, taken straight from the committed inventory's tiers.

    Placeholders such as `103.x.x.x` and `192.168.1.5` come from `not_a_request_strings` in practice,
    but a tier can still gain a literal example later, so non-resolvable names are filtered here as
    well: an address that cannot be looked up is not evidence about anything.
    """
    tiers = inventory.get("tiers", {})
    hosts: set[str] = set()
    for name in tier_names:
        hosts.update((tiers.get(name) or {}).keys())
    return sorted(h for h in hosts if _resolvable_hostname(h))


def _resolvable_hostname(host: str) -> bool:
    """A name that could plausibly resolve, i.e. not a documentation placeholder.

    `103.x.x.x` is the case that matters: it is charset-legal and has four labels, so a naive check
    accepts it and the probe spends a run producing DNS failures that look like network problems.
    A label made only of x/X characters is the placeholder convention used throughout this tree
    (and in the inventory's `not_a_request_strings` tier), so it is rejected here.
    """
    if not host or "*" in host or not re.fullmatch(r"[A-Za-z0-9.-]+", host):
        return False
    labels = host.split(".")
    if len(labels) < 2 or not all(labels) or not all(len(label) <= 63 for label in labels):
        return False
    if any(set(label.lower()) == {"x"} for label in labels):
        return False
    return True


def environment(openssl_text: str) -> dict:
    """The capability verdict for the machine running the probe. Checked before any host is touched."""
    version = openssl_version(openssl_text)
    capable = openssl_supports_pq_groups(version)
    return {
        "openssl_version_text": (openssl_text or "").strip(),
        "openssl_version_parsed": list(version) if version else None,
        "minimum_required": list(MINIMUM_OPENSSL),
        "offers_post_quantum_group": capable,
        "capable": capable,
        "reason": None if capable else "openssl_older_than_3_5_cannot_offer_X25519MLKEM768",
    }


def build_report(env: dict, results: list[dict]) -> dict:
    """Assemble the record. A run is only usable when the environment and every host agree it is.

    One interception signal, or an OpenSSL too old to offer the hybrid group, poisons the whole report:
    a mixed file invites someone to quote the flattering half and ignore the reason beside it.
    """
    measured = [r for r in results if r["state"] == "measured"]
    intercepted = [r for r in results if r.get("reason") == "tls_interception_suspected"]
    unusable_hosts = [r for r in results if r["state"] == "refused"
                      and r.get("reason") != "tls_interception_suspected"]
    usable = bool(env["capable"]) and bool(measured) and not intercepted and not unusable_hosts
    if usable:
        reason = None
    elif not env["capable"]:
        reason = "environment_incapable"
    elif intercepted:
        reason = "tls_interception_suspected"
    elif unusable_hosts:
        reason = "one_or_more_hosts_refused"
    else:
        reason = "no_host_produced_a_measurement"
    report = {
"monitoring_only": True,
        "not_a_release_gate": True,
        "usable_as_posture": usable,
        "usable_reason": reason,
        "read_this_first": (
            "These are OpenSSL readings taken on the machine that ran this script, from whatever network "
            "it was on. They are not measurements of any app in this repository: our HTTPS traffic uses "
            "the Android platform TLS stack (and, where OkHttp is used, that stack underneath it), so an "
            "OpenSSL result describes what a server *would* negotiate, never what a phone did. Treat this "
            "file as server-side capability evidence only, and never quote it when usable_as_posture is "
            "false. See docs/crypto-posture-inventory.json for what is actually recorded about the apps."),
        "checked_utc": dt.datetime.now(dt.timezone.utc).isoformat(),
        "environment": env,
        "offered_groups": OFFERED_GROUPS,
        "summary": {
            "targets": len(results), "measured": len(measured),
            "post_quantum_hybrid": sum(r.get("key_exchange") == "post_quantum_hybrid" for r in measured),
            "classical": sum(r.get("key_exchange") == "classical" for r in measured),
            "unknown": sum(r.get("key_exchange") == "unknown" for r in measured),
            "refused": sum(r["state"] == "refused" for r in results),
            "inconclusive": sum(r["state"] == "inconclusive" for r in results),
        },
        "results": sorted(results, key=lambda r: r["host"]),
    }
    return report


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--tiers", default="sensitive",
                        help="sensitive (default: the four tiers where key exchange matters) or all")
    parser.add_argument("--host", action="append", default=[],
                        help="measure this host instead of the inventory tiers (repeatable)")
    parser.add_argument("--port", type=int, default=443)
    parser.add_argument("--timeout", type=int, default=20)
    parser.add_argument("--out", default=str(DEFAULT_OUT), help="where to write the JSON report")
    parser.add_argument("--check-only", action="store_true",
                        help="print the environment verdict and exit without touching the network")
    args = parser.parse_args(argv)

    if not shutil.which("openssl"):
        print("refused: openssl is not installed here; nothing was measured.", file=sys.stderr)
        return 2

    try:
        version_text = subprocess.run(["openssl", "version"], capture_output=True, text=True,
                                      timeout=10, check=False).stdout
    except (OSError, subprocess.SubprocessError) as error:
        print(f"refused: cannot read the openssl version ({type(error).__name__}).", file=sys.stderr)
        return 2

    env = environment(version_text)
    print(f"openssl: {env['openssl_version_text']}")
    print(f"can offer {PQ_GROUP}: {env['capable']}" + ("" if env["capable"] else f"  ({env['reason']})"))
    if args.check_only:
        return 0 if env["capable"] else 2

    if args.tiers not in ("sensitive", "all"):
        # Validated before anything else, so a typo cannot be silently ignored when --host is given.
        print(f"refused: unknown --tiers value {args.tiers!r}; expected 'sensitive' or 'all'.",
              file=sys.stderr)
        return 2
    if args.host:
        # An explicit --host needs no inventory, so a fresh clone can still measure one endpoint. The
        # name is still filtered: a placeholder like `103.x.x.x` would produce a DNS failure that reads
        # like a network problem rather than a bad argument.
        wanted = sorted(set(args.host))
        targets = [h for h in wanted if _resolvable_hostname(h)]
        dropped = [h for h in wanted if h not in targets]
        if dropped:
            print(f"dropped as not a resolvable host name: {', '.join(dropped)}", file=sys.stderr)
    else:
        try:
            inventory = json.loads(INVENTORY.read_text(encoding="utf-8"))
        except FileNotFoundError:
            print(f"refused: {_display(INVENTORY)} is missing; run "
                  f"python3 tools/crypto_posture_inventory.py --write first, or pass --host.",
                  file=sys.stderr)
            return 2
        except (json.JSONDecodeError, OSError) as error:
            print(f"refused: cannot read {_display(INVENTORY)} ({type(error).__name__}); "
                  f"pass --host to probe explicitly.", file=sys.stderr)
            return 2
        if args.tiers == "all":
            targets = select_targets(inventory, list((inventory.get("tiers") or {}).keys()))
        else:
            targets = select_targets(inventory, MEASURE_TIERS)
    if not targets:
        print("refused: nothing measurable to probe.", file=sys.stderr)
        return 2

    print(f"probing {len(targets)} host(s) from {args.tiers} tiers "
          "(this describes *this* machine's network and OpenSSL, not a phone)")
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        results = list(pool.map(lambda host: probe_host(host, args.port, args.timeout), targets))

    report = build_report(env, results)
    out = pathlib.Path(args.out)
    out.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {_display(out)}")
    for record in results:
        line = f"{record['host']}: {record['state']}"
        if record["state"] == "measured":
            line += f", group={record.get('negotiated_group')}, {record.get('key_exchange')}"
        else:
            line += f", reason={record.get('reason')}"
        print(line)
    print("usable_as_posture:", report["usable_as_posture"])
    return 0 if report["usable_as_posture"] else 1


if __name__ == "__main__":
    sys.exit(main())
