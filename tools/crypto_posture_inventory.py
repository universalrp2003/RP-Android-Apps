#!/usr/bin/env python3
"""Derive the repository's cryptographic posture inventory from source, never from memory.

Action item 1 of the 2 December 2026 ONCD/NSA/CISA guidance is "inventory where cryptography is
used". The lesson of `docs/investigations/2026-12-08-ai-news-screening.md` is that such an
inventory is only worth having if it is re-derived: the screening found that nothing in 1,082
non-generated Kotlin files can even *ask* for a post-quantum TLS group, and that claim is exactly
the kind that silently stops being true the moment someone adds a dependency.

So the numbers in `docs/crypto-posture-inventory.json` are produced by this file from the tree, and
`tools/tests/test_crypto_posture_inventory.py` fails CI when the committed document and the source
disagree. Run `--check` locally, `--write` to refresh the document after a deliberate change.

Fail-closed by construction: an unclassified network endpoint, a missing module, or a new TLS
control keyword is an error, never a warning. Nothing here opens a socket.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import re
import subprocess
import sys
import tomllib

ROOT = pathlib.Path(__file__).resolve().parents[1]
INVENTORY = ROOT / "docs" / "crypto-posture-inventory.json"
SCHEMA = "rp-crypto-posture/1"

# --- derivation patterns ---------------------------------------------------------------------

URL_HOST = re.compile(r"(?:https?|wss?)://([A-Za-z0-9._-]+)")

# WebRTC ICE servers are written `stun:host:port` and `turn:host:443?transport=tcp` — no `//`, so
# URL_HOST never saw any of them. That was a real blind spot, not a cosmetic one: a TURN relay
# forwards the call's media and is configured with a username and password, and a STUN server answers
# with the device's public address. An inventory that claims to classify "every network endpoint" and
# misses both is worse than no inventory, because it reads like coverage.
#
# Two shapes have to be handled at once, and they pull in opposite directions:
#
#  * ICE URLs appear both bare (`turn:host:443`) and slashed (`turn://host:443?transport=tcp`), so the
#    separator is `{0,2}` slashes rather than required.
#  * `turn:` is an ordinary English word. Demanding a host character immediately after the optional
#    slashes is what keeps the Tamil UI string "turn: மற்றும் turns: URL-களை…" out of the results:
#    prose has a space there, an ICE URL never does.
#
# tools/tests/test_crypto_posture_inventory.py pins both directions, because a pattern written to pass one
# of them tends to silently break the other.
ICE_HOST = re.compile(r"(?:stuns?|turns?):(?:/{0,2})([A-Za-z0-9._-]+)")
INCLUDE = re.compile(r'include\("(:[A-Za-z0-9_-]+)"\)')
PROJECT_DIR = re.compile(r'project\("(:[A-Za-z0-9_-]+)"\)\.projectDir = file\("([^"]+)"\)')
MIN_SDK = re.compile(r"minSdk\s*=\s*(\d+)")

# Compose Desktop is a JVM candidate, so Android minSdk facts do not apply to it.
NON_ANDROID_MODULES = {":rpastrology-desktop", ":sitekanakku-desktop"}
CONVENTION_PLUGIN_SOURCE = (
    ROOT / "build-logic/src/main/kotlin/RpAndroidApplicationConventionPlugin.kt"
)
LIBRARY_PLUGIN_SOURCE = (
    ROOT / "build-logic/src/main/kotlin/RpAndroidLibraryConventionPlugin.kt"
)
OKHTTP = re.compile(r"com\.squareup\.okhttp3:okhttp:([0-9][^\"'\s]*)")
CONSCRYPT = re.compile(r"org\.conscrypt:[A-Za-z0-9_.-]+:([0-9][^\"'\s]*)")


def catalog_library_versions() -> dict[str, str]:
    """Resolved {coordinate: version} for libraries in gradle/libs.versions.toml.

    Migrated modules reference libraries as `libs.*` accessors, so a literal scan
    of their build files no longer sees any version. Versionless (BOM-managed)
    entries are omitted; callers that require a version fail closed on absence.
    """
    path = ROOT / "gradle" / "libs.versions.toml"
    if not path.exists():
        return {}
    parsed = tomllib.loads(path.read_text(encoding="utf-8"))
    versions = parsed.get("versions", {})
    resolved: dict[str, str] = {}
    libraries = parsed.get("libraries", {})
    for entry in libraries.values():
        group, name = entry.get("group"), entry.get("name")
        version = entry.get("version")
        if isinstance(version, dict) and isinstance(version.get("ref"), str):
            version = versions.get(version["ref"])
        if group and name and isinstance(version, str):
            resolved[f"{group}:{name}"] = version
    return resolved

# Keywords that would mean the app itself chooses TLS parameters. Each one being absent is a
# recorded fact in the document, so the day one appears the document must be updated on purpose.
TLS_CONTROLS = {
    "SSLContext": r"\bSSLContext\b",
    "ConnectionSpec": r"\bConnectionSpec\b",
    "namedGroups": r"\bnamedGroups\b",
    "setNamedGroups": r"\bsetNamedGroups\b",
    "Conscrypt": r"\bConscrypt\b",
    "ProviderInstaller": r"\bProviderInstaller\b",
    "X509TrustManager": r"\bX509TrustManager\b",
    "HostnameVerifier": r"\bHostnameVerifier\b",
    "TLSv1.3": r"\bTLSv1\.3\b",
    "TLSv1.2": r"\bTLSv1\.2\b",
}

# The one place where an app answers TLS instead of asking for it: Smart File Manager's Wi-Fi page
# on the local network, for a browser that will only use https. These files hold a server-side
# SSLContext with the phone's own (self-signed, per-start, in-memory) certificate. They are left
# out of TLS_CONTROLS on purpose, because that list is about the parameters of OUTGOING
# connections, and they are recorded on their own under `inbound_tls_server` instead. A listed file
# that is missing, or that starts to make an outgoing connection, fails the checks below.
INBOUND_TLS_SERVER_FILES = (
    "filemanager/app/src/main/java/com/universalrp/smartfiles/core/SelfSigned.kt",
    "filemanager/app/src/main/java/com/universalrp/smartfiles/core/TlsChannel.kt",
)
# What would turn a server-side file into a client: none of these may appear in the files above.
INBOUND_TLS_CLIENT_SIGNS = {
    "client_mode": r"useClientMode\s*=\s*true",
    "socket_factory": r"\b(?:SSLSocketFactory|socketFactory)\b",
    "trust_manager": r"\b(?:TrustManager|TrustManagerFactory|X509TrustManager|HostnameVerifier)\b",
    "outgoing_connection": r"\b(?:HttpURLConnection|OkHttpClient|openConnection|URL\()",
}

HTTP_STACKS = {
    "HttpURLConnection": r"\bHttpURLConnection\b",
    "OkHttpClient": r"\bOkHttpClient\b",
    "WebView": r"\bWebView\b",
}

# Public-key algorithm identities that live in the tree: label -> (file, exact needle). The needles
# are what must stay findable, so a suite change fails the gate instead of quietly rewriting it.
PUBLIC_KEY_MARKERS = {
    "openmls_native_suite": (
        "secretmessage/native/src/lib.rs", "MLS_128_DHKEMX25519_AES128GCM_SHA256_Ed25519"),
    "mls_rs_native_suite": (
        "secretmessage/native-mls-rs/src/lib.rs", "CipherSuite::CURVE25519_AES128"),
    "user_visible_suite": (
        "secretmessage/wifi-test/app/src/main/java/com/rpideas/secretmessage/wifitest/ConnectionDiagram.kt",
        "MLS_128_DHKEMX25519_AES128GCM_SHA256_Ed25519"),
}

# How PRIVACY.md refers to a host when it does not print the hostname. Without this the gap list
# would claim Microsoft and MalwareBazaar are undisclosed just because the file says
# "the selected TTS provider" or "MalwareBazaar" instead of the DNS name.
DISCLOSURE_ALIASES = {
    "speech.platform.bing.com": ("microsoft's edge read-aloud", "edge read-aloud",
        "speech.platform.bing.com", "text-to-speech provider", "tts provider"),
    "mb-api.abuse.ch": ("malwarebazaar", "abuse.ch", "mb-api.abuse.ch"),
    "www.virustotal.com": ("virustotal",),
    "safebrowsing.googleapis.com": ("safe browsing", "safebrowsing.googleapis.com"),
    "security.cloudflare-dns.com": ("cloudflare", "security.cloudflare-dns.com"),
    "api.kilo.ai": ("kilo", "api.kilo.ai"),
    "text.pollinations.ai": ("pollinations",),
    "oai.endpoints.kepler.ai.cloud.ovh.net": ("ovhcloud", "ovh"),
    "pollinations.ai": ("pollinations",),
    "api.postalpincode.in": ("india post", "postalpincode"),
    "api.open-meteo.com": ("open-meteo", "open-meteo", "api.open-meteo.com"),
    "geocoding-api.open-meteo.com": ("open-meteo geocoding", "open-meteo"),
    "api.tomorrow.io": ("tomorrow.io",),
    "api.github.com": ("github",),
    "github.com": ("github",),
    "universalrp2003.github.io": ("universalrp2003.github.io", "official website"),
    "at1.api.radio-browser.info": ("radio-browser",),
    "de1.api.radio-browser.info": ("radio-browser",),
    "de2.api.radio-browser.info": ("radio-browser",),
    "nl1.api.radio-browser.info": ("radio-browser",),
    # Only the app-name alias: bare "relay"/"workers.dev" matched any relay mention in PRIVACY.md
    # (e.g. Oor Arivippu's family relay, 23 December 2026) and falsely described this host.
    "secretmessage-relay.universalrp2003.workers.dev": ("secret message",),
    "api.met.no": ("met norway", "api.met.no"),
    "www.gdacs.org": ("gdacs",),
    "rsmcnewdelhi.imd.gov.in": ("imd", "rsmc"),
    "sachet.ndma.gov.in": ("sachet", "ndma"),
    "tile.openstreetmap.org": ("openstreetmap",),
}

# --- curated classification ------------------------------------------------------------------

# Endpoints that can carry user content off the device. Growing this set is an owner decision,
# exactly like the undeclared-cleartext set in tools/tests/test_cleartext_posture.py.
USER_CONTENT = {
    "speech.platform.bing.com": "Shared neural speech engine: announcement text for apps using cloud speech. SMS Guard now uses local speech.",
    "cloudflare-dns.com": "SMS Guard: link hostname sent for DNS-over-HTTPS existence checks.",
    "dns.google": "SMS Guard: link hostname sent for fallback DNS-over-HTTPS existence checks.",
    "openrouter.ai": "Live Guard custom AI provider; prompt content leaves the device. Named in PRIVACY.md (Live Guard built-in AI providers).",
    "api.groq.com": "Live Guard custom AI provider; prompt content leaves the device. Named in PRIVACY.md (Live Guard built-in AI providers).",
    "api.openai.com": "Live Guard custom AI provider; prompt content leaves the device. Named in PRIVACY.md (Live Guard built-in AI providers).",
    "generativelanguage.googleapis.com": "Live Guard custom AI provider; prompt content leaves the device. Named in PRIVACY.md (Live Guard built-in AI providers).",
    "integrate.api.nvidia.com": "Live Guard custom AI provider; prompt content leaves the device. Named in PRIVACY.md (Live Guard built-in AI providers).",
    "pollinations.ai": "Live Guard custom AI provider; prompt content leaves the device.",
    "text.pollinations.ai": "Live Guard custom AI provider chat-completions endpoint; prompt content "
        "leaves the device.",
    "api.kilo.ai": "Live Guard custom AI provider gateway (api.kilo.ai/api/gateway/chat/completions); "
        "prompt content leaves the device.",
    "oai.endpoints.kepler.ai.cloud.ovh.net": "Live Guard custom AI provider OpenAI-compatible endpoint; "
        "prompt content leaves the device.",
    "api.duckduckgo.com": "Live Guard web lookup: the user's query text is sent as a URL parameter. Named in PRIVACY.md (Live Guard web lookup).",
    "html.duckduckgo.com": "Live Guard web lookup: the user's query text is sent as a URL parameter. Named in PRIVACY.md (Live Guard web lookup).",
    "secretmessage-relay.universalrp2003.workers.dev": "Secret Message / Phone to Phone test relay "
        "(wss). It cannot read MLS application messages but sees IP addresses, connection times and "
        "volume; documented in README.md and docs/secret-message-security-design.md. Named in PRIVACY.md (Secret Message).",
    "standard.relay.metered.ca": "Phone-to-Phone Wi-Fi test's shipped TURN defaults. A TURN relay is "
        "not metadata the way a STUN server is: when the peers cannot connect directly it forwards the "
        "call's own media, and it is used with a username and password. Any relay the user pastes "
        "instead of these examples cannot be inventoried from source, and no tier entry can describe them. Named in PRIVACY.md (Secret Message: optional TURN relay).",
    "safebrowsing.googleapis.com": "SMS Guard link scanner: hostnames and URLs from the user's SMS are "
        "sent to Google Safe Browsing with an API key. Disclosed in PRIVACY.md.",
    "security.cloudflare-dns.com": "SMS Guard link scanner: SMS link hostnames are resolved through "
        "Cloudflare DNS-over-HTTPS. Disclosed in PRIVACY.md.",
    "mb-api.abuse.ch": "Live Guard malware lookup sends APK SHA-256 hashes (not APK files) to "
        "MalwareBazaar. Disclosed in PRIVACY.md.",
    "www.virustotal.com": "Optional malware lookup: APK SHA-256 hash, only when the user configures a key.",
}

# Endpoints whose value is the client's own address or connection metadata.
CLIENT_IP_VISIBLE = {
    "huggingface.co": "SMS Guard revision-pinned Tamil voice downloads with size and SHA-256 checks: IP, model path and request metadata, not speech text.",
    "api.ipify.org": "Public-IP display / network tools: the requester's IP address is the answer.",
    "ipinfo.io": "Public-IP plus approximate locality lookup.",
    "ipwho.is": "Public-IP plus approximate locality lookup; Live Guard's middle IP-echo fallback "
        "after ipinfo.io and before api.ipify.org. Added in v3.23 when ipapi.co and "
        "speed.cloudflare.com/meta were dropped: both answer HTTP 403 to a plain app request, so the "
        "chain never reached a usable answer.",
    "stun.cloudflare.com": "Phone-to-Phone Wi-Fi test STUN server "
        "(ConnectionDiagram.STUN_SERVERS). A STUN binding response tells the server the device's public "
        "IP and port mapping. No call content and no credentials, but the address is the disclosure.",
    "stun.l.google.com": "The second STUN server in that same list; same disclosure as "
        "stun.cloudflare.com.",
    "speed.cloudflare.com": "Speed test: test traffic only, connection metadata by nature.",
}

# Endpoints that carry a credential or requested coordinates rather than message content.
CREDENTIAL_OR_LOCATION = {
    "api.tomorrow.io": "Tomorrow.io timeline and radar map tiles: coordinates, plus an optional "
        "personal API key held in Android Keystore.",
    "api.met.no": "MET Norway location forecast fallback: coordinates in the query.",
    "api.open-meteo.com": "Open-Meteo forecast fallback: coordinates in the query.",
    "geocoding-api.open-meteo.com": "Open-Meteo geocoding: a user-entered place or PIN string.",
    "nominatim.openstreetmap.org": "OpenStreetMap Nominatim reverse geocoding: latitude and longitude "
        "in the query. Named in PRIVACY.md (shared rain reverse geocoding).",
    "api.bigdatacloud.net": "BigDataCloud reverse geocoding: latitude and longitude in the query. "
        "Named in PRIVACY.md (shared rain reverse geocoding).",
    "api.postalpincode.in": "Public India Post PIN directory: a 6-digit PIN entered by the user.",
    "api.github.com": "Release metadata lookups; CI tokens belong to tooling, not to the apps.",
    "oor-family-relay.universalrp2003.workers.dev": "Oor Arivippu family-sharing relay (a Cloudflare "
        "Workers service): paired phones exchange encrypted town/district labels plus hashed pairing "
        "credentials and confirmation codes; GPS coordinates are never sent. The host is configured "
        "at build time (gradle property oorFamilyServiceUrl; production value in "
        "oorarivippu-release.yml), so the .kt scanner cannot see it — see BUILD_TIME_HOSTS. "
        "Named in PRIVACY.md (Oor Arivippu, family sharing).",
}

# Integrity-protected download paths: confidentiality matters least, substitution matters most.
INTEGRITY_PROTECTED_DOWNLOADS = {
    "github.com": "Signed release APKs over HTTPS; digest + size + package/version + signer pin are "
        "re-checked before installer handoff, so a later decryption of the channel does not make a "
        "substituted file valid.",
    "universalrp2003.github.io": "Update checks and the Store catalog over HTTPS; catalog entries are "
        "validated field by field and last-known-good is retained.",
}

# Hosts opened in the browser from an in-app button or shown as an official/reference page. No app
# data is appended, so nothing private leaves the app - but a wrong host here sends a user to the
# wrong company, which is what OFFICIAL_PAGE_HOSTS below checks.
USER_FACING_PAGES = {
    "app.tomorrow.io": "'Get a free Tomorrow.io key' link (SharedWeatherRuntime.TOMORROW_KEYS_URL).",
    "docs.tomorrow.io": "Tomorrow.io documentation link.",
    "www.metered.ca": "Phone-to-Phone Wi-Fi test's 'Open Relay setup page' button "
        "(DirectTurnSettingsPanel.kt:162) opens Metered's OpenRelay documentation in the browser: a "
        "handoff to a third-party site, not a request the app itself makes.",
    "weather.tomorrow.io": "Tomorrow.io weather pages referenced from weather code and docs.",
    "docs.virustotal.com": "VirusTotal setup documentation link in SMS Guard.",
    "developers.google.com": "Safe Browsing get-started documentation link in SMS Guard.",
    "www.bbc.com": "'BBC தமிழ்' button opens the browser.",
    "www.openstreetmap.org": "OpenStreetMap copyright/attribution link.",
    "www.polimernews.com": "Polimer News live-TV link in Ramesh Radio.",
    "rbi.org.in": "Reserve Bank of India, quoted inside a banking-safety awareness message body.",
    "www.indiapost.gov.in": "India Post parcel-status link quoted inside a message body.",
    "sbi.co.in": "Member of SMS Guard's known-bank domain set used for phishing comparison.",
    "shizuku.rikka.app": "Shizuku installation documentation.",
    "aistudio.google.com": "Provider documentation link shown in Live Guard AI settings.",
    "console.cloud.google.com": "Provider console link shown in Live Guard AI settings.",
    "console.groq.com": "Provider console link shown in Live Guard AI settings.",
    "platform.openai.com": "Provider console link shown in Live Guard AI settings.",
    "build.nvidia.com": "Provider console link shown in Live Guard AI settings.",
    "www.tom-orrow.io": "Live Guard's TomOrrowLink.OFFICIAL_PAGE. This is Tomorrow.io's own campaign "
        "domain, not a lookalike: the page identifies itself as 'Tom Orrow - The man who knows the "
        "weather | Tomorrow.io', carries a 'Born and raised at Tomorrow.io' link to "
        "https://www.tomorrow.io/, links the company's Facebook and LinkedIn, and the same creative "
        "runs inside the vendor's own app (package co.climacell.climacell). 'Tom Orrow' is the brand "
        "reading tomorrow.io out loud as a person's name, so the hyphen is the point. Verified "
        "2026-12-08 by fetching the live page; see official_page_hosts_proof.",
}

# Strings in production source that look like hosts but never become a request from the app.
NOT_A_REQUEST = {
    "www.w3.org": "SSML and XML namespace declarations; parsed as a URI, never fetched.",
    "creativecommons.org": "Licence deed URLs inside image credits and about text.",
    "www.apache.org": "Apache NOTICE wording in Smart File Manager's licences dialog (ToolScreens.kt); shown as text, never fetched or opened.",
    "commons.wikimedia.org": "Image source attribution strings.",
    "upload.wikimedia.org": "Attribution URLs recorded alongside reference media.",
    "thumb.wikimedia.org": "Attribution thumbnail URLs recorded alongside reference media.",
    "en.wikipedia.org": "Source attribution links for reference material.",
    "zenodo.org": "Dataset citation links in research notes.",
    "anchor.fm": "Episode attribution and feed-link text in podcast tooling.",
    "103.x.x.x": "Comment inside SMS Guard's link scanner describing a raw-IP phishing pattern.",
    "192.168.1.5": "LAN example address in Secret Message strings.",
    "sbi-pan-kyc.top": "A synthetic phishing example inside a demo message body, not a destination.",
    "oor-family-relay": "Token inside the Regexes that validate BuildConfig.FAMILY_SERVICE_URL "
        "(FamilyRepository.kt and oorarivippu/build.gradle.kts). The deployed host itself is "
        "tiered as a build-time configured endpoint — see BUILD_TIME_HOSTS.",
    "rsmcnewdelhi": "Short form of the IMD RSMC host inside a constructed URL string.",
    # v3.23 feed repair: Live Guard keeps the dead feed URLs in one named list
    # (TamilInfoStripRepo.RETIRED_FEED_URLS) so a reader can see what was removed and why instead of
    # the list silently shrinking. Naming a dead feed in a comment-grade constant is not fetching it.
    "www.dailythanthi.com": "Retired Thanthi Tamil Nadu feed URL, kept only as text in the retirement "
        "list; the feed returned 404.",
    "www.dinamani.com": "Retired Dinamani Tamil Nadu and India feed URLs, kept only as text in the "
        "retirement list; both returned 404.",
    "www.puthiyathalaimurai.com": "Retired Puthiya Thalaimurai feed URL, kept only as text in the "
        "retirement list; it returned 404.",
    "tamil.gizbot.com": "Retired Gizbot Tamil science/technology feed URL, kept only as text in the "
        "retirement list; it no longer answers.",
    "www.newindianexpress.com": "Retired New Indian Express Tamil Nadu collection URL, kept only as "
        "text in the retirement list; the .rss collection returned 404.",
    "www.cisa.gov": "Retired CISA alerts feed URL, kept only as text in the retirement list; the app "
        "request was refused with 403, and the same advisories are reachable through the security "
        "feeds that were kept.",
}

# Public-data lookups: feeds, station directories, station streams, alert bulletins.
PUBLIC_DATA = {
    "feeds.bbci.co.uk": "BBC Tamil / science RSS.",
    "tamil.news18.com": "News18 Tamil RSS, requested by Ramesh Radio's station screen. Live Guard "
        "retired its two News18 feeds in v3.23 because both stopped answering.",
    "tamil.oneindia.com": "Oneindia Tamil RSS.",
    "www.thehindu.com": "The Hindu science RSS.",
    "news.google.com": "Google News RSS.",
    "feeds.feedburner.com": "Feedburner-hosted publisher feeds (NDTV and others).",
    "indianexpress.com": "Referenced alongside the New Indian Express feed.",
    "www.gdacs.org": "GDACS disaster alerts.",
    "rsmcnewdelhi.imd.gov.in": "IMD RSMC cyclone advisories.",
    "sachet.ndma.gov.in": "NDMA Sachet alert endpoint.",
    "www.metoc.navy.mil": "Naval METOC tropical cyclone products.",
    "www.bleepingcomputer.com": "Security news feed.",
    "india.mongabay.com": "Environment news feed.",
    "www.nasa.gov": "Science news feed.",
    "at1.api.radio-browser.info": "Ramesh Radio station directory mirror.",
    "de1.api.radio-browser.info": "Ramesh Radio station directory mirror.",
    "de2.api.radio-browser.info": "Ramesh Radio station directory mirror.",
    "nl1.api.radio-browser.info": "Ramesh Radio station directory mirror.",
    "tile.openstreetmap.org": "OpenStreetMap map tiles for the radar/weather map; attribution link "
        "is shown in the same screen.",
    "sbs-ondemand.streamguys1.com": "SBS Tamil stream URL in the station seed.",
    "stream.rcast.net": "Legacy station stream URL in the station seed.",
    "www.vikatan.com": "Vikatan Tamil news feed, added in the v3.23 feed repair (live-checked 200 OK).",
    "pib.gov.in": "Press Information Bureau press-release feed in Tamil and English, used for "
        "government announcements and fraud advisories.",
    "raw.githubusercontent.com": "Live Guard's daily essential-price file, published by GitHub Actions "
        "to this repository's own orphan daily-prices branch. Static public JSON: the request carries "
        "no account, device identifier or location, and GitHub sees the device IP address and normal "
        "request metadata. Deliberately NOT in integrity_protected_downloads - the file is parsed "
        "defensively and every number in it is date-stamped, but it carries no checksum or signature, "
        "so calling it integrity-protected would be false.",
}

# The app does not fetch these; it builds a URL containing user-typed text and hands it to the
# browser. That distinction matters twice over: the search provider sees what the user typed, and
# our own TLS stack is not the thing making the connection, so a post-quantum decision in our apps
# changes nothing here.
USER_QUERY_HANDOFF = {
    "www.google.com": "Two handoffs. Animal Sounds opens image search for a species name the user "
        "picked (q=<species>, tbm=isch); System App Disabler opens web search for the app the user is "
        "investigating (udm=50&q=<query>). The query text is visible to the browser and to Google. Named in PRIVACY.md (Animal Sounds, System App Disabler).",
}

# Hosts that a user-facing "official page / website" constant may legitimately point at, by vendor.
# A constant whose host is not in the right set is a build failure with an explanation: a link we
# present as official is where a user judges whether our app is trustworthy.
OFFICIAL_PAGE_HOSTS = {
    "tomorrow.io": {"tomorrow.io", "www.tomorrow.io", "app.tomorrow.io", "api.tomorrow.io",
                    "weather.tomorrow.io", "docs.tomorrow.io", "www.tom-orrow.io"},
}
# Proof for every allowed host that is NOT the vendor's own domain or a subdomain of it.
#
# Widening OFFICIAL_PAGE_HOSTS is the wrong way to answer this gate - "never widen the vendor set to
# make a gate pass" is in the failure message for a reason. So the set is split: a host that shares
# the vendor's registrable domain needs nothing further, and a host that merely *claims* to belong to
# the vendor has to arrive with written evidence of how that was checked. The evidence is validated
# at derivation time, so an unexplained addition stops the build instead of quietly becoming policy.
OFFICIAL_PAGE_HOST_PROOF = {
    "www.tom-orrow.io": "Verified 2026-12-08 by fetching https://www.tom-orrow.io/ live: the page "
        "title is 'Tom Orrow - The man who knows the weather | Tomorrow.io', it renders a 'Born and "
        "raised at Tomorrow.io' link to https://www.tomorrow.io/, it links facebook.com/Tomorrow.io "
        "and linkedin.com/company/tomorrow-io, and the owner's screenshot shows the same Tom Orrow "
        "creative served inside the vendor's own Android app (package co.climacell.climacell). The "
        "hyphen is the brand reading 'tomorrow' as a person's name. The exact URL is also pinned by "
        "tools/tests/test_liveguard_rain_shortcut.py, so it was already a deliberate constant.",
}
# A host is allowed only in the form that was actually checked. `tom-orrow.io` without the `www.` is
# deliberately NOT in the set: it was never fetched, and an allow-list entry that reads "same as the
# other one" is exactly the kind of unverified surface this list exists to keep out.
MINIMUM_PROOF_LENGTH = 120
OFFICIAL_PAGE_CONSTANTS = [
    ("cleaner/src/main/java/com/universalrp/cleansweep/ui/TomOrrowLink.kt", "OFFICIAL_PAGE", "tomorrow.io"),
]
# Recorded, deliberately-allowed exceptions: a host we have NOT verified and therefore do not want to
# put in the allow-list. It stays empty by design - an entry here is an open risk, not a workaround.
# The host that used to sit here (www.tom-orrow.io) turned out to be the vendor's own campaign domain,
# so it moved into OFFICIAL_PAGE_HOSTS with proof instead of remaining an apology.
OFFICIAL_PAGE_KNOWN_EXCEPTIONS: dict[tuple[str, str], str] = {}

# (json key, table) in report order. A host belongs to exactly one tier; the derivation refuses to
# run if two tiers claim the same one, because the whole point of the tiers is the decision they drive.
TIERS = [
    ("user_content_endpoints", USER_CONTENT),
    ("credential_or_location_endpoints", CREDENTIAL_OR_LOCATION),
    ("client_ip_visible_endpoints", CLIENT_IP_VISIBLE),
    ("integrity_protected_downloads", INTEGRITY_PROTECTED_DOWNLOADS),
    ("user_facing_pages", USER_FACING_PAGES),
    ("user_query_handoff_to_browser", USER_QUERY_HANDOFF),
    ("public_data_endpoints", PUBLIC_DATA),
    ("not_a_request_strings", NOT_A_REQUEST),
]

# Hosts that are real app endpoints but whose literal hostname never appears in a scanned .kt
# file because it is supplied at build time. Each host is tiered normally; the stale-entry check
# below exempts it only while every evidence needle still matches in the named in-tree files, so
# the exemption itself fails closed if the configuration moves or disappears.
BUILD_TIME_HOSTS = {
    "oor-family-relay.universalrp2003.workers.dev": (
        (".github/workflows/oorarivippu-release.yml", "oor-family-relay.universalrp2003.workers.dev"),
        ("oorarivippu/build.gradle.kts", "oor-family-relay"),
    ),
}


def is_vendor_domain(host: str, vendor: str) -> bool:
    """True for the vendor's own registrable domain or any subdomain of it."""
    return host == vendor or host.endswith("." + vendor)


