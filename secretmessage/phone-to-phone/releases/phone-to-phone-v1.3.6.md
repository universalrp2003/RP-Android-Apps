# Phone to Phone 1.3.6 — unpublished call diagnostic candidate

- Android 10 (API 29) or newer, version code 10. Public 1.3.4 is unchanged; 1.3.5 and 1.3.6 remain unpublished.
- Keeps the 1.3.5 initial-disconnection grace period. It is diagnostics only, not a proposed fix for the reported BSNL-to-mobile/JioFi failures.
- Voice and video call details now show local ICE, aggregate connection, DTLS and gathering states; selected candidate-pair categories and protocol; candidate-pair and candidate counts; and audio/video byte, packet and frame counters. A missing field stays a dash rather than a guessed zero.
- The report is memory-only and coarse. It contains no IP addresses, SDP, candidate strings, call IDs, credentials, audio or video, and it is not logged, saved or sent to the peer.
- No TURN relay, new STUN provider, permission, automatic renegotiation or paid service is added. Same-Wi-Fi calling, consent/capture gates and the existing TV audio route are unchanged.
- This candidate has not passed physical cross-network testing. After one failed call, read Direct call details on both phones before closing the chat or starting another call.

## தமிழ்

Android 10 (API 29) அல்லது அதற்கு மேல், பதிப்புக் குறியீடு 10. வெளியிடப்பட்ட 1.3.4 மாற்றப்படவில்லை; 1.3.5 மற்றும் 1.3.6 வெளியிடப்படவில்லை.

இது 1.3.5-ன் தொடக்கத் துண்டிப்பு காத்திருப்பைப் பராமரிக்கும் கருவி மட்டுமே; BSNL முதல் செல்பேசி/JioFi தோல்விகளுக்கான தீர்வு அல்ல. குரல் மற்றும் காணொளி அழைப்பு விவரங்களில் இந்தச் சாதனத்தின் ICE, மொத்த இணைப்பு, DTLS மற்றும் சேகரிப்பு நிலைகள்; தேர்ந்தெடுக்கப்பட்ட candidate pair வகைகள் மற்றும் protocol; pair/candidate எண்ணிக்கைகள்; ஒலி/காணொளி byte, packet மற்றும் frame எண்ணிக்கைகள் காட்டப்படும். தகவல் இல்லாத இடத்தில் ஏற்றுக்கொள்ளப்படாத பூஜ்ஜியமல்ல, கோடு காட்டப்படும்.

இந்தத் தகவல் நினைவகத்தில் மட்டும் இருந்து தரமுத்திரை வகைகளாகவே காட்டப்படும். IP முகவரி, SDP, candidate உரை, அழைப்பு ID, அணுகல் தகவல், ஒலி அல்லது காணொளி இதில் இருக்காது; பதிவு செய்யப்படாது, சேமிக்கப்படாது, மறுமுனைக்கு அனுப்பப்படாது.

TURN relay, புதிய STUN வழங்குநர், அனுமதி, தானியங்கி மீள்நேர்த்தை அல்லது கட்டணச் சேவை சேர்க்கப்படவில்லை. அதே Wi-Fi அழைப்பு, ஒப்புதல்/பிடிப்பு பாதுகாப்பு மற்றும் தற்போதைய TV ஒலி வழி மாற்றப்படவில்லை. இந்தப் பதிப்பு உண்மையான வலையமைப்பு சோதனையைத் தாண்டியது இல்லை. ஒரு தோல்வியான அழைப்புக்குப் பிறகு, அரட்டையை மூடாமல் அல்லது புதிய அழைப்பைத் தொடங்காமல் இரு போன்களிலும் Direct call details-ஐப் படியுங்கள்.
