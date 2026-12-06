# Phone to Phone 1.3.2

This release is about the **Connection check** screen: it no longer fills the screen with
paragraphs, it says which network the phone is actually using, and every address now names the
company that owns it.

## Less to scroll past

The same explanation used to appear three times: once under the drawing, once in the "How the two
phones are connected" card, and once in "What is used on each hop". Now:

- The **route** is drawn as before, one box per hop, but each box shows only the name and the
  addresses on it. The sentences are gone from the boxes.
- **The arrow** between hops shows just the protocol (`TLS 1.3 · WebSocket`), not the whole
  cipher-suite name on every hop.
- Everything else — the full MLS suite, the storage rules, the TLS handshake fields, the timing
  facts, what to try — is in one drop-down called **"Every detail, in full"**. Nothing was deleted;
  it moved.

## Which network is really in use

Switching between Wi-Fi and mobile data used to leave the screen showing both, which looked like a
bug. It was not: Android keeps the other interface up with its address. The screen now opens with a
sentence naming the network carrying traffic, its interface, and the other one as standing by:

> Android is sending traffic over mobile data (rmnet_data1). Wi-Fi is also up but not in use. That is
> why more than one address is listed: an unused interface keeps its address.

It also shows the Wi-Fi network name and the mobile carrier name, read from Android itself.

## Who owns each address

Every address the screen can show is now answered with a company and the evidence for it:

- **Airtel, Jio, BSNL, Vodafone Idea** — from the address blocks registered to them, and the SIM's
  own operator name.
- **Cloudflare** — the relay and one of the two STUN servers.
- **Google** — the second STUN server and its public DNS.
- **NextDNS** — the private resolver this phone was handed.
- **Your own Wi-Fi router** — for a private address, because no company is in that path at all. A
  `100.x` address says "your carrier's own private network (CGNAT)" instead.
- **"owner not reported by this phone"** — where no reverse name came back and the block is not one
  this app knows. A named owner that is wrong would be worse than this.

The line says how it decided: a published address block, a reverse DNS name, or neither. Nothing is
sent to a lookup service: the direction is always the phone asking, never the phone reporting who it
talks to.

## Kept from 1.3.1

One notification sound per message, the camera switch in the chat control row, the tighter chat
layout, and the explanations behind the drop-down on the chat screen.

## Installing

Same signing key as 1.3.0 and 1.3.1, so it installs straight over them. `versionCode` 6.