def hosts_needing_proof(hosts_by_vendor: dict[str, set[str]]) -> dict[str, str]:
    """Allowed hosts that are NOT the vendor's own domain: `{host: vendor}`.

    These are the only entries the allow-list can hide behind, so they are the only ones that have to
    carry evidence. A host like `www.tomorrow.io` needs no proof - it is the vendor's domain by name.
    """
    return {host: vendor
            for vendor, hosts in hosts_by_vendor.items() for host in sorted(hosts)
            if not is_vendor_domain(host, vendor)}


def proof_problems(hosts_by_vendor: dict[str, set[str]], proofs: dict[str, str]) -> list[str]:
    """Every way the allow-list has outgrown the evidence recorded for it.

    The rule cuts both ways: an unproved extra host is a security hole waiting to be called a vendor
    host, and an orphan proof describes a host nobody is allowed to link to any more.
    """
    needed = hosts_needing_proof(hosts_by_vendor)
    problems = []
    for host, vendor in sorted(needed.items()):
        proof = proofs.get(host, "")
        if not proof:
            problems.append(f"{host} (vendor {vendor}) is allowed without any proof; a host that is "
                            "not the vendor's own domain has to say how ownership was checked, or it "
                            "belongs in OFFICIAL_PAGE_KNOWN_EXCEPTIONS as an open risk instead")
        elif len(proof) < MINIMUM_PROOF_LENGTH:
            problems.append(f"{host}: proof is {len(proof)} characters, below the {MINIMUM_PROOF_LENGTH} "
                            "needed to be checkable later")
        elif not any(word in proof.lower() for word in ("verified", "fetched", "checked")):
            problems.append(f"{host}: proof does not state what was verified, fetched or checked")
    for host in sorted(set(proofs) - set(needed)):
        problems.append(f"proof recorded for {host}, which is not an unproved extra host in the "
                        "allow-list; delete the stale proof or explain the host")
    return problems


