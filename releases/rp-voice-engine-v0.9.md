# RP Voice Engine 0.9

Adds optional Rasa female and male Tamil voices, while retaining existing Tamil and US English voices. Voices download separately and work offline after installation. Indian English SPICOR is **not included** in this release.

The owner reports the SPICOR-free 0.9 candidate works on a physical phone; the installed APK digest was not independently checked. ARM64 devices, Android 8.0 and later. Existing voice files and settings are not intentionally deleted.

## Voice licenses

The Rasa voice cards identify tinisoft as model publisher and AI4Bharat Rasa as the dataset, licensed CC BY 4.0: [female](https://huggingface.co/tinisoft/piper-ta_IN-rasa_female-medium), [male](https://huggingface.co/tinisoft/piper-ta_IN-rasa_male-medium), [license](https://creativecommons.org/licenses/by/4.0/). Dataset citation: Praveen Srinivasa Varadhan, Ashwin Sankar, Giri Raju and Mitesh M. Khapra, “Rasa: Building Expressive Speech Synthesis Systems for Indian Languages in Low-resource Settings”, INTERSPEECH 2024. The voice models are downloaded from the publishers; this app generates compatibility metadata for use with sherpa-onnx.

Each voice has separate terms. The retained Lessac model card points to Blizzard 2013 materials governed by a research-only license; LibriTTS-R's model card describes fine-tuning from Lessac. Applicability to those exact model weights and their downstream use has not been confirmed. Amy's complete training lineage has not been verified. Review terms before use; do not assume all models permit commercial use. The owner requested this release with these limitations disclosed.

## தமிழ்

ரசா பெண் மற்றும் ஆண் தமிழ்க் குரல்கள் விருப்பமாகச் சேர்க்கப்பட்டுள்ளன. SPICOR இந்த வெளியீட்டில் இல்லை. சோதனைப் பதிப்பு கைபேசியில் வேலை செய்வதாக உரிமையாளர் தெரிவித்தார்; நிறுவிய APK-இன் ஹாஷ் தனியாகச் சோதிக்கப்படவில்லை. குரல்களின் உரிம நிபந்தனைகளைப் பயன்படுத்தும் முன் சரிபார்க்கவும்.
