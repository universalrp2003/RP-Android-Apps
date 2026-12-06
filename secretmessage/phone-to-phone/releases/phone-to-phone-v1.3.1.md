# Phone to Phone 1.3.1

Fixes reported after testing 1.3.0 on two phones. The app, its package
(`com.rpideas.phonetophone`) and the signing certificate are unchanged, so it installs
straight over 1.3.0 without losing anything.

## One sound per message

- A message used to make **two** sounds: Android's own notification sound from the app's message
  channel, plus the app's chosen tone. The message channel is now **silent**, and the tone you
  chose in Settings is the only sound, played for every arrival. A phone with notifications
  switched off still hears it, and so does a television.
- A message no longer vibrates as well; vibration belongs to a call.

## Less empty space in the chat

- The wide bands above and below the header are gone: the header, the four controls and the
  messages now sit close together, so more of the conversation fits on the screen.
- **Screenshots allowed on this phone** is no longer a line of its own. The camera icon is the
  fourth item on the row with the file, call and sound switches — it stays lit when capture is
  allowed and dims when it is not, and a screen reader still says the sentence in full.

## Explanations moved into one drop-down

- The four paragraphs above the phone list (call behaviour, background microphone, status
  timing) are now one line: **How calling and status work**. Tap it and the same sentences open;
  tap again and they fold away. Nothing was removed, and the list now starts near the top of the
  screen.

## Kept from the 1.3.0 fixes

- Voice notes: a quick press-and-release no longer loses the recording, a successful send is
  acknowledged, and a double release cannot queue the same note twice.
- Home with a chat open no longer ends the chat silently. A chat is only ended when the other
  phone is positively reported gone for three minutes, and only with **Start on restart** on.
- A remembered phone without a doorbell still opens something instead of ignoring the tap.
- **Freeze** stops the app completely until it is turned off; **Start on restart** brings it back
  and is only usable while Freeze is off.

## Installing

1. Install over 1.3.0. Both phones must run the same version.
2. One chat at a time is still the rule. If a chat will not open, end the open one first — the app
   now says so in words instead of doing nothing.