def production_sources() -> list[pathlib.Path]:
    """Every non-generated Kotlin file in a module, plus the build scripts and native sources.

    Test sources are excluded from endpoint derivation on purpose: a test fixture host is not a
    promise to a user. Generated and archived trees are excluded, and `shared/` counts because every
    app compiles it. The build-logic included build is tooling, not shipped app code, so it is
    excluded too.
    """
    out: list[pathlib.Path] = []
    for path in sorted(ROOT.rglob("*.kt")):
        rel = path.relative_to(ROOT).as_posix()
        if "/build/" in f"/{rel}" or rel.startswith("docs/") or rel.startswith("build-logic/"):
            continue
        if "/src/test/" in f"/{rel}" or "/src/androidTest/" in f"/{rel}" or "/androidTest/" in f"/{rel}":
            continue
        out.append(path)
    return out


def module_dirs() -> dict[str, str]:
    text = (ROOT / "settings.gradle.kts").read_text(encoding="utf-8")
    modules = {m: m.strip(":") for m in INCLUDE.findall(text)}
    for name, directory in PROJECT_DIR.findall(text):
        modules[name] = directory
    return modules


def count_pattern(files: list[pathlib.Path], pattern: str) -> tuple[int, list[str]]:
    rx = re.compile(pattern)
    total = 0
    hits: list[str] = []
    for path in files:
        text = path.read_text(encoding="utf-8", errors="replace")
        found = rx.findall(text)
        if found:
            total += len(found)
            hits.append(path.relative_to(ROOT).as_posix())
    return total, sorted(hits)


