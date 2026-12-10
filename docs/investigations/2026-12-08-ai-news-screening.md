# Screening: "HUGE AI NEWS" (AI Search, 6 Dec 2026) — what is real, what is usable, what to ignore

Owner supplied the video <https://youtu.be/QuMcMALeG8I> with 32 chapter items and asked what is useful
for this repository. Written 8 December 2026 on branch `arena/5b116b6e-rp-android-apps` from base
`f347088`. Nothing here changes app code, versions, or any published artefact.

**Method.** Every item was taken from the video's own chapter list and description links, then checked
against a primary source or at least one independent secondary source. `verified` = confirmed from a
first-party page, repository, or model card read this session. `secondary` = only independent press or
blog accounts. `unverified` = the video's claim alone. Claims are labelled with their evidence state, and
the "do not ship / do not publish" verdicts are recommendations for the owner, not decisions already made.

**Headline result.** The video's biggest claim — "RSA encryption cracked" — is **not supported**, and the
true story underneath it *does* matter to this repository. Four of the 32 items are worth real work; two of
those are things to test rather than build on; the rest are irrelevant to offline Tamil utilities. The
screening also surfaced one structural gap that is ours, not theirs: no app in this repository can currently
choose a post-quantum TLS key exchange, and the oldest devices we support can never get one from the OS.

---

## 1. Post-quantum cryptography (10:54) — the real story, and the part that is about us

### What the video said versus what happened

The video's description says "RSA encryption cracked". That is not what the record shows. The timeline,
from sources that disagree with the video and agree with each other:

