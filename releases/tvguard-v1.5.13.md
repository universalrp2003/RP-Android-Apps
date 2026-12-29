# Android TV Guard 1.5.13

This release promotes the signed candidate tested in CI, without rebuilding. Update without uninstalling to keep your settings.

- Root debloat commands now validate package names strictly and quote them before running, so a malformed name can never become part of a shell command. The uninstall dialog also no longer crashes on stripped TV ROMs that have no uninstall handler.
- Web uploads from the hub are capped at 512 MB and are refused when free space is low, so one sender cannot fill a low-storage TV box.
- Network quality now measures your router's real gateway address, read from the active network, instead of guessing common router addresses.
- The storage permission is now limited to Android 12 and below, and cleartext traffic is declared off.
- Everything else behaves as in 1.5.12: launcher, hub, browser remote, overlays and debloat guidance are unchanged.

The Wi-Fi hub has no password or encryption: use a trusted network and turn it off when finished. Storage figures are Android reports, not verified physical capacity.

**Testing:** The exact signed candidate passed CI release unit tests and lint, same-signer upgrade checks from public 1.5.3, 1.5.11 and 1.5.12 (settings, favourites and a private file survived; a differently signed copy was rejected without deleting data), and Android TV emulator navigation tests on the exact bytes. No physical-device test of this candidate was made before publication, and the installed hash was not independently measured on a device. This is not a compatibility or security certification for other TVs.

SHA-256: `58a2c02d59ed12d5315201337e006fab0e3baf9db048840cf171028c55223cae`

## தமிழ்

இந்தப் பதிப்பில் root நீக்கக் கட்டளைகள் package பெயர்களைக் கண்டிப்பாகச் சரிபார்த்து மேற்கோளிட்டு இயக்கும்; தவறான பெயர் shell கட்டளையில் இடம் பெறாது. நீக்கல் உரையாடல் handler இல்லாத சுருக்கப்பட்ட TV ROM-களிலும் செயலிழக்காது.

வலைப் பதிவேற்றங்கள் 512 MB-க்குக் கட்டுப்படுத்தப்பட்டுள்ளன; இடம் குறைவாக இருந்தால் மறுக்கப்படும், எனவே ஒரு அனுப்புநர் சிறிய சேமிப்புள்ள TV பெட்டியை நிரப்ப முடியாது.

வலையமைப்புத் தரம் இனி உங்கள் router-இன் உண்மையான gateway முகவரியைச் செயலில் உள்ள வலையமைப்பிலிருந்து படித்து அளக்கும். சேமிப்பு அனுமதி Android 12 மற்றும் அதற்குக் கீழ் மட்டுமே; cleartext போக்குவரத்து முடக்கப்பட்டது.

மற்றவை எல்லாம் 1.5.12 போலவே: launcher, hub, browser remote, overlay-கள் மற்றும் debloat வழிகாட்டுதல் மாறவில்லை.

வைஃபை மையத்திற்குக் கடவுச்சொல் இல்லை; நம்பகமான வலையமைப்பில் மட்டும் பயன்படுத்தி முடிந்ததும் அணைக்கவும். சேமிப்பு எண்கள் ஆண்ட்ராய்டின் அறிவிப்புகளே; உண்மையான கொள்ளளவு சரிபார்க்கப்படவில்லை.

**சோதனை:** துல்லியமான கையொப்பமிட்ட candidate CI release unit test மற்றும் lint சோதனைகளில் தேர்ச்சி பெற்றது; பொது 1.5.3, 1.5.11 மற்றும் 1.5.12 இலிருந்து ஒரே கையொப்ப மேம்படுத்தல் சரிபார்ப்புகளும் (அமைப்புகள், பிடித்தவை மற்றும் தனிப்பட்ட கோப்பு நிலைத்தன; வேறு கையொப்ப நகல் தரவை அழிக்காமல் நிராகரிக்கப்பட்டது) Android TV emulator வழிசெலுத்தல் சோதனைகளும் துல்லியமான பதிப்பில் தேர்ச்சி பெற்றன. வெளியீட்டுக்கு முன் இந்த candidate உண்மையான டிவியில் சோதிக்கப்படவில்லை; நிறுவப்பட்ட hash சாதனத்தில் சுயாதீனமாக அளவிடப்படவில்லை. இது பிற டிவிகளுக்கான இணக்கம் அல்லது பாதுகாப்புச் சான்றல்ல.