def derive_endpoints(files: list[pathlib.Path]) -> dict[str, int]:
    hosts: dict[str, int] = {}
    for path in files:
        text = path.read_text(encoding="utf-8", errors="replace")
        for host in list(URL_HOST.findall(text)) + list(ICE_HOST.findall(text)):
            if "{" in host or "example" in host or "evil.test" in host or host.endswith(".invalid"):
                continue
            host = host.lower().rstrip(".")
            if host in {"www"}:
                continue
            hosts[host] = hosts.get(host, 0) + 1
    return dict(sorted(hosts.items()))


def evaluate(facts: dict) -> dict:
    """The invariants this repository wants kept, computed from the derived facts.

    Pure, so `--check` can recompute them and the committed document can be proven self-consistent.
    A check that turns false here is a build failure in
    tools/tests/test_crypto_posture_inventory.py, which is the point: the claim stops being true
    the day the code changes unless somebody changes it on purpose.
    """
    controls = facts["tls_control_keywords"]
    stacks = facts["http_stacks"]
    endpoints = facts["endpoints"]
    official = facts["official_page_checks"]
    return {
        "no_tls_control_vocabulary_in_production_kotlin": all(
            controls[key]["occurrences"] == 0 for key in
            ("SSLContext", "ConnectionSpec", "namedGroups", "setNamedGroups", "Conscrypt",
             "ProviderInstaller", "X509TrustManager", "HostnameVerifier", "TLSv1.2", "TLSv1.3")
        ),
        # The files left out of the check above must exist and must stay a server: a stale entry
        # or a client-side use would otherwise hide TLS control code from the check.
        "inbound_tls_server_files_exist_and_only_answer": (
            not facts["inbound_tls_server"]["missing_files"]
            and all(count == 0 for count in facts["inbound_tls_server"]["client_signs"].values())
        ),
        "no_conscrypt_dependency": not facts["conscrypt_versions"],
        # The version set is the rule; which modules use it is a fact the document pins, so a new
        # module joining OkHttp 4.12.0 is a documentation change, not a gate failure.
        "okhttp_single_known_pin": set(facts["okhttp_versions"]) == {"4.12.0"},
        "every_module_declares_minSdk": sum(len(v) for v in facts["min_sdk_values"].values())
        == facts["module_count"],
        "minSdk_floor_is_26": min(int(k) for k in facts["min_sdk_values"]) == 26,
        "mls_stays_classical_x25519_ed25519": all(
            v["present"] for v in facts["public_key_markers"].values()
        ),
        "endpoints_are_all_classified": set(endpoints) <= known_hosts(),
        # Deliberately NOT a "PRIVACY.md is complete" claim: the gap itself is stored in facts, so
        # the gate proves the list has not changed, and a new sensitive host that is not named in
        # PRIVACY.md lengthens the list and fails until it is either disclosed or explained.
        "sensitive_privacy_gap_is_recorded": isinstance(facts["sensitive_privacy_gap_hosts"], list),
        "official_page_constants_point_at_vendor_hosts": all(
            page["vendor_host_ok"] or page["recorded_exception"] for page in official
        ),
        "no_unrecorded_official_page_exception": sum(
            1 for page in official if not page["vendor_host_ok"]
        ) <= len(OFFICIAL_PAGE_KNOWN_EXCEPTIONS),
        # The rule that makes widening the allow-list an act of evidence rather than of convenience:
        # every allowed host that is not the vendor's own domain must say how ownership was established.
        "official_page_allow_list_is_fully_proved": not proof_problems(
            {vendor: set(hosts) for vendor, hosts in facts["official_page_allowed_hosts"].items()},
            facts["official_page_host_proofs"],
        ),
    }


