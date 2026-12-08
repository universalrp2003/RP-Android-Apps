# Phone to Phone 1.3.6 — optional Open Relay TURN test

**Status: unpublished source candidate. No Open Relay account or credential has been created for this work, and no physical TURN call has been verified.** Public Secret Message and public Phone to Phone 1.3.4 are unchanged.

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

## Physical two-phone test

1. Install the same unpublished 1.3.6 candidate on both phones. Record app version, device/Android version, network type and VPN state **for both phones**. Do not assume a VPN is active merely because WireGuard appears on one phone.
2. Reproduce the failing network path once with TURN off. Keep the chat open after the call and read **Direct call details** on both phones before starting another call.
3. Enable TURN as above, leave both apps in the foreground, and start a new voice call. Confirm **TURN configured for this call: yes** on both phones. Existing calls are not changed; start a new call after enabling.
4. Observe ICE, connection, DTLS, candidate and media counters. Useful evidence is a relay candidate count, a selected pair whose local or remote category is `relay`, DTLS connected, and increasing sent/received bytes and packets on both sides. A relay candidate alone is not a pass; `TURN configured: yes` alone is not a pass.
5. End the call and repeat with video, including two-way audio and moving video frames. Video frame counters supplement, but do not replace, an actual person confirming sight and sound.
6. Repeat on the previously failing network combination. Record pass/fail and the fixed diagnostics from both phones. Do not include addresses, SDP, candidate strings, credentials, names or message content.
7. Turn TURN off and confirm a new call reports **TURN configured for this call: no**. Restart the app and confirm the setting is off and the credential is gone; enabling Freeze must also clear it.

A successful emulator build, a STUN candidate, a TURN URL, or `TURN configured: yes` is not physical cross-network evidence. Until the steps above produce a confirmed two-phone media pass, the correct status is **built/tested only to the stated automated level; physical TURN success unverified**.
