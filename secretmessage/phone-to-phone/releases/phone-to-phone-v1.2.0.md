# Phone to Phone 1.2.0

A conversation you can come back to, messages that end when you said they would, and a delete that
works on both phones.

## What is new

- **You choose how long a message lasts.** 1, 2, 3, 4 or 5 minutes, 6 hours, 1 day or 7 days — or
  your own number of minutes. Six hours is the default. Both phones use the same one, so you and the
  other person always agree on when something disappears.
- **Delete for both phones, in one tap.** Long-press any message and it is gone — no "are you
  sure?" step. The text, the voice note and any file that came with it all go, on both phones.
- **A delete still works if the other phone is offline.** Your copy goes immediately. If the other
  phone cannot be reached, the instruction is kept encrypted on your phone and sent the moment the
  two phones next connect — the other copy is then deleted too, and only then is your side's queue
  cleared. Until it is delivered, the chat says `🗑 deleted here · sending to the other phone`
  instead of claiming the job is finished.
- **Received voice messages and files are kept.** They survive closing the app, so a voice note you
  received yesterday can still be played today. Each one expires on the lifetime you set.
- **Everything kept is encrypted on your phone.** Conversations and received files are sealed with a
  key that lives in this phone's secure hardware (the Android Keystore) and cannot be read out, even
  by this app. Nothing is uploaded or backed up: the app excludes its own storage from Android
  backup and phone-to-phone transfer.
- **Android TV now works.** The owner installed 1.2.0 on an Android TV and everything worked
  except that nothing ever alerted — no sound and no window. A television has no notification shade,
  so a notification is not a lesser way to alert someone there; it is no way at all. Now:
  a call rings through a media player on a stream a TV actually has, a call takes over the whole
  screen inside the app instead of relying on a notification to open it, the screen is woken and
  kept awake while it rings, and a message that cannot be notified is still announced with a sound.
- **The chat is symbols, not sentences.** The owner's rule for this release: the app must not read
  like a page of text. The connection strip that used to be a two-line card is now a coloured dot
  and one word. A removed message shows a glyph and a few words (`⌛ unread message removed`) rather
  than a sentence, and send failures read `⚠︎ too large · remove a drawing`. Nothing was lost for
  someone using a screen reader: every shortened line keeps its full sentence in the spoken label.
- **Saving to Downloads is now manual.** Tap Save and the file goes to your Downloads folder, where
  any other app can open, view or edit it. Nothing is copied there automatically any more, because a
  file outside the app is readable by every other app you have installed.

## There is no "off" switch, and only saved files survive

You asked for the timer on/off. There is no honest version of "off": if one phone keeps a message
forever while the other phone dropped it, the two of you no longer agree on what exists. So instead
of an off switch there is a visibly long maximum — **7 days** — that you pick on purpose.

**Only a file you save to Downloads survives.** Everything else — messages, voice notes, received
files — disappears when its lifetime ends or when either of you deletes it. Nothing is kept "just in
case". If you want something to last, save it to Downloads, where it becomes a normal file and this
app makes no promises about it at all.

## Please read this before testing

**This is the biggest change in how the app handles your data, and it reverses an earlier promise.**
Until 1.1.0 nothing was ever written to disk. Now a conversation is saved, encrypted, on your phone.
That is what makes history, playback and delete-for-both possible at all — but it means the honest
description of this app is now "kept securely on your phone, not visible to other apps", not "never
stored". If you preferred the old behaviour, say so; it is a real trade, not a detail.

Two limits worth knowing now rather than discovering later:

- **Encrypted, not invulnerable.** The key is protected by the phone's Keystore, which is a real
  hardware boundary on most devices. On a rooted phone, or with the screen unlocked and the app
  open, someone determined can still read what is on screen. Encryption protects the files at rest,
  not against a person already using your unlocked phone.
- **Delete-for-both reaches the other phone when it next connects.** Your copy is removed
  immediately and always. The other phone learns about it as soon as the two phones next talk —
  including in the background, if *Ready for chats* is on. The one gap that cannot be closed: if the
  other phone never comes back online before the message's own lifetime runs out, the deletion is
  not delivered and the message simply expires there instead. Both outcomes end the same way, but
  the confirmation you would have received never arrives.

## What has not been tested

This version has **not** been built or installed on a phone yet. It was written in an environment
without a JDK, so the first compile is the CI candidate run, and the first real test is two phones.

Specifically untested: encrypted records actually being written and read back on a real device, the
Keystore key surviving a reboot, a stored voice note playing back after the app was closed,
delete-for-both arriving on the second phone, the 7-day lifetime, and the custom-minutes field.

**The TV fixes have not been rebuilt and re-tested on the TV yet.** They were written in response to
that report, and the honest test is installing this build on the same television and calling it from
a phone. What is certain from the report is that the old build could not have alerted there: it
returned before ringing when notifications were unavailable, and a TV cannot have notifications.

**The offline delete sync is the least-tested part of this release.** It is built on the same relay
connection that already delivers chat requests in the background, and the queue logic is covered by
JVM tests — but "the other phone was off, then came back, and the deletion arrived" has not been
run on two real phones. Treat that specific path as unproven until it has.

## The build that produced this candidate

This is the first 1.2.0 build that compiled, and the fact that it took five attempts is itself worth
recording: the app had never been compiled before, so sixteen compile errors and three stale
expectations accumulated behind the source-only test suite.

- Run [47490937096](https://github.com/universalrp2003/RP-Android-Apps/actions/runs/47490937096),
  all steps green.
- Signed candidate: 78,481,435 bytes,
  SHA-256 `8885c7401cf3e49387b7fdc3f5320168f4e96f7700ffd2aa921658e21820a634`.
- Debug build: 84,483,354 bytes, SHA-256 `092f5185…fb19`.
- Instrumentation on an Android 15 emulator: 134 tests in 36 classes, 0 failures.
- The Secret Message 1.2.0 release APK from the same run is byte-identical across three consecutive
  runs (SHA-256 `271e8104…336b`), so the build is reproducible.

What the compile fixes were, since they matter for anyone reading the diff: a missing import that
turned into eight misleading errors, a helper imported from the wrong module (product cannot depend
on the app), four constants and imports that were never written, an array addition that does not
compile, a composable called outside composition, and a lock-screen answer that was asserted in a
test but never actually implemented.
