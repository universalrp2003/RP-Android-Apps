# Live Guard 3.13

- Rain graphs in the app, weather widget and expanded alert now use a consistent absolute scale rather than making the highest sample fill the chart. Light is below 2.5, medium 2.5–7.5 and heavy 7.5 mm/h or higher. Bars above 10 mm/h are capped; the actual peak is shown. These are approximate display categories, not official warnings.
- Weather widgets request forecast updates automatically while weather watch is enabled. Android may delay background work because of battery restrictions, connectivity or device settings; expired data is not presented as fresh. Samples are not interpolated, so missing intervals are not dry weather. Providers can report different values.
- The signed update was checked with unit tests, lint and Android 15 emulator tests including synthetic charts and an in-place upgrade from 3.12. Automatic real-world weather delivery and this exact APK have not been tested on a physical phone. Update without uninstalling or clearing data.

## தமிழ்

- செயலி, வானிலை விட்ஜெட், விரிவாக்கிய அறிவிப்பு மழை வரைபடங்கள் இனி ஒரே அளவைப் பயன்படுத்தும். குறைவு 2.5-க்கு கீழ், நடுத்தரம் 2.5–7.5, அதிகம் 7.5 mm/h மற்றும் அதற்கு மேல். 10-க்கு மேலான பட்டிகள் வரம்பிடப்படும்; உண்மையான அதிகபட்ச மதிப்பு காட்டப்படும். இவை தோராயமான காட்சி வகைகள்; அதிகாரப்பூர்வ எச்சரிக்கைகள் அல்ல.
- வானிலை கண்காணிப்பு இயக்கப்பட்டிருக்கும்போது விட்ஜெட் தானாக முன்னறிவிப்பைப் புதுப்பிக்க முயற்சிக்கும். மின்கலக் கட்டுப்பாடுகள், இணையம் மற்றும் சாதன அமைப்புகளால் Android தாமதிக்கலாம்; காலாவதியான தரவு புதியதாகக் காட்டப்படாது. மாதிரிகள் இல்லாத இடைவெளி மழையில்லாததாகக் கருதப்படாது.
- Android 15 எமுலேட்டரில் செயற்கை வரைபடங்கள் மற்றும் 3.12-லிருந்து புதுப்பிப்பும் சோதிக்கப்பட்டன. இந்த இறுதி APK மற்றும் உண்மையான வானிலை தானியங்கு புதுப்பிப்பு கைபேசியில் இன்னும் சோதிக்கப்படவில்லை. செயலியை நீக்காமல் புதுப்பிக்கவும்.
