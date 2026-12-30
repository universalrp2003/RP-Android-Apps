# வார வசூல் · Weekly Money 1.8

## தமிழ்

- **காப்பகப் புத்தகங்கள் இனி முழுமையாகப் படிக்க மட்டுமே:** வரலாற்றுப் பார்வையில் (History Mode) காப்பகப் புத்தகத்தில் வசூல் பதிவும் கடன் விவரத் திருத்தமும் முழுவதுமாக நிறுத்தப்பட்டன; முன்பு காட்டப்பட்ட திருத்தப் பொத்தானும் இனி மறைக்கப்படும்.
- **தமிழ் தேதி அட்டவணை 2027 வரை நீட்டிக்கப்பட்டது:** 15-01-2026 முதல் 31-12-2027 வரையிலான தேதிகளுக்குத் தமிழ் மாதம்/நாள் காட்டப்படும்; அதற்கு வெளியே பழையபடி "கிடைக்கவில்லை" என்றே காட்டும்.
- **திரைப்படம் (screenshot) பாதுகாப்பு:** வாரத் தேர்வுப் பெட்டியும் இப்போது உங்கள் ஸ்கிரீன்ஷாட் அமைப்பை மதிக்கும்; பூட்டும்போது தயாராக இருந்த ஏற்றுமதி/மீட்பு/இறக்குமதித் தற்காலிகத் தரவுகளும் அழிக்கப்படும்.
- **பற்றி பக்கம்:** எல்லா RP Ideas பயன்பாடுகளின் பொதுப் பக்கத்திற்கு ஒத்ததாகப் புதுப்பிக்கப்பட்டது; காப்பகத்தில் உள்ள பழைய பயன்பாடுகள் பட்டியலிலிருந்து நீக்கப்பட்டன.
- வேகம் சிறிது மேம்பட்டது; தரவு வடிவம் மாறவில்லை.

Update over the existing app without uninstalling or clearing data. Keep a current encrypted backup and its master password in a safe place outside the phone. Same package `com.universalrp.weeklymoney.preview.notebook` and the same signing key as 1.7, so this is an in-place update.

Archived books are now fully read-only in History Mode: receipts can no longer be added and loan details can no longer be edited there (the edit button is hidden too). The Tamil loan-date table now covers 15-01-2026 to 31-12-2027. The week-picker dialog now respects the screenshot setting, and locking the app also clears pending export/restore/import buffers. The About page follows the common RP Ideas form and no longer lists archived apps. Common screens reuse a cached ledger projection for a small speed gain; the backup format is unchanged.

## Testing limits

- **Not yet installed on a phone.** This release was built and verified by CI (unit tests plus a release build with the correct package, signing key and version 1.8) but has not been installed on a physical phone. The published APK is the exact verified candidate artifact. This is not an independent financial or security audit.
