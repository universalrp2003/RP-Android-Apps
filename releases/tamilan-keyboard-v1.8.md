# தமிழன் விசைப்பலகை · Tamilan Keyboard 1.8

- The bottom row now matches the owner's drawing from the phone: **தமிழ் · ?123 · , · space · . · ↵**.
  The language switch owns the left edge, `?123` sits in the place the language key had, and the
  bottom-row pencil is **gone** — the pencil lives at the top left, right after 🌐.
- The top bar is **🌐 · ✎ · ▦ · ⚙**: Android's keyboard chooser, the drawing pad, the calculator and
  settings. There is exactly one pencil on the keyboard.
- **✎** opens a drawing pad inside the keyboard: draw with your finger, then **Send**, with **Undo**
  and **Clear** beside it. There is no Done, Copy or Save on screen; a long press on the pad still
  offers Share or Save for a drawing you want to keep.
- **Send stays in the chat you drew in.** It puts the drawing into that chat's own message box when
  the chat accepts pictures; otherwise it hands the drawing to that same app, so WhatsApp and similar
  apps add it to the chat that is already open. Only when no chat is involved (a search box, a
  browser page) does Android's share chooser appear — the behaviour the owner approved in Play Store
  on 7 December 2026. The picture is also left on the clipboard, and if nothing at all can take it
  the pad stays open with the drawing and says so, instead of closing back to the letter keys.
- The hand-off picture is now verified to be a real PNG before the keyboard says it was sent, and the
  keyboard serves it as **image/png** from one place, so a chat can no longer refuse a picture the
  keyboard claimed to have sent.
- Drawings are never recognised as text, so a doodle cannot become the wrong word, and it works in
  any language. The keyboard still has **no internet permission**, no telemetry and no typing
  history; the single hand-off picture is deleted when the keyboard closes.
- This build passed unit tests, lint, the embedded-copy check and the Android 8.1 / Android 15
  emulator checks (signed upgrade, bottom row, globe order, pad → Send, landscape).
  Update without uninstalling or clearing data.

## தமிழ்

- கீழ் வரிசை இனி: **தமிழ் · ?123 · , · space · . · ↵**. மொழி விசை இடது ஓரத்தில்; `?123` மொழி
  விசை இருந்த இடத்தில்; கீழ் வரிசையின் ✎ விசை முழுமையாக நீக்கப்பட்டது — ✎ இப்போது மேல் இடதுபுறம்,
  🌐-க்கு அடுத்து மட்டுமே.
- மேல் பட்டி: **🌐 · ✎ · ▦ · ⚙**. விசைப்பலகையில் ஒரே ஒரு ✎ மட்டுமே.
- **✎** வரைவுப் பலகையைத் திறக்கும்: விரலால் வரைந்து **Send** அழுத்தவும்; **Undo**, **Clear**
  அருகில் உள்ளன. Done, Copy, Save என்ற விசைகள் திரையில் இல்லை; வைத்துக்கொள்ள வேண்டிய படத்திற்கு
  பலகையை நீண்ட நேரம் அழுத்தினால் Share அல்லது Save கிடைக்கும்.
- **Send இனி நீங்கள் வரைந்த அரட்டையிலேயே இருக்கும்**: அரட்டை படத்தை ஏற்றுக்கொண்டால் அதன் செய்திப்
  பெட்டிக்குள் நேராக; இல்லாவிட்டால் அதே செயலியின் படத் திரைக்கு. அரட்டை இல்லாத இடத்தில் (தேடல்
  பெட்டி) மட்டுமே Android பங்கிடும் திரை வரும் — 7 டிசம்பர் 2026 அன்று Play Store-இல் நீங்கள்
  சரி என்று சொன்ன அதே நடத்தை. படம் கிளிப்போர்டிலும் இருக்கும்; எந்தச் செயலியும் ஏற்கவில்லை என்றால்
  பலகை மூடாமல், வரைவு அழியாமல், காரணத்தைக் காட்டும்.
- வரைவு எழுத்தாக அறியப்படாது; எந்த மொழியிலும் வேலை செய்யும். விசைப்பலகைக்கு **இணைய அனுமதி
  இல்லை**, கண்காணிப்பு இல்லை, தட்டச்சு வரலாறு சேமிக்கப்படாது; ஒரே படக் கோப்பு விசைப்பலகை மூடும்போது
  நீக்கப்படும்.
- யூனிட் சோதனைகள், lint, உட்பொதிக்கப்பட்ட நகல் சரிபார்ப்பு, Android 8.1 / Android 15 எமுலேட்டர்
  சோதனைகள் (1.5 மேல் கையொப்பமிட்ட புதுப்பிப்பு, கீழ் வரிசை, 🌐 வரிசை, வரைந்து Send, கிடைமட்டத்
  தோற்றம்) அனைத்தும் கடந்தன. செயலியை நீக்காமல், தரவை அழிக்காமல் புதுப்பிக்கவும்.
