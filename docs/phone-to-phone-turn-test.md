# Phone to Phone 1.3.7 — persistent TURN and real connection evidence

**Status: Phone to Phone 1.3.7 is publicly released and exact-byte verified.** The signed APK is 74,763,386 bytes with SHA-256 `2b9030082d6e5bffc1de2f61461d2127e111dca9f491663b465af09079587768`; candidate run `52511196528` was published without rebuilding by run `52516175535`. The owner reported a physical voice/video pass and a successful BSNL fibre call on 8 December 2026 (an earlier build). The supplied screenshots show relay-selected connected media and increasing audio/video counters. The exact installed APK version and SHA-256 were not captured, so the physical result remains owner-reported device evidence rather than independent exact-byte attestation. Public Secret Message 1.3.1 was published the same day (29 December 2026).

## What 1.3.6 changes

- TURN is **off by default**. Cloudflare and Google STUN remain the default call-media discovery servers.
- Only Phone to Phone shows **Settings → Direct call TURN test**. The Secret Message build has `DIAGNOSTIC_TURN_AVAILABLE=false`; its runtime settings object also refuses TURN even if called from code.
- The user creates their own free Metered Open Relay credential and pastes only the supplied `turn:` / `turns:` ICE URLs, username and password. There is no embedded credential, API-key broker, paid-provider integration or credential upload.
- The URL parser accepts one to eight bounded TURN URLs on `metered.ca` or its subdomains. It rejects other hosts, STUN URLs, malformed ports, unsupported transports and `turns:` over UDP. It accepts the free endpoint `standard.relay.metered.ca`; it does not promise paid global routing.
- The URL/username/password are encrypted with a non-exportable Android Keystore AES-GCM key and stored in private app preferences. The enabled state is stored separately. Nothing is logged, put in call diagnostics, placed in Android saved instance state or sent to the peer.
- **Use TURN for new calls** is an on/off switch. Turning it off retains the encrypted credential; turning it on again restores the same configuration without asking for the password. The choice and credential survive process restarts. **Edit TURN credential** requires the password again before replacing the saved credential; the old password is never displayed.
- Freeze ends chats/calls and background work but does **not** clear or change the TURN setting.
- Each new voice or video call reads the current setting when its media peer opens. Existing calls keep the ICE configuration they started with. Enabling or disabling TURN does not renegotiate an active call.
- **TURN configured for this call: yes** means that call was offered TURN servers. It does **not** prove that a relay candidate was gathered, selected, or carried any media. The selected candidate pair and its sanitized endpoints are the media-route evidence.

TURN can help when a direct path cannot be established, but it cannot guarantee a call. Carrier policy, firewall rules, UDP loss, TLS/TCP restrictions, provider availability, DNS, permissions and WebRTC behavior can still prevent a media path. Do not describe 1.3.6 as a confirmed fix for BSNL, Airtel, JioFi or any other network.

## Free-tier limits to disclose

Metered advertises **20 GB/month free TURN** for Open Relay. Metered's region documentation says the free plan supports only `standard.relay.metered.ca`; automatic/global nearest-server routing is not a free-tier promise. The service has no uptime guarantee, and newly created credentials can take up to **two minutes** to propagate. A free account/credential is still a third-party service: the provider may see IP addresses and call metadata, although WebRTC media remains encrypted. Review the provider's current terms and quota before testing.

References:

- <https://www.metered.ca/tools/openrelay/>
- <https://www.metered.ca/docs/turnserver-guides/turnserver-regions/>
- <https://www.metered.ca/docs/turn-server-service/creating-turn-credentials/>

## Set up without exposing a credential

1. On each test phone, open **Settings → Direct call TURN test → Set up free Open Relay TURN**.
2. Use **Open Relay setup page** to create your own free Metered account and TURN credential. Do not paste an account API key or the account-wide **Secret key** into the app.
3. In the credential dashboard, open **Show ICE Servers Array**. Copy only its `turn:` and `turns:` URLs, plus that credential's username and password. Do not copy the REST API request or its `apiKey` parameter.
4. Paste one URL per line, then the username and password, and choose **Save and turn on**. The password field is masked while typing.
5. Wait at least two minutes after creating a new credential. For the clearest comparison, configure both phones; record whether each phone actually has TURN enabled.
6. To pause TURN without losing the setup, turn **Use TURN for new calls** off. Restart the app and confirm it is still off and the saved credential is still available. Turn it on again and start a new call.
7. Never put a real username, password, API key, account Secret key or full ICE-server array into a screenshot, chat, issue, log or repository file.

