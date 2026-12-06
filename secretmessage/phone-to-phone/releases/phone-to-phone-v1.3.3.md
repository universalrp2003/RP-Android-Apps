# Phone to Phone 1.3.3

Four fixes from your report, plus one that was hiding behind a shared control.

## A picture or a file now opens where you expect

Tapping a file you received opens it in **whatever app this phone already uses**: the gallery for a
picture, the video player for a video, a reader for a PDF, an APK's own installer page for an APK.
That is WhatsApp's behaviour, and it is now this app's too.

- The chat row says **"Tap to open in this phone's own viewer"** once a file has fully arrived.
- Only a **complete** file can be opened. A half-arrived one is never handed to a viewer that would
  show it as broken.
- The file is given to that one app, **read-only, for that one file**. No storage permission is
  asked for, and no other file of this app's is reachable.
- If this phone has no app that can open that kind of file, the chat says so in words instead of
  nothing happening.

## Phone to Phone now appears in the Share sheet

Your screenshot showed Android's share sheet with no Phone to Phone row. It is there now, for
**text**, **pictures**, **video**, **audio** and **files** — one at a time or several at once.

- A **file shared while a chat is open** goes straight into that chat and is offered to the other
  phone, exactly as if you had picked it with the attach button.
- A **file shared with no chat open** cannot be sent, because nothing is stored on a server. The
  screen says to start or open a chat first, so the file is never silently lost.
- **Text shared** that contains an invite becomes the invite, ready for "Join this chat".

## The Connection check now answers "which network am I on?"

You switched from Wi-Fi to mobile data and the screen still said Wi-Fi. Both interfaces really were
up — Android keeps the old one alive with its address — but the screen never said which one was
carrying your traffic. Now it opens with one sentence:

> Android is sending ordinary traffic over mobile data (rmnet_data1 · 100.99.40.211). Wi-Fi (wlan0 ·
> 192.168.10.100) is also up. No chat is open, so nothing has picked a network yet.

and, when a chat is open, it says what the chat does about the switch: a same-Wi-Fi chat stays on
that Wi-Fi, a relay chat moves with you.

## One real map instead of a phone floating in space

The route is drawn the way it actually runs: **this phone → your Wi-Fi router or mobile network →
the DNS resolver → the Cloudflare relay → the other phone**, with the real address and the company
that owns each hop, and one arrow per hop. The duplicate "DNS (other side)" box is gone; the second
DNS answer is a different address of the same name, not a second place.

## Every address still names its owner

Airtel, Jio, BSNL, Vodafone Idea, Cloudflare, Google, NextDNS, Quad9, OpenDNS and AdGuard are named
from published address blocks and the names the phone's own resolver answers. Where nothing is
known, the line says **"owner not reported by this phone"** — an honest gap rather than a guess.

## Less text in Settings

The paragraph you circled about background notifications, Calculator mode and Xiaomi Autostart is
now one short line with an arrow: **"Why a notification appears, and the Xiaomi step"**. Tap it and
the same two sentences appear, in full. Nothing was deleted.

## Kept from earlier releases

One notification sound per message, the camera switch in the chat control row, the tighter chat
layout, the calling explanation behind a drop-down, and everything in 1.3.0 and 1.3.2.

## Installing

Same signing key as 1.3.0 through 1.3.2, so it installs straight over them. `versionCode` 7.

<!-- publisher fix note -->