| Date (2026) | What is actually on the record | Evidence state |
|---|---|---|
| 19 Sep | Largest RSA number ever factored **in public** is RSA-**896** (Anthropic's Stephen Weis, CADO-NFS ported to GPUs, up to 2,048 GPUs, ~30 GPU-years). The author states it did **not** meaningfully improve the sieve and does not affect deployed RSA-2048. | verified (repeated by several independent write-ups) |
| 29 Nov | Rumour spreads that a frontier lab broke RSA-2048. Musk replies "I've heard this from a few people." No paper, no code, no factors, no named claimant. | verified |
| 30 Nov | Anthropic publishes **four theoretical lattice-cryptography papers** — about the mathematics under ML-KEM/ML-DSA, the post-quantum standards, **not** about RSA. Its own words: "For real-world key sizes, the method is still dramatically slower than the methods that already exist." | verified |
| 2 Dec | Joint statement by the White House ONCD + NSA + CISA: American "SI" (frontier AI) companies "disclosed discoveries that impact the security of **some** cryptography currently in use", assessed as **not** an immediate and widespread threat. NSA separately tells National Security System operators to "immediately accelerate" PQC. No algorithm is named publicly; RSA and elliptic curve do not appear in that statement. | verified |
| 3 Dec | Amazon, Anthropic, Apple, Cloudflare, Google, Microsoft, OpenAI, Oracle sign a joint statement backing the guidance. Cloudflare pulls its fully-post-quantum date from 2029 to 2027. Cryptography Incident Review Group (21 outside cryptographers) says the new attack's scale is "galactic" — even 2^1000 quantum operations falls far short of ML-KEM-512 / ML-DSA-44. | verified |
| 5 Dec | OpenAI and Anthropic state they "separately found weaknesses" while testing **unreleased models**, reported them to the US government, that the weaknesses "are in the underlying mathematics and have always existed", "aren't an immediate threat to the public" and "do not affect NIST's post-quantum standards". | verified |

So: **nothing published breaks RSA-2048, and nobody says a factored key exists.** Sources:
[Cyber Kendra](https://www.cyberkendra.com/2026/12/nsa-post-quantum-cryptography-warning-explained.html),
[Fortune](https://fortune.com/2026-12-01/elon-musk-rsa-encryption-rumor-anthropic-claude-post-quantum-lattice-cryptography/),
[status page with sources](https://postquantumstatus.com/is-rsa-broken),
[The Hacker News](https://thehackernews.com/2026/12/nsa-urges-immediate-post-quantum.html),
[Breaking Defense](https://breakingdefense.com/2026/12/nsa-urges-immediate-shift-to-post-quantum-encryption-for-national-security-systems/).

### The part that concerns this repository

The undisclosed disclosures concern "some cryptography currently in use", and the two named people with the
most information pointed at **elliptic curves and RSA**, not at the new post-quantum standards:

- Cloudflare CEO Matthew Prince, asked directly: "There are things worse than that", and a day earlier:
  "Assume anything that uses RSA or Elliptic Curve cryptography."
- Cryptographer Filippo Valsorda reads the NSA inventory language as implying 256-bit curves (P-256,
  Curve25519) are "likely broken or significantly weaker than we thought", with ML-KEM and ML-DSA still sound.
- Counterweight: former NSA cyber director Rob Joyce — "There is no break of RSA. Elliptic curve crypt
  is still solid." The published Anthropic results and the CIRG assessment are consistent with him.

**Treat the ECC angle as a plausible, unverified inference, not a finding.** But note what it would touch if
it is right, in our own stack: our MLS ciphersuite is
`MLS_128_DHKEMX25519_AES128GCM_SHA256_Ed25519` (`secretmessage/native/src/lib.rs:16`,
`secretmessage/native-mls-rs/src/lib.rs:22`, shown to users in `ConnectionDiagram.kt:75`) — **X25519 and
Ed25519 are exactly the 256-bit curve family named**, both for key agreement and for the MLS identity keys.
Our update and download path is TLS with pinned certificate digests, and our release identity is a single
long-lived signing key. Nothing about this needs a panic; it needs an inventory, which is precisely what the
NSA advisory's first action item is.

### Structural gap found in our own code (this is actionable now)

Measured 8 Dec 2026 on this branch:

- 22 of the 23 module build scripts declare `minSdk = 26`; the exception is Vocal Remover at 29. No file
  anywhere is named `network_security_config*.xml` (confirmed in
  [the cleartext posture investigation](2026-12-cleartext-posture.md) too).
- Across the 1,082 non-generated `.kt` files: `HttpURLConnection` appears 47 times in 16 files, `OkHttpClient`
  24 times in 8 files, and OkHttp is pinned at **4.12.0** in 10 modules. The TLS-control vocabulary is
  **entirely absent** — `SSLContext` 0, `ConnectionSpec` 0, `TrustManager` 0, `Conscrypt` 0, `namedGroups` 0,
  and `TLSv1` only 4 times, all inside a Secret Message **test fixture** string
  (`secretmessage/wifi-test/app/src/test/.../ConnectionDiagramTest.kt`), never in a socket.
- Consequence: every HTTPS request we make uses the **platform** TLS stack, and today the platform does not
  offer post-quantum key exchange to apps by default. Reported Android state:
  - Bundled `org.conscrypt:conscrypt-android` **2.7.0 (31 Aug 2026)** made `X25519MLKEM768` the TLS default;
    **2.10.0 (23 Nov 2026)** is current, `minSdk` 21, and its defaults are
    `{X25519MLKEM768, X25519, P-256, P-384}` ([Conscrypt release notes](https://github.com/google/conscrypt/releases/tag/2.7.0)).
  - The **platform (Mainline) Conscrypt still gates that default behind an unreleased `aconfig` flag**
    (`tlsPqcDefaultNamedGroups`, ChangeId 556729260), which is not declared in public AOSP as of 3 Dec 2026
    ([read from source in Nextcloud's report](https://github.com/nextcloud/android/issues/18211)).
  - Android 8.0/8.1 — which is our floor — receives **no Mainline module updates at all**. Those devices keep
    the Conscrypt they shipped with, classically-only, permanently. Full Mainline delivery needs Android 12+.
  - Hybrid key exchange for TLS 1.3 is TLS-1.3-only, so any code path that caps the protocol at 1.2 can never
    get it; and OkHttp 4.12's `ConnectionSpec` has **no API for named groups** (open upstream request,
    [okhttp #9497](https://github.com/lysine-dev/okhttp/issues/9497)), so the only route is the provider.
  - Two documented traps if we ever bundle Conscrypt: calling `Security.insertProviderAt` globally breaks
    AndroidKeyStore-backed keys (conscrypt #679, #1268), and Play Services' `ProviderInstaller` can silently
    displace a bundled provider with `GmsCore_OpenSSL`, which does not offer the hybrid
    ([Nextcloud #18211](https://github.com/nextcloud/android/issues/18211),
    [BitChord #2169](https://github.com/kushagrasinghx/BitChord/issues/2169)). Oor Arivippu ships
    `play-services-location:21.1.0`, so provider ordering is worth checking on the owner's device rather than assumed.

**Why it is worth a decision and not a rebuild:** the exposure that the government advisories actually describe
is "harvest now, decrypt later" — traffic recorded today and opened later. Two of our data paths have a long
useful life and leave the phone: the Secret Message / Phone to Phone relay session, and the opt-in cloud HD
voice, which sends spoken announcement text (which can include SMS content, contact names and transaction
amounts) to `wss://speech.platform.bing.com/...` (`shared/src/main/java/com/universalrp/voice/SharedNeuralVoiceEngine.kt:305`,
disclosed in `PRIVACY.md:77`). Our catalog/APK downloads are already integrity-checked by digest and signer,
so a later decryption of the channel does not make a substituted file valid — that traffic needs
confidentiality far less than the two paths above.

### What was implemented on 8 December 2026, and what is still an owner decision

Implemented as documentation and tooling, with no version, no APK bytes and no publication path
touched. One app-source change followed, because verifying the backlog item turned up a real defect;
it is called out separately below and is still unshipped:

- **`tools/crypto_posture_inventory.py`** derives the inventory below from the tree instead of from
  memory, and writes **`docs/crypto-posture-inventory.json`** — the 95 distinct HTTPS/WSS/ICE hosts in
  706 production Kotlin files, each in exactly one classification tier, with the public-key
  identities, `minSdk` values, dependency pins and the PRIVACY.md disclosure comparison.
- **`tools/tests/test_crypto_posture_inventory.py`** is the gate (22 tests). It is picked up by the
  whole-suite step in `build-apk.yml` line 300 — inside the “Check Cleaner source contracts and
  localization” step, which runs `python3 -m unittest discover -s tools/tests -p 'test_*.py'`. When this
  section was first written the file was still untracked, so **CI had never run it**; it was committed in
  `df2542e` and passed there. It fails if the document and the source
  disagree, if any TLS-control keyword appears in production Kotlin, if a second OkHttp version or a
  bundled Conscrypt appears, if the MLS suite strings change, if a host is unclassified or a curated
  host disappears, or if a *new* "official page" host appears that is neither the vendor's own domain
  nor carries recorded proof of vendor ownership. Verified by doctored copies
  in `TheGateActuallyFails`, and by hand: editing the committed host count made `--check` exit 1.
- **`tools/probe_tls_key_exchange.py` + `tools/tests/test_tls_key_exchange_probe.py` (35 tests)** — the
  measurement harness for the one question the inventory refuses to guess, written so it cannot repeat the
  sandbox mistake. Deliberately *not* wired into CI: a runner's egress is as unrepresentative of a phone as
  a sandbox's, so a green step there would be a new way to be wrong. `TheProbeStaysOutOfTheGate` pins that.
  All six planted defects in the probe were caught, including one my pure-function tests initially missed —
  a stale variable in `main` that only an end-to-end run found, which is why those wiring tests exist.
- **`cleaner/src/main/java/com/universalrp/cleansweep/data/NewsPolicy.kt` — app source, unshipped.** Backlog
  item 1 of `docs/next-update-backlog.md` asked for numeric entity decoding in news headlines and was marked
  still open. Verifying it found it was **already implemented** (`decodeEntities`, `cleanTitle`,
  `feedDescription`, two existing tests) — but with a real gap: `ENTITY_PATTERN` accepted only lower-case
  `&#x…;`, while `decodeEntities` had a separate `body.startsWith("#X")` branch that the pattern could never
  feed, so upper-case numeric references such as `&#X1F537;` reached the banner undecoded and that branch was
  unreachable. The pattern now accepts `[xX]`; four `NewsPolicyTest` cases cover decimal, lower- and
  upper-case hex, an astral-plane code point surviving `parseFeed`, unrepresentable references
  (`&#xD800;`, `&#x110000;`, `&#0;`, malformed, unknown names) left byte-for-byte untouched, and single-pass
  decoding so `&amp;#8217;` stays escaped. `versionName`/`versionCode` stay `3.14`/`119` on purpose — this is
  source only, no candidate build, no owner phone test, no publish pins, and nothing was on any phone.
- **The regression-count pins were moved in the same commit, as the gate demands:** `EXPECTED` entry
  `NewsPolicyTest` 22 → 26 in `tools/verify_cleaner_regressions.py`, total 966 → 970 in
  `tools/verify_cleaner_next_update_source.py`, and the matching assertion in
  `tools/tests/test_liveguard_295_corrections.py`. `len(EXPECTED)` stays 94 because cases were added to an
  existing suite, not a new one. Those three places are the *entire* enforcement chain — nothing else
  compares them, so they can only be moved together, which is worth knowing before the next suite lands.
  `verify_cleaner_regressions.py` is not a list of names: it parses the JUnit XML and fails on any failure,
  error, skip **or count mismatch**, so the passing CI step is proof the four cases ran on a JVM.

**CI evidence, and a footgun found on the way — now measured, not just observed.** `df2542e` first produced a
**cancelled** `Build APK` run, not a failed one: `build-apk.yml` declares
`concurrency: { group: build-apk, cancel-in-progress: false }` — a single global group, whereas every other
substantive workflow scopes its group by `${{ github.ref }}`. Re-running attempt 2 of run 48063324383 gave
**success**, with “Check Cleaner source contracts and localization” and “Verify required CleanSweep regression
suites” both passing.

By the end of the day it was no longer a curiosity. Of 55 `Build APK` runs on 8 December: **30 green, 17
cancelled, 6 failed** — and all 17 cancellations fell on the three `arena/*` branches (8 + 8 + 1), none on
`main`. With three sessions pushing in parallel, a queued run is superseded by a push on *any* branch, so a
commit can end the day with no full green run while nothing looks red on the branch that pushed it: that is
what happened to the Tom Orrow correction commit `d9060d0`, whose attempt 1 failed step 12 on the Robolectric
artifact fetch and whose attempt 2 was cancelled outright.

Two things worth separating there. First, step 11 — which runs the entire `tools/tests` suite, including the
27 inventory tests and 41 probe tests — **passed on both of those commits**, and neither changed a `.kt` or
`.kts` file, so the missing full green is not hiding a defect in this work. Second, the step-12 failure was
not a test failure at all in the usual sense: 136–181 identical `AssertionError: Failed to fetch maven
artifact org.robolectric:android-all-instrumented:14-robolectric-10818077-i7` lines, one 151 MB jar that CI
re-downloads every run with no cache step for `~/.m2/repository/org/robolectric` (see the CI reliability
entry in `docs/next-update-backlog.md` for the full set of facts).

Neither fix is made here. Branch-scoping the group is one line but changes shared CI behaviour and raises
concurrent runner use; caching or pinning the Robolectric jar touches the app build. Both are owner calls.
- Two things the gate surfaced that nobody had told us. **The first one has since been checked, and my
  reading of it was wrong** — see the correction below. The second stands:
  **12 sensitive-tier hosts appear nowhere in PRIVACY.md** — neither by hostname nor by an equivalent provider name — including
  `api.duckduckgo.com`/`html.duckduckgo.com` (Live Guard's web lookup sends the user's question text),
  `api.bigdatacloud.net` and `nominatim.openstreetmap.org` (reverse geocoding sends coordinates).
  The tool compares aliases as well as hostnames, so this list is a genuine absence, not a wording
  artifact: hosts disclosed as "MalwareBazaar", "Open-Meteo" or "the selected TTS provider" are
  counted as described and excluded.
- One asymmetry worth knowing before any TLS decision: the derivation found **12 `WebView`
  references**. A page opened in WebView follows the Chromium stack, which has offered
  `X25519MLKEM768` since Chrome 131, while the same app's OkHttp and `HttpURLConnection` traffic does
  not. So "our TLS is classical" is true per connection, not per app, which is exactly why this is a
  generated inventory rather than a paragraph.

Still owner decisions, none of them implemented: whether to bundle Conscrypt behind a scoped
provider, how to word any new PRIVACY.md lines, and the Secret Message suite question. The
official-page question is resolved — see the correction below.

### Correction, same day: `www.tom-orrow.io` is Tomorrow.io's own domain

The gate flagged `TomOrrowLink.OFFICIAL_PAGE = https://www.tom-orrow.io/` because every other Tomorrow.io
reference in the tree uses `tomorrow.io` or `app.tomorrow.io`, and I called it "a hyphenated lookalike of
the vendor's domain" and wrote that "no test asserted this constant's host". Both statements were wrong.
The flag was worth raising — an unverified host in a user-facing link is exactly what should stop being
invisible — but the conclusion was drawn before checking.

Checked on 8 December 2026, by the owner's phone screenshot and by fetching the live page here:

* page title: *Tom Orrow — The man who knows the weather | **Tomorrow.io***;
* a "**Born and raised at** Tomorrow.io" footer linking to `https://www.tomorrow.io/`;
* social links to `facebook.com/Tomorrow.io` and `linkedin.com/company/tomorrow-io` — the company's own
  profiles, which is not what a squatted lookalike normally points at;
* the owner's third screenshot is the same Tom Orrow creative running **inside** `co.climacell.climacell`,
  the vendor's own Android package, so this is a company campaign rather than a third-party page;
* and `tools/tests/test_liveguard_rain_shortcut.py` has asserted the literal
  `"https://www.tom-orrow.io/"` all along — my "no test covered it" was simply a bad grep, I had looked
  only at `WeatherUpgradeAndBannerTest`.

"Tom Orrow" is the brand reading *tomorrow* out loud as a person's name, which is why the hyphen exists.

What changed in the gate, and why that is the useful outcome:

* `www.tom-orrow.io` moved from `OFFICIAL_PAGE_KNOWN_EXCEPTIONS` into `OFFICIAL_PAGE_HOSTS`, and the
  exception dict is now **empty by design** — an entry there means "unverified risk", not "workaround".
* New rule `official_page_allow_list_is_fully_proved`: **any** allowed host that is not the vendor's own
  registrable domain must carry an entry in `OFFICIAL_PAGE_HOST_PROOF` saying how ownership was
  established. It fails closed on a host with no proof, on proof under 120 characters, on proof that
  never says anything was verified/fetched/checked, and on a proof whose host has left the list.
  That rule was written *because* widening a vendor set is the easy way to silence this gate — the old
  failure message already said so, and this makes it structurally impossible to do quietly.
* It caught its own first abuse immediately: I had added the bare apex `tom-orrow.io` "same as the www
  form", and the check refused it (63 characters, and it asserted nothing). I never fetched the apex, so
  it is not in the list. **Allowed only in the form actually checked.**
* The finding is recorded in `docs/crypto-posture-inventory.json` under `resolved_issues`, including what
  the first version got wrong, so the trail stays rather than being edited into a clean story.
* 27 inventory tests now (was 22); six planted defects in the new rule were all caught.

No app source changed for this: the constant was already right. `sensitive_privacy_gap_hosts` is
unaffected, because a user-facing page host is not in a sensitive tier.


### Correction, same day again: merging `main` found a hole in the gate itself

`main` had moved 136 commits since this branch was cut, so it was merged in to get the PR to a reviewable
state. One of those commits added the Phone-to-Phone Wi-Fi test module, and the gate reacted the way a
fail-closed check should: it refused to build an inventory, naming `www.metered.ca` as unclassified.

That refusal exposed something worse than a missing entry. **`URL_HOST` matched only
`https?://` and `wss?://`, so it could never have seen a WebRTC ICE server** — those are written
`stun:host:port` and `turn:host:443?transport=tcp`, with no `//`. The merge did not introduce the blind
spot; it just happened to be the first code in this repository that made the blind spot matter. Three
endpoints had been invisible to a document that claims to list *every* network endpoint:

| Host | What actually leaves the device | Where it comes from |
|---|---|---|
| `standard.relay.metered.ca` | **the call's own media**, when the peers cannot connect directly, plus a username and password | shipped TURN defaults in the Wi-Fi test |
| `stun.cloudflare.com` | the device's public IP and port mapping (a STUN binding response *is* the answer) | `ConnectionDiagram.STUN_SERVERS` |
| `stun.l.google.com` | same as above | same list |

A document that reads like coverage and silently omits the one endpoint that forwards media is more
dangerous than no document, because nobody goes looking for what it says is not there. So the scanner now
has an `ICE_HOST` pattern next to `URL_HOST`, the three hosts are classified (the relay into
`user_content_endpoints`, the two STUN servers into `client_ip_visible`), and `www.metered.ca` — a
"Open Relay setup page" browser handoff, not a request the app makes — went to `user_facing_pages`.
The widened scan took the inventory from 91 hosts to 95 and pushed the PRIVACY.md gap list from 11 to 12:
`standard.relay.metered.ca` is a media-forwarding relay that the privacy statement does not name. **That is
a genuine open finding, not a bookkeeping artifact**, and it is left for the owner like the other eleven.

Two traps came with the pattern, and the second one was my own mistake. `turn:` is an ordinary English
word, so `ICE_HOST` demands a host character immediately after the optional separator — without that, the
Tamil UI string "turn: மற்றும் turns: URL-களை…" in the same screen parses as a host. And ICE URLs are
written both bare (`turn:host:443`) and slashed (`stun://host:3478`) depending on the caller, so the
separator is `{0,2}` slashes rather than required. **My first version handled only the bare form**, and
nothing in the tree happened to use the slashed form, so a green run would have hidden a second blind spot
inside the fix for the first one. The added tests now assert both spellings and assert the Tamil string
stays unmatched. The looseness in the other direction is caught too: widening the character class to allow
spaces makes `derive()` refuse to build and print the garbage host names it found
("` URL-`", "` or turns,`"), which is the fail-closed path doing its job rather than a test failing.

The same merge swept up a defect in my own tier tables: `USER_FACING_PAGES` listed `docs.tomorrow.io`,
`developers.google.com` and `docs.virustotal.com` twice with identical values. Python's dict literal makes
the later entry win, so nothing was wrong in the output — which is exactly why it survived: a silent
duplication in a table that is supposed to be the human-readable answer to "where does our code talk to"
should not depend on a language detail to behave. Deduped.

### Proposed next steps (one is now done, marked below)

1. **Cryptographic inventory** — **done as a generated document plus a CI gate**:
   `tools/crypto_posture_inventory.py` → `docs/crypto-posture-inventory.json`, pinned by
   `tools/tests/test_crypto_posture_inventory.py`. It follows the advisory's own list (TLS key
   exchange, certificate pins, MLS X25519/Ed25519, release signing, Keystore-wrapped identity, every
   endpoint). Not yet done: a pointer to it from `SECURITY.md` and `docs/security-by-design.md`, which
   still do not mention TLS at all — that is a one-line docs change awaiting the owner's wording.
2. **A real measurement, from a real network** — *harness built (`tools/probe_tls_key_exchange.py`),
   measurement still not taken.* The inventory deliberately records no negotiated-group result, because none
   was available, and it never will be automatically: `crypto_posture_inventory.py` does not read the probe's
   output and no workflow runs the probe, which `test_tls_key_exchange_probe.py` asserts. That separation is
   the point. The reason is concrete: this workspace's egress is a TLS-intercepting proxy
   (`Peer certificate: O = E2B, CN = github.com`) and its OpenSSL is 3.0.20, which refuses
   `-groups X25519MLKEM768` outright. Recording those readings as our posture would have been a fabricated
   security fact, so the tool is built to be unable to do it: it checks the local OpenSSL version *before*
   touching a host, refuses any host whose peer certificate names an interception product, and writes
   `usable_as_posture: false` if a single host in the run is poisoned — a mixed report is the shape that gets
   quoted from the flattering half. Run from this sandbox it produced exactly that refusal:
   `reason: environment_incapable`, both hosts `refused / offered_group_rejected_by_local_openssl`, exit 1,
   nothing written into the repository.

   To get the real answer: `python3 tools/probe_tls_key_exchange.py` on a machine with OpenSSL 3.5+ on a
   normal network. Targets default to the four tiers where key exchange actually matters, read from the
   committed inventory, so the probe cannot invent a host or quietly shrink; `--tiers all`, `--host`, and
   `--check-only` exist too. One limit that no flag can remove, and that the report states in its own
   `read_this_first`: an OpenSSL reading describes what a server *would* negotiate, never what a phone did.
   Our traffic uses the Android platform TLS stack. This is server-side capability evidence, and the phone
   question still needs a device-side measurement.
3. **Decide the Conscrypt question deliberately** — options: (a) do nothing and state honestly in
   `PRIVACY.md`/`SECURITY.md` that TLS key exchange is classical on our supported devices; (b) bundle
   `conscrypt-android` behind a **scoped** provider (`Conscrypt.newProviderBuilder().setName(...)`,
   `SSLContext.getInstance("TLS", provider)`, never global insertion) for the two long-life paths only;
   (c) wait for the platform flag. (b) costs roughly 3–4 MB of native libraries per APK, needs a license
   inventory entry (BSD-3), and would change bytes for apps that are currently published — so it is a
   candidate build with owner phone test, never a quiet edit.
4. **Re-prioritise the already-blocked Secret Message gate.** `docs/secret-message-security-design.md:36`
   already documents that RUSTSEC-2026-0330/0331 (a **hybrid KEM** seed/decoding problem in `libcrux-kem`
   0.0.9, i.e. the ML-KEM code path) block the release, that `hpke-rs` 0.8 / OpenMLS `main` fix it, and that
   the published OpenMLS 0.9.0 graph cannot select the fix. That gate was a supply-chain blocker; after
   2 December it is also the security-relevant one. Keep it blocked until an official upstream release
   resolves it — do **not** patch crypto dependencies locally, exactly as that doc already says — but the
   evaluation should now include "which ciphersuites does our provider offer once this resolves", because
   `native-mls-rs/README.md` records that AWS-LC's **experimental post-quantum suites are deliberately not
   enabled**. That is the concrete path to a hybrid MLS suite, and it is now the app's top open security
   question rather than a nice-to-have.
5. **Signing-key longevity (research, not action).** Our model is one long-lived release identity with pinned
   certificate digests (`docs/fresh-install-signing-migration.md`), and `SECURITY.md` already documents the
   deliberate debug/release-signing trade-off plus the tracked Secret Message `.p12` whose password stays out
   of the tree. None of that changes because of this news — the open question is narrower: **algorithm
   agility**. If curves turn out to be the weak point, what happens to pinned legacy identities and to the
   digests recorded in `docs/published-release-digests.md` between now and the NIST dates below, and is a
   written rotation plan worth having before one is ever needed? Note that `SECURITY.md` currently contains
   **no mention of TLS or of post-quantum cryptography at all**, so there is nowhere today to record the answer.
6. **Deadline that makes this non-theoretical:** NIST's final transition plan (IR 8547, October 2026)
   **deprecates** quantum-vulnerable public-key cryptography after 2030 and **disallows** it after 2035.
   Android 17 is reported to add ML-DSA/ML-KEM to the Keystore and ML-DSA signature verification for
   APKs/verified boot, with Play App Signing producing hybrid signature blocks (Google, March 2026 — reported
   by [secondary source](https://www.postquantumfield.com/blog/android-post-quantum-support-2026/), `secondary`).
   We publish outside Play, so this hits us as a compatibility question later, not a Play requirement now.

---

## 2. The four items genuinely worth work

| Item | What it is, verified | Why it matters here | Verdict |
|---|---|---|---|
| **Olmicro** (8:02) — [allenai/olmicro](https://github.com/allenai/olmicro) | Verified by GitHub API: Apache-2.0, 331 stars, pushed 2026-12-01. Five **base** models 275M/450M/810M/1.4B/2.7B, hybrid 4:1 Gated DeltaNet + attention, no positional encoding, 64K context, **everything** open including 1,707 intermediate checkpoints and training code. Ai2's own 2.7B figure: 1.55 GiB of context memory at 64K tokens vs 7.50 GiB for all-attention. Caveats on the card: base models (not instruction- or safety-tuned), training data **mostly English**, "intended for research and educational use". | There is already a community **LiteRT-LM** port (`litert-community/olmicro-275m-base`) measured on a Pixel 8a CPU: prefill 74.98–82.42 tok/s, decode 25.39–26.03 tok/s, 2,048-token context, one 1,113,505,792-byte FP32 file with a SHA-256 and a `PROVENANCE.md`. That is a real, dated, on-device number for the exact runtime Google ships for Android, and our `vocalremover` / `animalvoice` modules already have a proven "download the asset, verify SHA-256, then install" path to reuse. | **Test in a lab, do not plan a feature.** Blockers before anything ships: 1.1 GB asset; base model with no chat template (it continues text, and it got `17 × 23 = 391` then called 391 prime); mostly-English weights mean no Tamil story; the report notes the **GPU delegate refused five op types** on a Pixel 8a and a Snapdragon Galaxy S26 (CPU only), and LiteRT-LM v0.18.x Android builds SIGSEGV on Qwen3-family files (#3986). Hybrid kernels (Gated DeltaNet) are not in mainstream mobile runtimes yet. Good fit for a `vasanthi`/`kurippu` offline-LLM feasibility spike; no fit for anything shipping. |
| **VelvetVoice** (23:33) — [github.com/ysharma3501/VelvetVoice](https://github.com/ysharma3501/VelvetVoice) | Verified by GitHub API + README + model card: code Apache-2.0 (137 stars, pushed 2026-11-30), model **CC-BY-4.0**; 1-step flow-matching TTS, `small`/`mini` bundles, ~0.3B params (GGUF, Qwen3 arch), **2×–20× realtime on CPU** in ~250 MB–2 GB RAM, voice cloning, streaming, neural text normalisation. Derived from Pocket-TTS + MioCodec. | Our "Ultra-HD online neural voice" speaks Tamil and English by **sending the text to Microsoft's Edge Read-Aloud endpoint** over a WebSocket — opt-in since 1.1.15, and honestly disclosed in `PRIVACY.md:77`. That endpoint is unofficial and token-gated, so it can break without notice (we already have `docs/hd-voice-recovery-and-about-2026-10-28.md` and an `hd-voice-failover.yml` workflow for fallout). A small, licensed, local TTS is the only way to make voice announcement durable *and* offline, which is what every app in this repo promises. | **Worth a spike, with the language question first.** The single decisive unknown is **Tamil**: the README and card state no language list at all, so nothing supports ta-IN/ta-LK/ta-SG/ta-MY. Before any Android work, test Tamil synthesis on a laptop; if Tamil is absent, the item is dead for us regardless of how good the English is. If it works: model weight is CC-BY (attribution — we already do this for UVR in `AppLanguage.kt:582` and for radio photos), separate from the Apache code licence; RAM/latency on a mid-range Android device must be measured, not extrapolated from "2×–20× on CPU". |
| **MAI-Transcribe 2.5** (31:05) — [microsoft.ai/news/mai-transcribe-2-5](https://microsoft.ai/news/mai-transcribe-2-5/) | Verified from the model card and Microsoft's own post: announced 3 Dec 2026, public preview, **65 languages and Tamil is on the list** (along with Hindi, Telugu, Kannada, Malayalam, Nepali…), automatic language ID and code-switching, diarisation, word timestamps, up to 10,000 bias keywords, 4.5% mean WER on FLEURS across 64 languages (their measurement), AA-WER 1.95% (independent index, ties ElevenLabs Scribe v3). **Hosted API only — no open weights, nothing on Hugging Face, cannot run locally.** 300 MB / 2-hour input cap, Central India region listed, $0.10 per audio hour (a price the vendor labels promotional, with no 2027 rate published). Speed: "under 6 seconds per hour" is Microsoft's internal figure; the independent index measured 321–426× realtime, i.e. ~8.5–11 s. | Voice Notes and the Podcast player are the obvious uses, and Tamil support is the reason to look. But it is the wrong shape for this repository: every transcription would leave the phone, into a paid preview API, for apps whose selling point is that they work offline. | **Record as a quality target and a consent precedent; do not integrate.** Useful as (a) the bar our on-device ASR should be measured against, (b) a benchmark we can pay a few cents for *during development* on the owner's own recordings to get real Tamil numbers, since no per-language Tamil WER is published anywhere — that measurement is what should decide whether any cloud transcription option is ever worth adding. If a cloud option is ever added, it must copy the cloud-HD-voice pattern exactly: default OFF, its own consent separate from the Internet switch, text-that-leaves-the-device spelled out in `PRIVACY.md`, no silent fallback. |
| **BEN3** (1:52) — [backgrounderase.com/research/ben3](https://backgrounderase.com/research/ben3) | Video says: image **and** video background removal, an open release, model under half a gigabyte, **MIT licence**, published foreground-segmentation benchmarks. Checked only against the video and its page — `secondary`. | Small, permissively licensed, and it would feed work we already do by hand: reference photos in Animal Sounds (on by default since 0.22), radio artist photos with a credits file (`docs/radio-artist-photo-credits.md`), Store/launcher gallery images, and documentation screenshots. | **Low-priority candidate, licence-checked first.** MIT is clean for us, but "open version" and "the full model" may not be the same release — confirm the weight licence and the actual file size before spending time. Nothing in the repo needs background removal to function, so this is polish, not a gap. |

## 3. Watch, don't ship

- **Molmo 3** (9:05, [allenai.org/blog/molmo3](https://allenai.org/blog/molmo3)) — the item most tempting for
  Vasanthi AI ("என்னைச் சுற்றி" / what is around me), because it is genuinely open and adds metric depth,
  surface normals, segmentation and 3D boxes. Verified reality: 4B/8B, Apache-2.0 weights, base Qwen3 +
  SigLIP 2, **English-only**, fp32 checkpoints (~20 GB and ~35 GB, 16 GB / 24 GB of GPU recommended), no GGUF
  so no llama.cpp, and the official Ollama build ran **only on Apple-silicon Macs** at release. As of
  4 Dec the "fully open" claim was only partly delivered: the code repo read as `Code coming soon` and the
  training data was not findable. Two further stops: the card says the weights are Apache-2.0 but were
  trained on **third-party datasets restricted to academic, non-commercial use**, which nobody has settled —
  a published app cannot absorb that ambiguity on our normal licence gate. And Ai2 itself reports
  67.6% / 62.3% mean attack success on HoliSafe-Bench, saying the model will engage with an unsafe image when
  the text is benign. `verified` for size/licence/language; `secondary` for the completeness of the release.
  **Watch for a quantised mobile path; ship nothing.**
- **Gemini 4 Live / Live Translate** (27:55) — camera-aware proactive assistant plus real-time speech
  translation, which is conceptually the Vasanthi roadmap. Cloud APIs with a Google account and a data
  relationship: incompatible with this repository's offline-first posture, and a much bigger privacy surface
  than the existing opt-in cloud voice. Note the *capability* as a target; do not integrate. `secondary`.
- **Qwen4-35B-A3B** (31:48), **MiniMax M4** (5:56), **Step 5** (20:26), **Amazon Ergo** (21:22),
  **Haru-122B-A10B** (33:33) — server-scale language models. The MoE "A3B" active-parameter idea is the
  interesting trend for mobile, and one viewer comment claims roughly half of the file can live in RAM as
  n-grams so VRAM need is about half the file size — that is `unverified`, and even true it leaves a 35B
  model far outside any phone we support (`minSdk` 26 includes low-RAM devices). **No action.**
- **SeedAudio 1.5** (17:02), **Higgs TTS 3.1** (30:02) — audio generation APIs/large models. Same category as
  VelvetVoice's ambition without its size or licence clarity; not `verified` as open weights. **No action.**
- **Unlimited SVG** (0:53) — image → editable SVG, built on DeepSeek-OCR, video says the whole thing is under
  7 GB and runnable locally. Genuinely adjacent to our work (`site/` icons, app icons, vector assets) but 7 GB
  is desktop-scale and we generate vectors by hand today. **Optional tooling idea for `tools/`, no product
  impact.** `secondary`.
- **FLUX 3.1** (19:10) — reported **not** open-weights, which is the only property that would matter to us.
  **No action.**

## 4. No relevance to this repository (screened and dropped)

AnyStitch (panoramic stitching of 23 photos into 100 MP — Apache-2.0 model + dataset, verified, but nothing in
our apps stitches panoramas) · LightNav 0.5 and Holosoma Tracker (robot navigation/locomotion) · RefocusCraft,
Sana Video 2.5, Synchro, FiatLux (video/refusion/world-model generation) · HY3D 3.6, Mesh to Remember, Entity3R,
TACO-Zero (3D asset/reconstruction/tactile) · VisionPsy2 (vision-psychology research) · OLMicro's sibling
research framing · Exotic Four-Spheres (14:04, an OpenAI mathematics result with no product path) ·
Higgsfield (15:49 — **this is the video's paid sponsor segment, not news**; the description's own first line
thanks the sponsor, so weight it accordingly) · Amazon Ergo, Step 5 (enterprise/robotics/hardware lines).

One item deserves a note even though we will not use it: **Exotic Four-Spheres** is a good reminder of how the
channel presents "breakthrough" — a real mathematical result, described in the video with the same confidence
as the false "RSA cracked" claim. When anything from a source like this reaches a release note, a site card, or
the Live Guard news banner, it needs a primary source.

## 5. Process finding — this is the cheapest useful thing in the whole screening

`liveguard-news-source-probe.json` and the Podcast/Live Guard feeds pull external content, and
`docs/radio-news-artist-review.md` shows the team already reviews news sources. The video we just screened is
the *first* item in a 37-minute file and its own headline is wrong: "RSA encryption cracked" was not true, and
the true story (undisclosed curve-class weaknesses, harvest-now-decrypt-later, 2030/2035 deadlines) is more
actionable and much less eye-catching. That is a general property of AI-news aggregation, not one bad video.

Recommendation, owner decision: add one line to `CONTRIBUTING.md`/`AGENTS.md` under research intake —
**a claim reaching a release note, a site card, or an in-app news banner needs its primary/official source
recorded, and a single-aggregator claim is never evidence**; and keep a machine-readable screening ledger
alongside investigations like this one, which `2026-12-08-ai-news-screening.json` starts. That costs nothing,
changes no APK bytes, and is exactly the discipline this repository already applies to hashes, device tests and
"Play Protect on one phone is not Google clearance".

## 6. Suggested additions to `docs/next-update-backlog.md` (deliberately not applied)

Not edited into the backlog because each entry needs the owner's decision first, and because that file is a
CI-recognised documentation path. Proposed wording, ready to paste once accepted:

1. `[ ]` **Post-quantum TLS posture decision (owner)** — inventory public-key use; measure negotiated groups
   from a real network with OpenSSL 3.5+; choose between documenting classical-only, bundling
   `conscrypt-android` behind a scoped provider for the Secret Message relay and cloud-voice paths, or waiting
   for the platform flag. Blocking facts: OkHttp 4.12 has no named-groups API; platform Conscrypt PQ default
   is behind an unreleased flag; API 26–27 devices get no Mainline updates. See
   [the screening](2026-12-08-ai-news-screening.md).
2. `[ ]` **Secret Message: post-quantum ciphersuite question** — the existing `libcrux-kem` 0.0.9 /
   `hpke-rs` 0.7 / OpenMLS 0.9.0 blocker is now security-relevant, not just advisory-blocking. When an official
   upstream release resolves it, evaluate which hybrid suites the pinned provider offers. Keep the
   do-not-patch-crypto-locally rule. No dependency changes until then.
3. `[ ]` **Vasanthi AI / Kurippu offline-LLM feasibility spike** — LiteRT-LM + `olmicro-275m` on the owner's
   phone: real prefill/decode numbers, RAM headroom, and an honest Tamil verdict (weights are mostly-English
   base models, so expect "no"). Lab only, no publication integration.
4. `[ ]` **Local TTS experiment (VelvetVoice)** — first gate is Tamil synthesis on a desktop; only then
   Android. Record the CC-BY model attribution separately from the Apache code licence.
5. `[ ]` **Cloud-transcription policy note** — if any transcription API is ever considered, reuse the
   cloud-HD-voice consent shape verbatim: default OFF, separate consent, disclosed payload, no silent fallback.
6. `[ ]` **Research-intake rule** — primary source required for any claim that reaches a release note, site
   card, or in-app news banner.

## 7. Verification table

| Item (chapter) | Verdict | Primary evidence checked this session | State |
|---|---|---|---|
| RSA "cracked" | **False as stated** | NSA/ONCD/CISA statements, Anthropic papers, CIRG, 5 Dec joint statement (via [1](https://www.cyberkendra.com/2026/12/nsa-post-quantum-cryptography-warning-explained.html)[3](https://postquantumstatus.com/is-rsa-broken)[5](https://szymonpaluch.com/blog/posts/is-rsa-2048-broken)) | verified |
| ECC/curve weakness is the real risk | Plausible, unnamed | Prince and Valsorda statements; contradicted by Joyce | **unverified** |
| Conscrypt 2.7+ PQ default / platform flag | Usable now only if bundled | [conscrypt 2.7.0 notes](https://github.com/google/conscrypt/releases/tag/2.7.0), [Nextcloud #18211](https://github.com/nextcloud/android/issues/18211), [okhttp #9497](https://github.com/lysine-dev/okhttp/issues/9497) | verified (source reading is secondary for AOSP flags) |
| NIST 2030 deprecate / 2035 disallow | Governs the timeline | [8](https://thehackernews.com/2026/12/nsa-urges-immediate-post-quantum.html)[10](https://breakingdefense.com/2026/12/nsa-urges-immediate-shift-to-post-quantum-encryption-for-national-security-systems/) | verified |
| Olmicro | Real, open, small, English, base-only | [github.com/allenai/olmicro](https://github.com/allenai/olmicro) via API; [allenai.org/blog/olmicro](https://allenai.org/blog/olmicro); [litert-community/olmicro-275m-base](https://huggingface.co/litert-community/olmicro-275m-base) | verified |
| VelvetVoice | Real, small, CC-BY weights; **Tamil unknown** | [repo](https://github.com/ysharma3501/VelvetVoice) via API + README; [HF card](https://huggingface.co/YatharthS/VelvetVoice) | verified except languages |
| MAI-Transcribe 2.5 | Tamil listed; hosted-only, no weights | [model card PDF](https://microsoft.ai/pdf/MAI-Transcribe-2.5-Model-Card-Memo.pdf), [Microsoft post](https://techcommunity.microsoft.com/blog/azure-ai-foundry-blog/mai-transcribe-2-5-1-on-multilingual-accuracy-and-speed-at-0-10-per-hour-of-audi/4578746) | verified |
| Molmo 3 | Open weights; too big, English-only, non-commercial data terms, safety caveats | [ollama.com/library/molmo3](https://ollama.com/library/molmo3), [release audit](https://www.orcarouter.ai/blog/molmo3-release-open-weights-data-code) | verified |
| BEN3 | Small MIT background-removal model | video page only | **secondary** |
| Unlimited SVG | <7 GB local image→SVG, DeepSeek-OCR based | video page only | **secondary** |
| ICE blind spot in the gate | Fixed, and it is now a permanent gap list of 12 | merged `main`; `grep` for `stun:`/`turn:` in `secretmessage/wifi-test`; `--check` green at 95 endpoints; 11/11 checks true | verified |
| FLUX 3.1 | Not open weights | video + viewer comments only | **unverified** |
| Sponsor segment (Higgsfield) | Advertising, not news | video description | verified |
| Everything in §4 | Out of scope for offline Tamil utilities | video description | verified |

**Sandbox measurement note (evidence discipline):** the TLS probe run from this workspace returned
`Peer certificate: O = E2B, CN = github.com`, `Server Temp Key: X25519, 253 bits`, and
`group 'X25519MLKEM768' cannot be set`. Those readings describe the sandbox's inspection proxy and an OpenSSL
older than 3.5, **not** a phone or a real network. They are recorded so nobody reuses them as our posture.
