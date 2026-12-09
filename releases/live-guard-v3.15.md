# Live Guard 3.15

- **The day's first news bulletin now opens with the Tamil date.** Before the first announcement of the day it says the Tamil month and day, the weekday and the fortnight, and names அமாவாசை or பௌர்ணமி when that day is one. The calendar is worked out on the phone for your saved home place — the month boundary from the Sun's entry into the rasi at sunrise, the lunar days from the actual new and full moons — so it does not go stale and does not need an update next year.
- **The rain graph is no longer drawn when nothing is expected.** A window whose every sample is 0.0 mm says there is no rain instead of drawing an empty chart. When there is rain, the graph's scale follows the window's own peak and the top of the axis is printed on the chart, so a light shower is visible and the height of a bar means the same thing from one window to the next.
- **The weather widget stays rain-only unless something threatens your saved place.** Storm rows appear only when a cyclone or deep depression is within range of that place; when a check completes with nothing in range, the widget shows rain and nothing else. A check that could not be completed still says so.
- **Cyclone announcements give the distance and the wind only.** The saved-place lead-in and the regional/local-warning disclaimer are gone from the announcement, the notification and the widget alike.
- **The status pill shows the signal percentage only.** The W letter went with the Wi-Fi reading it labelled; Wi-Fi and SIM are still two separate readings, never added together.
- **No new or removed Android permission** against 3.14.
- This candidate passed unit tests and lint. **It is not installed on a phone** — no physical-device test has been done, and the Tamil calendar line has not been heard on one. Update without uninstalling or clearing data.

## தமிழ்

- **இன்றைய முதல் செய்தி அறிவிப்பு இனி தமிழ் தேதியுடன் தொடங்கும்.** ஒவ்வொரு நாளின் முதல் அறிவிப்புக்கு முன் தமிழ் மாதமும் நாளும், வாரமும், பக்குவமும் சொல்லப்படும்; அன்று அமாவாசை அல்லது பௌர்ணமி என்றால் அதுவும் சொல்லப்படும். இந்த நாட்காட்டி உங்கள் சேமித்த வீட்டு இடத்திற்காக ஃபோனிலேயே கணக்கிடப்படுகிறது — மாதத் தொடக்கம் சூரியன் ராசியில் நுழையும் நேரத்திலிருந்தும், சந்திர நாட்கள் உண்மையான அமாவாசை, பௌர்ணமி நேரங்களிலிருந்தும் — எனவே இது பழையதாகாது; அடுத்த ஆண்டுக்கு புதுப்பிப்பும் தேவையில்லை.
- **மழை இல்லாதபோது வரைபடம் வரையப்படாது.** எல்லா மாதிரிகளும் 0.0 மி.மீ ஆக இருக்கும் நேரத்தில் காலி வரைபடத்திற்குப் பதிலாக மழை இல்லை என்று சொல்லும். மழை இருக்கும்போது வரைபடத்தின் அளவு அந்த நேரத்தின் உச்ச மதிப்பைப் பொறுத்து இருக்கும்; அளவின் மேலெல்லை வரைபடத்திலேயே காட்டப்படும், எனவே சிறு தூறலும் தெரியும்.
- **சேமித்த இடத்திற்கு ஆபத்து இல்லாதபோது விட்ஜெட் மழையை மட்டும் காட்டும்.** புயல் அல்லது ஆழ்ந்த காற்றழுத்தத் தாழ்வு அந்த இடத்திற்கு அருகில் இருக்கும்போது மட்டுமே புயல் வரிகள் தோன்றும்; சரிபார்ப்பு முடிந்து எதுவும் அருகில் இல்லை என்றால் மழை மட்டுமே. சரிபார்ப்பு முடியவில்லை என்றால் அது இன்னும் தெரிவிக்கப்படும்.
- **புயல் அறிவிப்பு இனி தூரத்தையும் காற்றின் வேகத்தையும் மட்டும் சொல்லும்.** சேமித்த இடத்தின் பெயர் முன்னுரையும், உள்ளூர் அறிவிப்பு பற்றிய விளக்கவுரையும் அறிவிப்பு, நோட்டிபிகேஷன், விட்ஜெட் ஆகிய மூன்றிலிருந்தும் நீக்கப்பட்டுள்ளன.
- **நிலைக் குறிக்கான மிதப்புப் பட்டி இனி சிக்னல் சதவீதத்தை மட்டும் காட்டும்.** வைஃபை வாசிப்புடன் இருந்த W எழுத்து நீக்கப்பட்டது; வைஃபையும் சிம்மும் இன்னும் தனித்தனி வாசிப்புகள், ஒருபோதும் கூட்டப்படுவதில்லை.
- 3.14-ஐ ஒப்பிடும்போது ஆண்ட்ராய்டு அனுமதிகள் எதுவும் சேர்க்கப்படவில்லை, நீக்கப்படவில்லை.
- இந்த வேட்பாளர் யூனிட் சோதனைகளையும் lint-ஐயும் கடந்தது. **இது உண்மையான கைபேசியில் நிறுவப்படவில்லை**; தமிழ் நாட்காட்டி வரி கைபேசியில் கேட்கப்படவில்லை. செயலியை நீக்காமல், தரவை அழிக்காமல் புதுப்பிக்கவும்.