## Reading the connection check honestly

The connection check separates observations that used to be mixed together:

- **Public endpoint:** the full IP and port observed by each named STUN server. VPN, CGNAT or multiple routes can affect it; two servers may report different endpoints.
- **Live relay socket peer:** the remote address/port of the socket that completed the relay WebSocket handshake. This is not a later DNS lookup.
- **Fresh DNS:** Android's current resolver answer plus independent Cloudflare and Google DNS-over-HTTPS answers. They can differ and do not prove which address an already-open socket selected. DoH sends the public service names to those providers, not chat content, credentials or private addresses.
- **Gateway and DNS servers:** values reported by Android for the active network. No `.1` gateway is guessed.
- **Address ownership:** public IPs are looked up through `rdap.org`, which redirects to the responsible regional registry. The result names a network registration/block, not the subscriber, current route or physical location. The screen discloses that public IPs are sent to those lookup services; private addresses are not sent.
- **Call media:** only WebRTC's `selectedCandidatePairId` is treated as the active pair. Its sanitized local/remote endpoints, candidate types and counters are shown. A nominated but unselected pair is not presented as the route.

## Physical test procedure and observed result

### Owner-reported result — 8 December 2026

The owner reports: **“Voice video both worked huge success.”** The owner also reported a successful call with his daughter over BSNL fibre. The supplied screenshots are consistent with the media report:

- The phone reports `TURN configured for this call: yes`, ICE and connection `CONNECTED`, DTLS `CONNECTED`, a selected local `RELAY` pair, received audio of 465 and then 398 in the shown samples, and 130 encoded video frames.
- A second phone screen shows `Video connected`, the local camera preview, `Other device has no camera`, and audio counters of 189 sent / 169 received.
- The TV reports `TURN configured for this call: no`, connection and DTLS `CONNECTED`, a selected remote `RELAY` pair, received audio rising from 1006 to 1108, received video packets of 676 and then 1108, and 223 decoded video frames in one sample.
- This is a phone-to-camera-less-TV video call with two-way audio and phone-to-TV video. It is **not** evidence of two-camera video, every carrier/NAT path, or exact installed-APK identity. No credentials, message content or audio are recorded here.

### Repeatable procedure

1. Install the same 1.3.6 candidate on both devices. Record app version, device/Android version, network type and VPN state **for both devices**. Do not assume a VPN is active merely because WireGuard appears on one phone.
2. Reproduce the failing network path once with TURN off. Keep the chat open after the call and read **Direct call details** on both phones before starting another call.
3. Enable TURN as above, leave both apps in the foreground, and start a new voice call. Confirm **TURN configured for this call: yes** on both phones. Existing calls are not changed; start a new call after enabling.
4. Observe ICE, connection, DTLS, candidate and media counters. Useful evidence is a selected pair whose local or remote category is `relay`, DTLS connected, and increasing sent/received bytes and packets on both sides. A relay candidate alone is not a pass; `TURN configured: yes` alone is not a pass.
5. End the call and repeat with video, including two-way audio and moving video frames. Video frame counters supplement, but do not replace, an actual person confirming sight and sound.
6. Repeat on the previously failing network combination. Record pass/fail and the fixed diagnostics from both phones. Do not include credentials, SDP, raw candidate strings, names or message content.
7. Turn TURN off and start a new call; confirm **TURN configured for this call: no**. Restart the app and confirm TURN is still off and the saved credential is still available. Enable Freeze and confirm calls stop while the TURN choice remains unchanged.

A successful emulator build, a STUN candidate, a TURN URL, or `TURN configured: yes` is not by itself physical cross-network evidence. The owner-reported passes above are meaningful physical evidence for those calls, but they do not establish every network combination or exact installed-byte identity. Keep the status qualified as **owner-reported physical voice/video and BSNL fibre success; broader network matrix and exact APK hash unverified**.