def known_hosts() -> set[str]:
    return set().union(*(dict(m) for _, m in TIERS))


def derive() -> dict:
    files = production_sources()
    modules = module_dirs()
    android_modules = {
        name: directory for name, directory in modules.items()
        if name not in NON_ANDROID_MODULES
    }

    min_sdk: dict[str, list[str]] = {}
    for name, directory in sorted(android_modules.items()):
        build = ROOT / directory / "build.gradle.kts"
        if not build.exists():
            raise SystemExit(f"FAIL CLOSED: module {name} has no build.gradle.kts at {directory}")
        text = build.read_text(encoding="utf-8")
        match = MIN_SDK.search(text)
        if match:
            value = match.group(1)
        elif "libs.plugins.rp.application" in text or "libs.plugins.rp.library" in text:
            # Migrated to a build-logic convention plugin: the minSdk
            # default lives in the matching plugin source, fail closed if absent.
            source = (LIBRARY_PLUGIN_SOURCE if "libs.plugins.rp.library" in text
                      else CONVENTION_PLUGIN_SOURCE)
            if not source.exists():
                raise SystemExit(
                    f"FAIL CLOSED: module {name} uses the convention plugin but its "
                    f"source is missing at {source}")
            plugin_match = MIN_SDK.search(source.read_text(encoding="utf-8"))
            if not plugin_match:
                raise SystemExit("FAIL CLOSED: convention plugin declares no minSdk default")
            value = plugin_match.group(1)
        else:
            raise SystemExit(f"FAIL CLOSED: module {name} declares no minSdk")
        min_sdk.setdefault(value, []).append(name)

    pins: dict[str, list[str]] = {}
    conscrypt_pins: dict[str, list[str]] = {}
    catalog_pins = catalog_library_versions()
    for name, directory in sorted(modules.items()):
        build = ROOT / directory / "build.gradle.kts"
        text = build.read_text(encoding="utf-8")
        okhttp_versions = set(OKHTTP.findall(text))
        if re.search(r"\blibs\.okhttp\b", text):
            version = catalog_pins.get("com.squareup.okhttp3:okhttp")
            if not version:
                raise SystemExit(
                    "FAIL CLOSED: a module references libs.okhttp but the version catalog "
                    "does not resolve com.squareup.okhttp3:okhttp to a version")
            okhttp_versions.add(version)
        for version in sorted(okhttp_versions):
            pins.setdefault(version, []).append(name)
        conscrypt_versions = set(CONSCRYPT.findall(text))
        if re.search(r"\blibs\.(org\.)?conscrypt\b", text):
            version = catalog_pins.get("org.conscrypt:conscrypt")
            if not version:
                raise SystemExit(
                    "FAIL CLOSED: a module references a conscrypt catalog accessor but the "
                    "version catalog does not resolve org.conscrypt:conscrypt to a version")
            conscrypt_versions.add(version)
        for version in sorted(conscrypt_versions):
            conscrypt_pins.setdefault(version, []).append(name)

    stacks = {key: list(count_pattern(files, pattern)) for key, pattern in HTTP_STACKS.items()}
    inbound_paths = [ROOT / rel for rel in INBOUND_TLS_SERVER_FILES]
    outgoing = [path for path in files if path.relative_to(ROOT).as_posix() not in INBOUND_TLS_SERVER_FILES]
    controls = {key: list(count_pattern(outgoing, pattern)) for key, pattern in TLS_CONTROLS.items()}
    inbound_present = [path for path in inbound_paths if path in files]
    inbound_tls = {
        "what": "Smart File Manager answers a browser's https request on the local Wi-Fi with the "
                "phone's own self-signed certificate. Server side only; no outgoing connection.",
        "listed_files": list(INBOUND_TLS_SERVER_FILES),
        "missing_files": sorted(set(INBOUND_TLS_SERVER_FILES)
                                - {path.relative_to(ROOT).as_posix() for path in inbound_present}),
        "keywords": {key: count_pattern(inbound_present, pattern)[0] for key, pattern in TLS_CONTROLS.items()},
        "client_signs": {key: count_pattern(inbound_present, pattern)[0]
                         for key, pattern in INBOUND_TLS_CLIENT_SIGNS.items()},
    }
    endpoints = derive_endpoints(files)

    known = known_hosts()  # one place: adding a tier to TIERS is enough
    for name, tier_map in TIERS:
        overlap = sorted(set(tier_map) & (known - set(tier_map)))
        if overlap:
            raise SystemExit(
                f"FAIL CLOSED: {name} claims hosts that another tier already owns: " + ", ".join(overlap)
                + "\nOne host must have exactly one classification."
            )
    seen: dict[str, str] = {}
    for tier_name, tier_map in TIERS:
        for host in tier_map:
            if host in seen:
                raise SystemExit(
                    f"FAIL CLOSED: {host} is classified in both '{seen[host]}' and '{tier_name}'. "
                    "One host, one tier: the tier is what tells a reader which decision applies."
                )
            seen[host] = tier_name
    unclassified = sorted(set(endpoints) - known)
    if unclassified:
        raise SystemExit(
            "FAIL CLOSED: network endpoints with no classification; add each to a tier in "
            "tools/crypto_posture_inventory.py: " + ", ".join(unclassified)
            + "\nAdd the host to the right tier deliberately; an unlisted endpoint is never a warning."
        )
    # A curated host that no longer appears anywhere in production source means this inventory has
    # started describing an older repository. Refuse to carry the dead entry silently.
    stale = sorted(host for host in known if host not in endpoints and host not in BUILD_TIME_HOSTS)
    if stale:
        raise SystemExit(
            "FAIL CLOSED: curated endpoints that production source no longer contains: "
            + ", ".join(stale)
            + "\nDelete them deliberately; a tier entry with zero mentions is a description of the past."
        )
    for host, evidence in BUILD_TIME_HOSTS.items():
        for rel, needle in evidence:
            if needle not in (ROOT / rel).read_text(encoding="utf-8"):
                raise SystemExit(
                    f"FAIL CLOSED: build-time host {host} evidence missing: {needle!r} not in {rel}. "
                    "The tier entry above describes a host this tree no longer configures."
                )

    official_pages = []
    for rel, constant, vendor in OFFICIAL_PAGE_CONSTANTS:
        text = (ROOT / rel).read_text(encoding="utf-8")
        match = re.search(rf'{constant}\s*=\s*"([^"]+)"', text)
        if not match:
            raise SystemExit(f"FAIL CLOSED: {constant} not found in {rel}")
        host = URL_HOST.match(match.group(1))
        host = host.group(1).lower() if host else ""
        allowed = OFFICIAL_PAGE_HOSTS[vendor]
        exception = OFFICIAL_PAGE_KNOWN_EXCEPTIONS.get((rel, constant))
        if host not in allowed and not exception:
            raise SystemExit(
                f"FAIL CLOSED: {rel} presents {match.group(1)} to users as the official {vendor} page, "
                f"but the host is not one of the vendor hosts {sorted(allowed)}. Fix the constant, or "
                "record why this host is correct in OFFICIAL_PAGE_KNOWN_EXCEPTIONS and raise it as an "
                "owner decision. If checking proves the host really is the vendor's, it belongs in "
                "OFFICIAL_PAGE_HOSTS *with* an entry in OFFICIAL_PAGE_HOST_PROOF saying how that was "
                "established - never widen the vendor set to make a gate pass."
            )
        official_pages.append({
            "file": rel, "constant": constant, "url": match.group(1), "host": host,
            "vendor": vendor, "vendor_host_ok": host in allowed,
            "is_vendor_domain": is_vendor_domain(host, vendor),
            "proof": OFFICIAL_PAGE_HOST_PROOF.get(host),
            "recorded_exception": exception,
        })

    privacy = (ROOT / "PRIVACY.md").read_text(encoding="utf-8").lower()
    privacy_named = sorted(host for host in endpoints if host in privacy)
    privacy_unnamed = sorted(set(endpoints) - set(privacy_named))
    sensitive = set(USER_CONTENT) | set(CREDENTIAL_OR_LOCATION) | set(USER_QUERY_HANDOFF)

    def disclosed(host: str) -> bool:
        if host in privacy:
            return True
        return any(alias in privacy for alias in DISCLOSURE_ALIASES.get(host, ()))

    privacy_gap = sorted(host for host in sensitive
                         if (host in endpoints or host in BUILD_TIME_HOSTS) and not disclosed(host))
    described_by_alias = sorted(
        host for host in sensitive
        if (host in endpoints or host in BUILD_TIME_HOSTS) and host not in privacy and disclosed(host))

    public_key = {}
    for label, (rel, needle) in PUBLIC_KEY_MARKERS.items():
        path = ROOT / rel
        public_key[label] = {
            "file": rel,
            "needle": needle,
            "present": path.exists() and needle in path.read_text(encoding="utf-8", errors="replace"),
        }

    return {
        "schema": SCHEMA,
        "kotlin_files_scanned": len(files),
        "module_count": len(android_modules),
        "min_sdk_values": {k: sorted(v) for k, v in sorted(min_sdk.items(), key=lambda kv: int(kv[0]))},
        "okhttp_versions": {k: sorted(v) for k, v in pins.items()},
        "okhttp_modules": sorted({m for group in pins.values() for m in group}),
        "conscrypt_versions": {k: sorted(v) for k, v in conscrypt_pins.items()},
        "http_stacks": {k: {"occurrences": v[0], "files": v[1]} for k, v in stacks.items()},
        "tls_control_keywords": {k: {"occurrences": v[0], "files": v[1]} for k, v in controls.items()},
        "inbound_tls_server": inbound_tls,
        "endpoints": endpoints,
        "endpoint_count": len(endpoints),
        "public_key_markers": public_key,
        "official_page_checks": official_pages,
        "official_page_allowed_hosts": {vendor: sorted(hosts) for vendor, hosts in OFFICIAL_PAGE_HOSTS.items()},
        "official_page_host_proofs": dict(sorted(OFFICIAL_PAGE_HOST_PROOF.items())),
        "privacy_md_names_host": len(privacy_named),
        "endpoints_not_named_in_privacy_md": privacy_unnamed,
        "sensitive_privacy_gap_hosts": privacy_gap,
        "sensitive_hosts_described_without_hostname": described_by_alias,
        "privacy_md_total_hosts": len(endpoints),
    }


