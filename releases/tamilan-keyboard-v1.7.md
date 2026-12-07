# தமிழன் விசைப்பலகை · Tamilan Keyboard 1.7

- The bottom row now matches the owner's drawing from the phone: **தமிழ் · ?123 · , · space · . · ↵**.
  The language switch owns the left edge, `?123` sits in the place the language key had, and the
  bottom-row pencil is **gone** — the pencil lives at the top left, right after 🌐.
- The top bar is **🌐 · ✎ · ▦ · ⚙**: Android's keyboard chooser, the drawing pad, the calculator and
  settings. There is exactly one pencil on the keyboard.
- **✎** opens a drawing pad inside the keyboard: draw with your finger, then **Send**, with **Undo**
  and **Clear** beside it. There is no Done, Copy or Save on screen; a long press on the pad still
  offers Share or Save for a drawing you want to keep.
- **Send** now always takes the picture somewhere visible. It puts the drawing into the chat's own
  message box when that chat accepts pictures (a chat that accepts neither pictures nor paste falls
  back to Android's share sheet, with the picture also left on the clipboard). If nothing can take
  it, the pad stays open with the drawing and says so — it no longer closes and drops back to the
  letter keys, which is what 1.6 looked like on the owner's phone on 6 December 2026.
- Drawings are never recognised as text, so a doodle cannot become the wrong word, and it works in
  any language. The keyboard still has **no internet permission**, no telemetry and no typing
  history; the single hand-off picture is deleted when the keyboard closes.
- This build passed unit tests, lint, the embedded-copy check and the Android 8.1 / Android 15
  emulator checks (signed upgrade over 1.5, bottom row, globe order, pad → Send, landscape).
  Update without uninstalling or clearing data.

## தமிழ்

- கீழ் வரிசை இனி: **தமிழ் · ?123 · , · space · . · ↵**. மொழி விசை இடது ஓரத்தில்; `?123` மொழி
  விசை இருந்த இடத்தில்; கீழ் வரிசையின் ✎ விசை முழுமையாக நீக்கப்பட்டது — ✎ இப்போது மேல் இடதுபுறம்,
  🌐-க்கு அடுத்து மட்டுமே.
- மேல் பட்டி: **🌐 · ✎ · ▦ · ⚙**. விசைப்பலகையில் ஒரே ஒரு ✎ மட்டுமே.
- **✎** வரைவுப் பலகையைத் திறக்கும்: விரலால் வரைந்து **Send** அழுத்தவும்; **Undo**, **Clear**
  அருகில் உள்ளன. Done, Copy, Save என்ற விசைகள் திரையில் இல்லை; வைத்துக்கொள்ள வேண்டிய படத்திற்கு
  பலகையை நீண்ட நேரம் அழுத்தினால் Share அல்லது Save கிடைக்கும்.
- **Send** இனி படத்தை எப்போதும் ஏதோ ஒரு வழியில் சேர்த்து விடும்: அரட்டை படத்தை ஏற்றுக்கொண்டால்
  அதன் செய்திப் பெட்டிக்குள்; இல்லாவிட்டால் Android பங்கிடும் திரை திறக்கும், படம் கிளிப்போர்டிலும்
  இருக்கும். எந்தச் செயலியும் ஏற்கவில்லை என்றால் பலகை மூடாமல், வரைவு அழியாமல், காரணத்தைக்
  காட்டும் — 6 டிசம்பர் 2026 அன்று கைபேசியில் "Send அழுத்தினால் பலகை மூடி எழுத்து விசைகள் வருகிறது"
  என்ற பிழை இனி இல்லை.
- வரைவு எழுத்தாக அறியப்படாது; எந்த மொழியிலும் வேலை செய்யும். விசைப்பலகைக்கு **இணைய அனுமதி
  இல்லை**, கண்காணிப்பு இல்லை, தட்டச்சு வரலாறு சேமிக்கப்படாது; ஒரே படக் கோப்பு விசைப்பலகை மூடும்போது
  நீக்கப்படும்.
- யூனிட் சோதனைகள், lint, உட்பொதிக்கப்பட்ட நகல் சரிபார்ப்பு, Android 8.1 / Android 15 எமுலேட்டர்
  சோதனைகள் (1.5 மேல் கையொப்பமிட்ட புதுப்பிப்பு, கீழ் வரிசை, 🌐 வரிசை, வரைந்து Send, கிடைமட்டத்
  தோற்றம்) அனைத்தும் கடந்தன. செயலியை நீக்காமல், தரவை அழிக்காமல் புதுப்பிக்கவும்.
