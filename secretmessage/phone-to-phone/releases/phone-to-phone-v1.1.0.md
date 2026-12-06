# Phone to Phone 1.1.0

Video calls, calls you can answer like a phone call, bigger attachments, longer voice messages, and a
button that says how the two phones are actually connected.

## What is new

- **Video calls.** Tap the camera icon in an open, verified chat. The other person must accept, the
  front camera starts only after the secure connection is up, and you can switch camera, mute or hang
  up. Both phones need camera permission; it is asked for only when you start or accept a video call.
- **Incoming requests appear over whatever is on screen.** A request from a remembered phone now shows
  a full-screen Answer / Decline screen on top of the lock screen or another app, like a phone call.
  You no longer have to open the app and find the chat first. The safety-code check still happens
  inside the chat after you answer, and it is a step you can complete, not a blocked dialog.
- **File attachments up to 64 MB** (was 8 MB).
- **Voice messages up to 5 minutes** (was 1 minute). They stay private to the chat and are discarded
  when the chat ends; a draft never sends itself.
- **No per-message "receive?" tap.** The switch above the chat is now the standing permission, as in
  WhatsApp. While *File and voice message transfers* is on, a file or voice message from the verified
  phone in this chat is received automatically. Turning the switch off declines.
- **Messages arrive without opening the chat.** A message or voice message that reaches your phone
  while the chat is closed now shows a notification instead of being counted and dropped. Opening it
  puts you in the chat with the message there. The notification says how many arrived and how long
  they will last; it never shows the words on the lock screen.
- **Unread messages disappear after 5 minutes.** If nobody opens a message within 300 seconds it is
  removed from *both* phones, and the chat says so: *"Your unread message was removed after 5
  minutes."* A message is never removed without an explanation, so a gap never looks like a bug.
- **Receipts, like WhatsApp.** One tick means sent and not yet received, two ticks means received,
  and two blue ticks means read. The countdown still runs beside them, because a tick cannot tell you
  how many seconds are left. A tick never turns into two just because time passed — only the other
  phone can confirm that it received the message.
- **Chat calls ring continuously.** A message alerting once and a call ringing until you answer are
  two different things, so they are two different notification channels. A call rings, shows Answer
  and Decline, and can be answered or declined from the lock screen. Declining stops the ringing.
- **A connection check** (network icon in the chat header). It shows which path the chat took (same
  Wi-Fi or the Internet relay), how long the relay took, whether the other phone is reachable right
  now, and whether voice or video last found a media path. Reachability is re-checked every 20
  seconds while the screen is open, so you can watch a phone come back online.

## Please read this before testing

Messages and calls use **different paths**. A chat arriving proves the relay and the secure session
work; it proves nothing about whether a voice or video call will connect. Voice and video use STUN
only, with no paid TURN relay, so a strict carrier or office firewall can block calls while messages
work perfectly. The new connection check says this on screen rather than leaving you to guess.

## What has not been tested

This version has **not** been built or installed on a phone yet. It was written in an environment
without a JDK, so the first compile is the CI candidate run, and the first real test is a two-phone
call. Treat it as an unverified candidate until both exist.

Specifically untested: video actually appearing on both phones, the full-screen surface appearing over
another app and over the lock screen, a 64 MB transfer completing, a 5-minute voice message, the
continuous call ringtone on a real phone's audio stack, a message arriving while the app is fully
closed (the app holds it in memory only — if Android kills the app first, there is nothing to
recover), and the 300-second removal being seen on both phones at the same time.

## Install notes

Same package as 1.0.0 (`com.rpideas.phonetophone`), same signing key, so it installs over 1.0.0 and
keeps your data. Camera permission is new and is requested the first time you use video.