def source_commit() -> str:
    try:
        return subprocess.run(
            ["git", "-C", str(ROOT), "rev-parse", "--short", "HEAD"],
            capture_output=True, text=True, check=True,
        ).stdout.strip()
    except Exception:
        return "unknown"


def load_committed() -> dict:
    if not INVENTORY.exists():
        raise SystemExit(f"FAIL CLOSED: {INVENTORY.relative_to(ROOT)} is missing")
    return json.loads(INVENTORY.read_text(encoding="utf-8"))


def diff_committed(fresh: dict, committed: dict) -> list[str]:
    """Field-by-field comparison of the derived block, so a stale document says what went stale."""
    problems: list[str] = []
    stored = committed.get("facts")
    if not isinstance(stored, dict):
        return ["committed document has no 'facts' object; run --write"]
    for key, value in fresh.items():
        if key == "schema":
            continue
        if stored.get(key) != value:
            problems.append(f"{key}: committed {json.dumps(stored.get(key), sort_keys=True)[:200]} != derived {json.dumps(value, sort_keys=True)[:200]}")
    for key in stored:
        if key not in fresh:
            problems.append(f"{key}: present in the committed document but no longer derived; delete it deliberately")
    return problems


def render(fresh: dict) -> str:
    def tier(names: dict[str, str]) -> dict:
        return {host: {"mentions": fresh["endpoints"].get(host, 0), "why": why} for host, why in sorted(names.items())}

    endpoints = fresh["endpoints"]
    unnamed = fresh["endpoints_not_named_in_privacy_md"]
    open_issues = []
    if fresh["sensitive_privacy_gap_hosts"]:
        open_issues.append({
            "id": "sensitive-hosts-not-named-in-privacy-md",
            "hosts": fresh["sensitive_privacy_gap_hosts"],
            "what": f"{len(fresh['sensitive_privacy_gap_hosts'])} sensitive-tier endpoints are not "
                "named by hostname in PRIVACY.md. The document may describe them as a category; "
                "this issue only says the hostname is absent.",
            "owner_decision": "Decide per host whether naming it helps the reader. Shrinking this "
                "list is always allowed.",
        })
    document = {
        "_comment": "Machine-derived cryptographic posture inventory. Regenerate with "
                    "python3 tools/crypto_posture_inventory.py --write; "
                    "tools/tests/test_crypto_posture_inventory.py fails CI if this file and the "
                    "source disagree. Facts come from the tree; only the classification tiers below "
                    "are human judgements.",
        "schema": SCHEMA,
        "derived_at_commit": source_commit(),
        "purpose": "Action item 1 of the 2 Dec 2026 ONCD/NSA/CISA guidance, applied to this repository.",
        "context": "docs/investigations/2026-12-08-ai-news-screening.md",
        "read_this_first": [
            "This is an inventory, not a security clearance. Nothing here has been pen-tested.",
            "Mentions are counts of literal occurrences in non-generated production Kotlin files, not "
            "per-request counts; a host in a documentation string is listed and labelled.",
            "Derived numbers are reproduced by tools/crypto_posture_inventory.py; the tiers are curated.",
        ],
        "headline_findings": [
            "No module depends on Conscrypt, so every HTTPS request uses the platform TLS stack, which "
            "does not offer a post-quantum key exchange to apps today.",
            "No file that makes an outgoing connection mentions SSLContext, ConnectionSpec, namedGroups, "
            "or an X509TrustManager, so there is no code path that could choose a post-quantum group for "
            "outgoing traffic even if a dependency were added.",
            f"One inbound exception, recorded under facts.inbound_tls_server: "
            f"{len(fresh['inbound_tls_server']['listed_files'])} Smart File Manager files answer a "
            "browser's https request on the local Wi-Fi with the phone's own self-signed certificate "
            "(new key at every start, memory only, TLS 1.2/1.3 from the platform stack). The browser "
            "cannot verify that certificate, so this keeps a passive listener out and nothing more; it "
            "is not an outgoing connection and chooses no key-exchange group.",
            "The minSdk floor is 26: Android 8.0/8.1 devices receive no Mainline module updates, so their "
            "platform TLS can never gain post-quantum key exchange by an OS update.",
            "The only MLS ciphersuite in the tree is X25519 + Ed25519 based, i.e. the 256-bit curve family "
            "that the December 2026 statements pointed at without naming.",
            "Long-lived data leaves the device on two paths: cloud HD voice text, and Secret Message / "
            "Phone to Phone sessions. Release downloads are already integrity-bound by digest and signer.",
            f"Every HTTPS or WebSocket destination in production Kotlin is one of "
            f"{fresh['endpoint_count']} distinct hosts, all classified in the tiers below; "
            f"{fresh['privacy_md_names_host']} of them are named in PRIVACY.md by hostname.",
            f"One exception to the TLS finding: {fresh['http_stacks']['WebView']['occurrences']} "
            "WebView references exist. WebView follows the Chromium stack, which has offered "
            "X25519MLKEM768 since Chrome 131, so a page opened in a WebView may already negotiate a "
            "hybrid key exchange while the app's own OkHttp and HttpURLConnection traffic does not. "
            "That asymmetry is why the inventory is derived rather than summarised.",
        ],
        "facts": fresh,
        "checks": evaluate(fresh),
        "tiers": {key: tier(mapping) for key, mapping in TIERS},
        "resolved_issues": [
            {
                "id": "official-page-hyphenated-host",
                "where": "cleaner/src/main/java/com/universalrp/cleansweep/ui/TomOrrowLink.kt",
                "raised": "2026-12-08 by this gate",
                "resolved": "2026-12-08, same day, by checking the live site",
                "conclusion": "www.tom-orrow.io is Tomorrow.io's own campaign domain, not a lookalike "
                    "and not a squatted one. Allowed now with proof, with no recorded exception.",
                "corrects": "The first version of this finding called it 'a hyphenated lookalike of the "
                    "vendor domain' and said no test covered the constant's host. Both were wrong: the "
                    "page identifies itself as Tomorrow.io and links back to it, and "
                    "tools/tests/test_liveguard_rain_shortcut.py has asserted this exact URL all along.",
                "evidence": [
                    "https://www.tom-orrow.io/ title: 'Tom Orrow - The man who knows the weather | "
                    "Tomorrow.io'",
                    "footer 'Born and raised at Tomorrow.io' links to https://www.tomorrow.io/",
                    "page links facebook.com/Tomorrow.io and linkedin.com/company/tomorrow-io",
                    "owner's phone screenshot: the same Tom Orrow creative inside the vendor's app, "
                    "package co.climacell.climacell",
                    "tools/tests/test_liveguard_rain_shortcut.py pins the literal URL",
                ],
                "what_it_taught": "The gate did its job - an unverified host in a user-facing link "
                    "stopped being invisible. What was wrong was the conclusion drawn before checking. "
                    "So the allow-list now refuses to accept a non-vendor domain without recorded "
                    "evidence, which turns this class of finding into a rule instead of an opinion.",
            },
            {
                "id": "sensitive-hosts-not-named-in-privacy-md",
                "raised": "2026-12-08 by this gate (docs/investigations/2026-12-08-ai-news-screening.md)",
                "resolved": "2026-12-23: all twelve hosts named in PRIVACY.md; the gap list is empty",
                "conclusion": "api.bigdatacloud.net, api.duckduckgo.com, api.groq.com, api.openai.com, "
                    "generativelanguage.googleapis.com, html.duckduckgo.com, integrate.api.nvidia.com, "
                    "nominatim.openstreetmap.org, openrouter.ai, "
                    "secretmessage-relay.universalrp2003.workers.dev, standard.relay.metered.ca and "
                    "www.google.com are now named in PRIVACY.md where their data flows are described: "
                    "Live Guard (built-in AI providers, DuckDuckGo lookups, shared rain reverse "
                    "geocoding), Secret Message (relay, STUN, optional TURN), Animal Sounds and "
                    "System App Disabler (browser search handoffs). Descriptions already present as "
                    "categories were kept; only the naming was added.",
                "evidence": [
                    "PRIVACY.md: Live Guard Optional AI bullet names the five built-in provider hosts",
                    "cleaner/src/main/java/com/universalrp/cleansweep/ai/AiConfig.kt (GEMINI/NVIDIA/OPENROUTER/GROQ/OPENAI presets, user-supplied keys)",
                    "cleaner/src/main/java/com/universalrp/cleansweep/ai/WebLookup.kt (api.duckduckgo.com instant answers, html.duckduckgo.com search)",
                    "shared/src/main/java/com/universalrp/weather/WeatherPlaceResolver.kt (Nominatim layer 2, BigDataCloud layer 3 reverse geocoding)",
                    "secretmessage/relay/README.md (what the relay can and cannot see; stores nothing)",
                    "secretmessage/wifi-test RelayLink.kt RELAY_URL; DirectTurnConfig.kt (Metered Open Relay hosts only, credentials encrypted at rest); ConnectionDiagram.kt STUN_SERVERS",
                    "animalvoice MainActivity image-search confirmation dialog; appdisabler MainActivity web-search buttons (www.google.com)",
                ],
            },
            {
                "id": "tls-key-exchange-posture",
                "raised": "2026-12-08 (docs/investigations/2026-12-08-ai-news-screening.md, item 3)",
                "resolved": "2026-12-23: classical-only posture, stated in SECURITY.md",
                "conclusion": "Owner decision: state the classical posture honestly rather than bundle "
                    "conscrypt-android or wait indefinitely. SECURITY.md (Transport encryption) records "
                    "that all app traffic uses the Android platform TLS stack with no bundled Conscrypt "
                    "and no TLS-control code, that key exchange is therefore classical today (the "
                    "platform X25519MLKEM768 default is still behind the unreleased "
                    "tlsPqcDefaultNamedGroups flag, and minSdk 26 means Android 8.0/8.1 devices never "
                    "receive Mainline updates), that WebView traffic may differ per connection, and the "
                    "revisit triggers. The separate measurement item (the TLS key-exchange measurement harness on a "
                    "normal network; device-side negotiated-group capture) remains open and is not "
                    "claimed by this decision.",
                "evidence": [
                    "SECURITY.md: Transport encryption section (23 December 2026)",
                    "This inventory's facts and checks: single OkHttp 4.12.0 pin, no Conscrypt dependency, TLS-control vocabulary absent from production Kotlin",
                    "docs/investigations/2026-12-08-ai-news-screening.md (platform state and traps; item 3 options a/b/c with costs)",
                    "the TLS measurement probe in the agent sandbox: environment_incapable by design (OpenSSL 3.0.20, intercepting egress), usable_as_posture false",
                ],
            },
            {
                "id": "secret-message-pq-suite-posture",
                "raised": "2026-12-08 screening follow-up; gate versions in docs/next-update-backlog.md",
                "resolved": "2026-12-23: keep classical suite, revisit on RFC-named PQ features",
                "conclusion": "Owner decision: keep the classical X25519 MLS suite and revisit enablement "
                    "once the upstream post-quantum suites drop their draft feature names. The documented "
                    "version gate cleared in December 2026 (libcrux-kem 0.0.12, hpke-rs 0.8.3, OpenMLS "
                    "0.10.0), but OpenMLS exposes PQ ciphersuites only behind "
                    "draft-ietf-mls-pq-ciphersuites and hpke-rs behind draft-ietf-hpke-pq, so enabling "
                    "today would pin draft APIs. The tree still pins OpenMLS =0.9.0 (rust-crypto "
                    "provider); the never-patch-crypto-dependencies-locally rule stands.",
                "evidence": [
                    "crates.io API, 23 December 2026: libcrux-kem 0.0.12 (2026-12-09), hpke-rs 0.8.3 (2026-12-17), openmls 0.10.0 (2026-12-22)",
                    "secretmessage/native/Cargo.toml: openmls =0.9.0, openmls_rust_crypto =0.6.0 (classical suite in use)",
                    "docs/next-update-backlog.md: Secret Message post-quantum suites item (owner decision recorded 23 December 2026)",
                ],
            },
            {
                "id": "release-signing-key-agility",
                "raised": "2026-12-23 by this gate (the inventory's only decisions_open item)",
                "resolved": "2026-12-24: owner decision — record & defer with triggers; "
                    "see docs/signing-key-agility-decision.md",
                "conclusion": "Both release identities (main 7366d76d..., Secret Message "
                    "58e370...bc04f08) stay in place and every pinned fingerprint is unchanged. No "
                    "classical-to-classical rotation: final NIST IR 8547 (27 October 2026) deprecates "
                    "RSA/ECDSA/EdDSA after 2030 at every key size and disallows after 2035, so a "
                    "stronger classical key buys nothing against those dates, and verifying existing "
                    "signatures is legacy use. The migration vehicle is Android 17's v3.2 hybrid "
                    "ML-DSA signing with lineage (needs build-tools 37+ and JDK 24; CI is on JDK 17 "
                    "and build-tools 36 today), reopened by the 2029 checkpoint, NIST's revised "
                    "timeline, toolchain readiness, or Android 17 device share; Secret Message "
                    "migrates on its own schedule. Key material remains out of the tree by design; "
                    "the algorithms were confirmed on 24 December 2026 from the public certificates "
                    "of the published APKs (owner-measured on-device): main RSA-3072 and Secret "
                    "Message RSA-4096, both SHA256withRSAEncryption, fingerprints matching the pins "
                    "exactly. Both exceed 112-bit classical strength, and under final IR 8547 "
                    "neither changes the deferral.",
                "evidence": [
                    "docs/signing-key-agility-decision.md (decision record, 24 December 2026)",
                    "docs/signing-key-exposure-2026-10-28.md and docs/fresh-install-signing-migration.md "
                    "(October 2026 rotation precedent, PR #57)",
                    "SECURITY.md: Deliberate trade-offs in release signing; Secret Message's signing key "
                    "is committed to the repository",
                    "NIST IR 8547 final, 27 October 2026: classical signatures deprecated after 2030, "
                    "disallowed after 2035, all key sizes; verification of existing signatures is legacy use",
                    "Android Open Source Project: APK signature scheme v3.2 — Android 17 hybrid "
                    "classical + ML-DSA-65/87 with implicit lineage rotation",
                    "CI workflows at decision time: java-version 17, build-tools 36.0.0 (hybrid "
                    "toolchain not yet adopted)",
                    "Owner-measured 24 December 2026 from published APK certificates (on-device, "
                    "Termux/OpenSSL): System-App-Disabler-v0.5.6.apk = RSA-3072 "
                    "SHA256withRSAEncryption fingerprint 7366d76d...947d; Secret-Message-v1.3.0.apk "
                    "= RSA-4096 SHA256withRSAEncryption fingerprint 58e370...bc04f08 — both matching "
                    "the repository pins",
                ],
            },
        ],
        "open_issues": open_issues,
        "decisions_open": [],
    }
    return json.dumps(document, indent=2, ensure_ascii=False) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="fail if the committed inventory is stale")
    parser.add_argument("--write", action="store_true", help="rewrite the committed inventory from source")
    parser.add_argument("--print", action="store_true", dest="print_only", help="print derived facts")
    args = parser.parse_args()

    fresh = derive()
    if args.print_only:
        print(json.dumps(fresh, indent=2, sort_keys=True))
        return 0
    if args.write:
        INVENTORY.write_text(render(fresh), encoding="utf-8")
        print(f"wrote {INVENTORY.relative_to(ROOT)} from {fresh['kotlin_files_scanned']} Kotlin files "
              f"in {fresh['module_count']} modules at commit {source_commit()}")
        return 0
    if args.check:
        problems = diff_committed(fresh, load_committed())
        if problems:
            print("crypto posture inventory is stale:", file=sys.stderr)
            for problem in problems:
                print(f"  - {problem}", file=sys.stderr)
            print("\nIf the source change was deliberate, run: python3 tools/crypto_posture_inventory.py --write",
                  file=sys.stderr)
            return 1
        print(f"crypto posture inventory matches the source ({fresh['kotlin_files_scanned']} files, "
              f"{len(fresh['endpoints'])} endpoints)")
        return 0
    parser.print_help()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
