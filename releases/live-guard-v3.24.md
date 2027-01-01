# Live Guard 3.24

The daily price alerts reached phones with nothing to show. Opening the price screen listed no numbers at all until you pressed "Refresh now", and every row that did arrive printed the rupee sign twice — `₹107.74 ₹/L`. Both came from one line of reading: the parser rebuilt the JSON array it had just parsed through a second `JSONArray(…)` constructor, and Android's own `org.json` resolves that call to a copy of an empty list rather than to the items, so a file that parses perfectly on a desk computer arrived on the phone as "no prices". Rows read `₹107.74 /L` now, the number owning the sign and the unit owning the quantity, and the screen fetches by itself the first time you open it and again whenever the cached numbers have gone stale. "Refresh now" stays for the moment you want an answer this second.

A market that published nothing today — gold on a holiday, a vegetable a mandi has not listed — shows an em dash instead of a date of "null". A JSON null is not a number and not a date, and on the phone it used to be read as the four-letter word, which looked exactly like a broken feed. A price this build does not have is never announced and never read out as zero.

The screen's "Preview speech" button asked the evening briefing's question, which is about gold and silver only. On a morning when petrol had crossed its line the button reported "nothing big enough to speak today" while the briefing already had a sentence ready. It now checks every category you left switched on — fuel, gold and silver, rice and vegetables — and it still does not mark anything as said, so previewing never costs you the announcement.

On the side that writes the price file: gold and silver are published as rupees per gram, but the quoted pages sell gold per 10 g and silver per 1 kg, so a correct quote fell outside this file's per-gram range and was discarded as a mis-parse. Those figures are converted before they are checked, and BankBazaar's Tamil Nadu pages are a second source for the days IBJA is shut. A price written without cents — `₹45`, `₹73,000` — matched the number pattern not at all, which is why one vegetable came back empty every single day; whole rupees are read now. Small onion has a second market page and accepts the four spellings Koyambedu uses for it.

Two Tamil names were spelled wrong, and both of them are read aloud: உருளைக்கிழங்கு for potato, and சின்ன வெங்காயம் for small onion.

Update without uninstalling or clearing data — your saved place, learned schedule, voice choice and read history all stay. Physical testing: these bytes were not installed on a phone.

## தமிழ்

தினசரி விலை எச்சரிக்கைகள் செல்போனில் காட்ட ஒன்றுமில்லாமல் வந்தன. விலைத் திரையைத் திறந்தால் "இப்போது புதுப்பி" என்பதை அழுத்தும் வரை விலைகளே பட்டியலிடப்படவில்லை; வந்த ஒவ்வொரு வரிசையிலும் ரூபாய் குறி இரண்டு முறை தெரிந்தது — "₹107.74 ₹/L". இருந்த பிழை ஒரு வரியில் தான்: படித்த JSON வரிசையை இரண்டாவது முறையாக `JSONArray(…)` வழியாக மாற்றியதில், கணினியில் சரியாகப் படிக்கப்படும் கோப்பு செல்போனில் "விலை இல்லை" என்றாகியது — Android-இன் சொந்த `org.json` அந்த அழைப்பை காலியான பட்டியலாக எடுக்கும். இப்போது வரிசைகள் "₹107.74 /L" என்றே தெரியும்; குறி எண்ணோடு, அளவு அலகோடு. திரையை முதல் முறை திறக்கும்போதும், சேமித்த எண்கள் பழையதாகும்போதும் செயலியே தானாகப் புதுப்பிக்கும்; "இப்போது புதுப்பி" பொத்தானும் போதும்.

இன்று வெளியிடாத சந்தை — விடுமுறையில் தங்கம், சந்தையில் பட்டியலிடாத ஒரு காய்கறி — "null" என்ற தேதியுடன் அல்ல, "—" என்ற குறிகளுடன் தெரியும். இல்லாத எண் இல்லாததாகவே இருக்கும்; பூஜ்ஜியமாகப் படிக்கப்படாது, இன்றைய விலையாகச் சொல்லப்படாது.

திரையின் "குரல் முன்னோட்டம்" பொத்தான் மாலை அறிக்கையின் பட்டியலை — தங்கம், வெள்ளி மட்டுமே — தான் கேட்கும். காலை நேரத்தில் பெட்ரோல் குறியீட்டைத் தாண்டியிருந்தால், அறிக்கை சொல்லத் தயாராக இருந்தும் பொத்தான் "சொல்ல ஒன்றுமில்லை" என்றது. இப்போது நீங்கள் இயக்கிய மூன்று பிரிவுகளையும் பார்க்கும்; முன்னோட்டம் பார்ப்பது எச்சரிக்கையின் இடத்தைப் பிடிக்காது.

விலைக் கோப்பை எழுதும் பக்கம்: தங்கம், வெள்ளி ஆகியவை ஒரு கிராமுக்கு என்றே வெளியாகும்; ஆனால் ஊடகங்கள் தங்கத்தை 10 கிராமுக்கும் வெள்ளியை 1 கிலோவுக்கும் தான் காட்டும். அந்தச் சரியான எண்கள் இந்தக் கோப்பின் கிராம் வரம்பைத் தாண்டி "தவறான படிப்பு" என்று நிராகரிக்கப்பட்டன. இப்போது முதலில் அலகு மாற்றி, பிறகு சரிபார்க்கப்படும்; IBJA மூடியுள்ள நாட்களில் BankBazaar தமிழ்நாடு பக்கங்கள் மாற்று ஊடகம். காசு இல்லாத விலை — "₹45", "₹73,000" — எண் வடிவில் சேராது; ஒரு காய்கறி ஒவ்வொரு நாளும் காலியாக வந்த காரணம் அது. இப்போது முழு ரூபாய்களும் படிக்கப்படும். சின்ன வெங்காயத்துக்கு இரண்டாவது சந்தைப் பக்கமும், கோயம்பேடு அதை எழுதும் நான்கு வழிகளும் சேர்க்கப்பட்டுள்ளன.

இரண்டு தமிழ்ப் பெயர்கள் தவறாக எழுதப்பட்டிருந்தன; இரண்டும் படிக்கப்படுபவை: உருளைக்கிழங்கு, சின்ன வெங்காயம்.

செயலியை நீக்காமல், தரவை அழிக்காமல் புதுப்பிக்கவும் — சேமித்த இடம், கற்ற நேர அட்டவணை, குரல் தேர்வு, படித்த பதிவு அனைத்தும் தங்கும். கைபேசியில் இன்னும் சோதிக்கப்படவில்லை.
