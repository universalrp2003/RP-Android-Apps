# தமிழன் விசைப்பலகை · Tamilan Keyboard 1.10

- The bottom row is **?123 · தமிழ் · , · space · . · ↵**: the symbols key now takes the far-left key
  and the language switch sits immediately to its right — the two were exchanged, not left side by
  side, on 7 December 2026. The bottom-row pencil stays **gone**; the pencil lives at the top left,
  right after 🌐.
- The top bar is **🌐 · ✎ · ▦ · ⚙**: Android's keyboard chooser, the drawing pad, the calculator and
  settings. There is exactly one pencil on the keyboard.
- **The drawing pad now carries keyboard keys, at the far left.** Its top row starts with **⌨** (back
  to the letter keys) and **🌐** (Android's keyboard switcher), so the status line on the right — where
  "Drawing copied — paste it in WhatsApp to send it" appears — is never covered.
- **Paste sits beside Send.** Where a chat takes a picture only by pasting, the person now has the
  button for it instead of having to discover the message box's own Paste.
- **✎** opens the drawing pad: draw with your finger, then **Send**, with **Undo** and **Clear** beside
  it. There is no Done, Copy or Save on screen; a long press on the pad still offers Share or Save.
- **Send always lands somewhere you can finish.** It puts the drawing into the chat's own message box
  when that chat accepts pictures. WhatsApp's message box does not, and no keyboard can add a picture
  to one particular WhatsApp chat — Android offers only its clipboard or its share UI, whose WhatsApp
  entry is "Send to…", a new conversation. So in such a chat the drawing is **copied** and the pad
  says "Drawing copied — paste it in WhatsApp to send it", staying open with the drawing kept. Where
  no chat is involved (Play Store's search box) Android's chooser still appears, which the owner
  confirmed was correct. If nothing can take the drawing, the pad stays open and says so.
- The hand-off picture is verified to be a real PNG before the keyboard says it was sent, and it is
  served as **image/png** from one place, so a chat can no longer refuse a picture the keyboard
  claimed to have sent.
- Drawings are never recognised as text, so a doodle cannot become the wrong word, and it works in
  any language. The keyboard still has **no internet permission**, no telemetry and no typing
  history; the single hand-off picture is deleted when the keyboard closes.
- This build passed unit tests, lint, the embedded-copy check and the Android 8.1 / Android 15
  emulator checks (signed upgrade, swapped keys, pad keyboard keys, Send, landscape).
  Update without uninstalling or clearing data.

## தமிழ்

- கீழ் வரிசை இனி: **?123 · தமிழ் · , · space · . · ↵**. இரு விசைகளும் இடம் மாற்றப்பட்டன: `?123`
  இடது ஓரத்தில், **தமிழ்** அதற்கு அடுத்து. கீழ் வரிசையின் ✎ முழுமையாக நீக்கப்பட்டது — ✎ மேல்
  இடதுபுறம், 🌐-க்கு அடுத்து மட்டுமே.
- மேல் பட்டி: **🌐 · ✎ · ▦ · ⚙**.
- **வரைவுப் பலகையில் விசைப்பலகை விசைகள் இப்போது இடது ஓரத்தில் உள்ளன**: **⌨** (எழுத்து விசைகளுக்குத்
  திரும்ப) மற்றும் **🌐** (Android விசைப்பலகை மாற்றி), வலதுபுறம் உள்ள நிலை வரி மறையாதபடி.
- **Send-க்கு அடுத்து Paste விசை**: படத்தை ஒட்டி மட்டுமே ஏற்கும் அரட்டைகளுக்கு, செய்திப் பெட்டியின்
  சொந்த Paste-ஐ தேட வேண்டியதில்லை.
- **Send** இனி நீங்கள் முடிக்கக்கூடிய இடத்தில்தான் முடியும்: அரட்டை படத்தை ஏற்றுக்கொண்டால் அதன்
  செய்திப் பெட்டிக்குள். WhatsApp செய்திப் பெட்டி படத்தை ஏற்காது; எந்த விசைப்பலகையும் ஒரு குறிப்பிட்ட
  WhatsApp அரட்டைக்குள் படத்தைச் செருக முடியாது — Android கிளிப்போர்டு அல்லது பங்கிடும் திரையை
  மட்டுமே தரும், அதில் WhatsApp-இன் "Send to…" புதிய அரட்டையைத் திறக்கும். எனவே அத்தகைய
  அரட்டையில் படம் **நகலெடுக்கப்படும்**; பலகை "Drawing copied — paste it in WhatsApp to send it"
  என்று சொல்லும், வரைவு அழியாது. அரட்டை இல்லாத இடத்தில் (Play Store தேடல்) Android தேர்வுத் திரை
  வரும் — அது சரி என்று நீங்கள் உறுதிப்படுத்தினீர்கள்.
- வரைவு எழுத்தாக அறியப்படாது; எந்த மொழியிலும் வேலை செய்யும். விசைப்பலகைக்கு **இணைய அனுமதி
  இல்லை**, கண்காணிப்பு இல்லை, தட்டச்சு வரலாறு சேமிக்கப்படாது; ஒரே படக் கோப்பு விசைப்பலகை மூடும்போது
  நீக்கப்படும்.
- யூனிட் சோதனைகள், lint, உட்பொதிக்கப்பட்ட நகல் சரிபார்ப்பு, Android 8.1 / Android 15 எமுலேட்டர்
  சோதனைகள் அனைத்தும் கடந்தன. செயலியை நீக்காமல், தரவை அழிக்காமல் புதுப்பிக்கவும்.
