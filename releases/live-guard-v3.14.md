# Live Guard 3.14

- The status pill now shows the Wi-Fi signal as a percentage as well, calculated from the router's measured dBm on the same 0–100 scale and with the same colours as the SIM reading: red 0–24%, yellow 25–59%, green 60–100%. While Wi-Fi is connected it appears as **W 72%**; on mobile data the SIM percentages come back exactly as before.
- Wi-Fi and SIM are never added together or substituted for one another. The reading appears only while Wi-Fi is the link carrying the phone's traffic, and a link that reports no usable dBm shows nothing rather than borrowing another number. Signal % is a position on a dBm range, not internet speed, not reception quality and not the carrier's or router's own reading.
- The Home screen shows the same Wi-Fi reading on its own line under the SIM line, from the same calculation, so the two screens cannot disagree. The Wi-Fi details screen uses that one calculation too.
- This candidate passed unit tests and lint. It has **not** been installed on a physical phone, and the Wi-Fi percentage has not been compared with a real router's report. Update without uninstalling or clearing data.

## தமிழ்

- நிலைக் குறிக்கான மிதப்புப் பட்டி இனி வைஃபை சிக்னலையும் சதவீதமாகக் காட்டும்; ரவுட்டரின் dBm அளவீட்டிலிருந்து, சிம் வாசிப்புக்கு இதே 0–100 அளவுகோல் மற்றும் இதே நிறங்கள்: சிவப்பு 0–24%, மஞ்சள் 25–59%, பச்சை 60–100%. வைஃபை இணைந்திருக்கும்போது **W 72%** எனத் தோன்றும்; மொபைல் டேட்டாவில் சிம் சதவீதங்கள் முன்போலவே திரும்பும்.
- வைஃபை வாசிப்பும் சிம் வாசிப்பும் ஒருபோதும் கூட்டப்படுவதில்லை; ஒன்றுக்கு பதிலாக மற்றொன்று வைக்கப்படுவதில்லை. ஃபோனின் இணையப் போக்குவரத்து வைஃபை வழியாக இருக்கும்போது மட்டுமே இது தோன்றும்; பயன்படுத்தக்கூடிய dBm இல்லாத இணைப்பு வேறு எண்ணைக் கடன் வாங்காமல் எதையும் காட்டாது. சிக்னல் % என்பது dBm வரம்பில் ஒரு நிலை; இணைய வேகமோ, வரவேற்புத் தரமோ, நிறுவனம் அல்லது ரவுட்டரின் சொந்த அளவீடோ அல்ல.
- முகப்புத் திரை அதே வைஃபை வாசிப்பை சிம் வரிக்குக் கீழே தனிக் கோட்டில், அதே கணக்கீட்டிலிருந்து காட்டும்; இரண்டு திரைகளும் முரண்பட முடியாது. வைஃபை விவரத் திரையும் இதே கணக்கீட்டைப் பயன்படுத்துகிறது.
- இந்த வேட்பாளர் யூனிட் சோதனைகளையும் lint-ஐயும் கடந்தது. இது **உண்மையான கைபேசியில் நிறுவப்படவில்லை**; வைஃபை சதவீதம் உண்மையான ரவுட்டரின் அறிக்கையுடன் ஒப்பிடப்படவில்லை. செயலியை நீக்காமல், தரவை அழிக்காமல் புதுப்பிக்கவும்.
