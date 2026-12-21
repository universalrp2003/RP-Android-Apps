# Android TV Guard 1.5.12

This release promotes the signed candidate tested in CI, without rebuilding. Update without uninstalling to keep your settings.

- The launcher shows Bluetooth status when Android reports it; paired devices can still be unknown. If a Bluetooth page is unavailable, use Remotes and accessories in Android settings.
- Find APK files in Tools, refresh the list, and choose Install. Only install files you trust; Android asks for confirmation. Scanning is limited to accessible primary shared storage and may be incomplete.
- Recent shows Android usage history when allowed and launches initiated from TV Guard after this update; it is not Android's live task list.
- The opt-in Page scroll buttons help mouse users scroll TV Guard lists and the Home grid. They do not control Android system screens or every dialog.
- Review accessible Downloads files individually; nothing is deleted automatically. Android's folder picker may be unavailable on some TVs.
- System App Disabler is a separate app, opened only when you choose it. Overlay settings and storage descriptions have also been improved.

The Wi-Fi hub has no password or encryption: use a trusted network and turn it off when finished. Storage figures are Android reports, not verified physical capacity.

**Testing:** The exact signed candidate passed 127 unit tests, lint, TV-emulator navigation and same-key upgrade checks. After the candidate link and test request, the owner reported it works on their TV and authorized publication. The installed device's hash was not independently checked. Other TV models and all individual features were not separately verified; this is not a compatibility or security certification.

SHA-256: `929b475573c822133803a2a6258f619f0231e0c76dce05061fe86ca50b15658b`

## தமிழ்

இந்தப் பதிப்பில் அணுகக்கூடிய செயலி நிறுவல் கோப்புகளை எளிதாகப் பட்டியலிட்டு நிறுவலாம். நம்பகமான கோப்புகளை மட்டும் தேர்ந்தெடுக்கவும்; நிறுவுவதற்கு முன் ஆண்ட்ராய்டு உறுதிப்படுத்தல் கேட்கும்.

தேவைப்படுவோர் அமைப்புகளில் பக்க நகர்வு பொத்தான்களை இயக்கலாம். அண்மையில் திறந்த செயலிகள் கிடைக்கும் பயன்பாட்டு வரலாற்றின் அடிப்படையில் காட்டப்படும்; அது இயங்கும் செயலிகளின் நேரடிப் பட்டியல் அல்ல. சில இணைப்பு நிலைகள் தெரியாமல் இருக்கலாம்.

பதிவிறக்கக் கோப்புகளை ஒவ்வொன்றாகப் பரிசீலிக்கலாம்; தானாக எதுவும் அழிக்கப்படாது. தேவையற்ற செயலிகளை நிர்வகிக்கும் கருவி தனியான செயலியாகும். வைஃபை மையத்திற்குக் கடவுச்சொல் இல்லை; பயன்படுத்திய பின் அணைக்கவும்.

சோதனைப் பதிப்பு உரிமையாளரின் டிவியில் வேலை செய்வதாக அவர் தெரிவித்தார். நிறுவப்பட்ட கோப்பின் தனித்துவச் சரிபார்ப்பு சாதனத்தில் தனியாகச் செய்யப்படவில்லை; பிற டிவிகள் சோதிக்கப்படவில்லை; அவற்றில் நடத்தை மாறலாம்.
