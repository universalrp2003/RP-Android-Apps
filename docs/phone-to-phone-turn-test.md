# Phone to Phone 1.3.6 — optional Open Relay TURN test

**Status: unpublished source candidate with an owner-reported physical voice/video pass on 8 December 2026.** The supplied screenshots show relay-selected connected media and increasing audio/video counters. The exact installed APK version and SHA-256 were not captured, so this is candidate-test evidence rather than independent exact-byte attestation. Public Secret Message and public Phone to Phone 1.3.4 are unchanged.

## What the candidate does

- TURN is **off by default**. Cloudflare and Google STUN remain the default call-media discovery servers.
- Only the separate Phone to Phone diagnostic build shows **Settings → Direct call TURN test**. The Secret Message build has `DIAGNOSTIC_TURN_AVAILABLE=false`; its runtime settings object also refuses TURN even if called from code.
- The user creates their own free Metered Open Relay credential and pastes only the supplied `turn:` / `turns:` ICE URLs, username and password. There is no embedded credential, API-key broker, paid-provider integration or credential upload.
- The URL parser accepts one to eight bounded TURN URLs on `metered.ca` or its subdomains. It rejects other hosts, STUN URLs, malformed ports, unsupported transports and `turns:` over UDP. It accepts the free endpoint `standard.relay.metered.ca`; it does not promise paid global routing.
- Credentials stay in process memory. They are not saved in preferences, a database, a file or Android saved instance state; they are not logged or put in call diagnostics. They are cleared by **Turn off and clear TURN**, when Freeze is enabled, and when the app process restarts.
- Each new voice or video call reads the current setting when its media peer opens. Existing calls keep the ICE configuration they started with. Enabling or disabling TURN does not renegotiate an active call.
- **TURN configured for this call: yes** means that call was offered TURN servers. It does **not** prove that a relay candidate was gathered, selected, or carried any media.

TURN can help when a direct path cannot be established, but it cannot guarantee a call. Carrier policy, firewall rules, UDP loss, TLS/TCP restrictions, provider availability, DNS, permissions and WebRTC behavior can still prevent a media path. Do not describe this candidate as a confirmed fix for BSNL, Airtel, JioFi or any other network.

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
4. Paste one URL per line, then the username and password, and choose **Enable for new calls**. The password field is masked.
5. Wait at least two minutes after creating a new credential. For the clearest comparison, configure both phones; record whether each phone actually has TURN enabled.
6. Never put a real username, password, API key, account Secret key or full ICE-server array into a screenshot, chat, issue, log or repository file.

## Physical test procedure and observed result

### Owner-reported result — 8 December 2026

The owner reports: **“Voice video both worked huge success.”** The supplied screenshots are consistent with that report:

- The phone reports `TURN configured for this call: yes`, ICE and connection `CONNECTED`, DTLS `CONNECTED`, a selected local `RELAY` pair, received audio of 465 and then 398 in the shown samples, and 130 encoded video frames.
- A second phone screen shows `Video connected`, the local camera preview, `Other device has no camera`, and audio counters of 189 sent / 169 received.
- The TV reports `TURN configured for this call: no`, connection and DTLS `CONNECTED`, a selected remote `RELAY` pair, received audio rising from 1006 to 1108, received video packets of 676 and then 1108, and 223 decoded video frames in one sample.
- This is a phone-to-camera-less-TV video call with two-way audio and phone-to-TV video. It is **not** evidence of two-camera video, every carrier/NAT path, or exact installed-APK identity. No addresses, credentials, message content or audio are retained here.

### Repeatable procedure

1. Install the same unpublished 1.3.6 candidate on both devices. Record app version, device/Android version, network type and VPN state **for both devices**. Do not assume a VPN is active merely because WireGuard appears on one phone.
2. Reproduce the failing network path once with TURN off. Keep the chat open after the call and read **Direct call details** on both phones before starting another call.
3. Enable TURN as above, leave both apps in the foreground, and start a new voice call. Confirm **TURN configured for this call: yes** on both phones. Existing calls are not changed; start a new call after enabling.
4. Observe ICE, connection, DTLS, candidate and media counters. Useful evidence is a relay candidate count, a selected pair whose local or remote category is `relay`, DTLS connected, and increasing sent/received bytes and packets on both sides. A relay candidate alone is not a pass; `TURN configured: yes` alone is not a pass.
5. End the call and repeat with video, including two-way audio and moving video frames. Video frame counters supplement, but do not replace, an actual person confirming sight and sound.
6. Repeat on the previously failing network combination. Record pass/fail and the fixed diagnostics from both phones. Do not include addresses, SDP, candidate strings, credentials, names or message content.
7. Turn TURN off and confirm a new call reports **TURN configured for this call: no**. Restart the app and confirm the setting is off and the credential is gone; enabling Freeze must also clear it.

A successful emulator build, a STUN candidate, a TURN URL, or `TURN configured: yes` is not by itself physical cross-network evidence. The owner-reported pass above is meaningful physical evidence for that call, but it does not establish every network combination or exact installed-byte identity. Keep the status qualified as **owner-reported physical voice/video success; broader network matrix and exact APK hash unverified**.
