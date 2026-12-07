package com.rpideas.secretmessage.wifitest

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.rpideas.secretmessage.preview.BuildConfig
import com.rpideas.secretmessage.preview.ui.Panel
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rpideas.secretmessage.preview.ui.Accent
import com.rpideas.secretmessage.preview.ui.Ink

/** The guide in Tamil and English (owner request for 1.1.0); it follows the app's language. */
@Composable
internal fun GuideScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val rawSections = if (Tr.tamil) TAMIL_GUIDE else ENGLISH_GUIDE
    val sections = rawSections
        .filter { (BuildConfig.VIDEO_CALL_AVAILABLE ||
            (!it.first.contains("video", ignoreCase = true) && !it.first.contains("காணொளி"))) &&
            (BuildConfig.CALCULATOR_MODE_AVAILABLE ||
                (!it.first.contains("Calculator mode", ignoreCase = true) && !it.first.contains("கணிப்பான்"))) }
        .map { (title, body) ->
            val plainBody = if (BuildConfig.CALCULATOR_MODE_AVAILABLE) body else body
                .replace("(generic in calculator mode)", "")
                .replace("The required background notification is generic in calculator mode. ", "A background notification is required. ")
                .replace("generic in calculator mode. ", "")
                .replace("Calculator >", "${BuildConfig.APP_BRAND} >")
                .replace("கணிப்பான் முறையில் அது பொதுவாக இருக்கும்.", "")
                .replace("கணிப்பான் முறையில் அறிவிப்பு பொதுவாக இருக்கும்;", "")
                .replace("Calculator-ஐ", "${BuildConfig.APP_BRAND}-ஐ")
                .replace("The camera notice only reports this phone's screenshot setting, not the other phone. ", "")
                .replace("படக்கருவி அறிவிப்பு இந்தத் தொலைபேசியின் திரைப் பட அமைப்பை மட்டுமே காட்டும். ", "")
            Tr.displayBrand(title) to Tr.displayBrand(plainBody)
        }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Guide"), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        // Owner request: the same "tap a topic, the text opens" shape as the other five apps.
        // This app keeps its own longer 1.1.0 text because it is a separate Gradle build that
        // cannot see shared/AppGuides.kt; the interaction is deliberately identical.
        var open by remember { mutableStateOf<String?>(null) }
        sections.forEach { (title, body) ->
            val isOpen = open == title
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Panel,
                modifier = Modifier.fillMaxWidth().clickable { open = if (isOpen) null else title },
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title,
                            color = if (isOpen) Accent else Ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(if (isOpen) "−" else "+", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    if (isOpen) AppNote(body)
                }
            }
        }
        TextButton(onClick = onBack) { Text(tr("Back")) }
        Spacer(Modifier.height(12.dp))
    }
}

private val ENGLISH_GUIDE = listOf(
    "1. Start a chat with a new phone" to
        "Choose \"Start a chat\" to connect through the Internet relay, or \"Start on the same Wi-Fi\" when both " +
        "phones are on the same trusted Wi-Fi network. Send the invite by SMS or another app. On the other phone, " +
        "tap the link, or copy it and choose \"Paste invite and join\". Both people compare every digit of the " +
        "20-digit safety code. Tap \"Codes match\" only when all digits are identical; otherwise tap \"Codes differ\".",
    "2. Call a remembered phone" to
        "After the first chat the phone appears under \"Remembered phones\". Tap its name to give it a name. Tap " +
        "\"Chat\": the other phone receives a notification (generic in calculator mode), and the app asks there " +
        "too. Tap it or \"Answer\": the chat opens on both phones without comparing the code again, because the key " +
        "is unchanged. If both phones tap Chat at the same time, they connect by themselves. A green dot " +
        "means the phone is ready now; grey means it is not reachable now. Both phones need Secret Message 1.1.0 " +
        "or newer and must have chatted once with it.",
    "3. Messages" to
        "Type with the built-in Tamil or English keyboard, or use the drawing pad. A remembered conversation " +
        "can be reopened from encrypted history. A saved message waits on this phone if the other phone is away; " +
        "delivery is retried when the app is running and the same verified phone connects. A sent message's chosen " +
        "lifetime starts when it is delivered, not while it is waiting, and viewing does not restart it. Expiry " +
        "or deletion on the other phone depends on a connection; an offline purge is not guaranteed.",
    "Chat controls and sounds" to
        "In an open chat, the paperclip switch controls files and voice messages, the phone switch controls voice calls, " +
        "and the speaker switch controls incoming message sound. All start on and remember your choice. Turning off a " +
        "feature ends its current transfer or call. The camera notice only reports this phone's screenshot setting, not " +
        "the other phone. During a call a warning may show the other phone requested loudspeaker; an older app, an " +
        "undelivered update, or automatic routing can make that indicator incomplete. Never rely on it for privacy. " +
        "Chat requests use Android notification settings; existing channel sounds are not changed automatically.",
    "4. Timer, tone, and app lock" to
        "Open Settings to choose a message lifetime of 10,080 seconds, one day or seven days, select and preview " +
        "the incoming-message tone, and optionally protect the app with the device's biometric or screen lock. " +
        "The lifetime cannot be turned off. Use app lock on a device whose screen lock you control.",
    "5. Keep Secret Message ready for chats" to
        "In Settings keep \"Ready for chats\" on, tap \"Allow background use\" and allow it. The required background " +
        "notification is generic in calculator mode. Xiaomi, Redmi and POCO: Settings > Apps > Manage apps > Calculator " +
        "> Autostart: on, and Battery saver: No restrictions. Samsung: Settings > Battery > Background usage " +
        "limits: do not put Calculator in sleeping apps. If a call says \"Not reachable\", open Secret Message " +
        "on the other phone once.",
    "6. Safety and privacy" to
        "If the app shows \"WARNING: the key ... has changed\", compare every digit, and tap \"Codes differ\" if you " +
        "are unsure. Reset key and Forget remembered phones are in Settings. When you use the Internet relay, it can " +
        "see both phones' IP addresses, connection times and traffic sizes, plus the invite token, device IDs and public " +
        "keys sent before the safety-code check. Chat requests and messages are encrypted; the relay cannot read " +
        "messages, drawings or " +
        "pictures, and it does not keep chat history; Cloudflare may keep account-level service statistics. The same-Wi-Fi " +
        "option avoids the Internet relay but does not make an untrusted Wi-Fi network safe. This app has not been " +
        "independently security-reviewed.",
    "9. Direct voice calls" to
        "Open a verified chat on both phones and keep it on screen. Tap Voice call; the other person can answer or decline. " +
        "Both phones must allow the microphone when asked. Use Mute or End voice during the call. A call can continue " +
        "in the background with its ongoing notification when Android permits it; otherwise it ends on exit. The relay carries chat and call setup, not audio. Direct calls may " +
        "fail on some networks: there is no TURN voice relay. Cloudflare and Google STUN and the other phone may see IP addresses. " +
        "Audio may play on the speaker; Android shows microphone use. Calling is not independently security-reviewed.",
    "10. Foreground video calls" to
        "In an open verified chat, tap the video-camera icon, review the notice and start. The other person must explicitly accept. " +
        "Both devices need a video-capable version and microphone permission. A device without a camera can still join and see the other video. " +
        "Camera permission is optional: without it you can still hear and see the other person, but do not send video. " +
        "With permission the front camera is preferred, or a rear camera if there is no front camera. " +
        "use the camera, switch-camera, microphone and hangup symbols to control it. Video ends on Back, Home, app lock or leaving the chat. " +
        "The other person may record; audio may play through a speaker. Direct video has no TURN relay, and may fail on some networks. " +
        "Cloudflare and Google STUN and the other phone may see IP addresses. Video calls are not independently security-reviewed.",
    "8. Calculator mode" to
        "In Settings turn on Calculator mode, choose a 6–16 digit PIN and confirm it. Enter the PIN on the calculator and press equals to open Secret Message. There is no PIN recovery: clearing app data can erase this phone's identity, remembered phones and settings. Turn the switch off inside Secret Message to restore its launcher icon. Android App info always says Calculator; package details, permissions, system indicators and device history may still reveal the app. The PIN is a local UI gate, not a security audit.",
    "7. Updates" to
        "A read-only check reads public stable-release metadata at most once per day when the app opens or resumes. If a newer stable version is found, an in-app notice opens the official website in your browser. Download there and follow Android's normal confirmation. This app never downloads or installs APKs. Checks depend on app use, connectivity and available metadata; they are not guaranteed. Stop if a security warning appears.",
)

private val TAMIL_GUIDE = listOf(
    "1. புதிய தொலைபேசியுடன் உரையாடலைத் தொடங்க" to
        "இணைய relay வழியாக இணைக்க “உரையாடலைத் தொடங்கு” (Start a chat) என்பதைத் தேர்ந்தெடுக்கவும்; இரு போன்களும் " +
        "ஒரே நம்பகமான Wi-Fi-யில் இருந்தால் “இணைப்புச் சேவையகம் இல்லாமல், அதே Wi-Fi-இல் தொடங்கு” " +
        "(Start on the same Wi-Fi, without the relay) என்பதைத் " +
        "தேர்ந்தெடுக்கவும். அழைப்பிதழை SMS அல்லது மற்றொரு செயலி மூலம் அனுப்புங்கள். மற்ற போனில் இணைப்பைத் தொடவும் " +
        "அல்லது நகலெடுத்து “அழைப்பிதழை ஒட்டி இணை” என்பதைத் தேர்ந்தெடுக்கவும். இருவரும் 20 இலக்கப் பாதுகாப்புக் " +
        "குறியீட்டின் ஒவ்வொரு இலக்கத்தையும் ஒப்பிடுங்கள். எல்லா இலக்கங்களும் ஒன்றாக இருந்தால் மட்டுமே “குறியீடுகள் " +
        "பொருந்துகின்றன”; இல்லையெனில் “குறியீடுகள் வேறுபடுகின்றன” தட்டவும்.",
    "2. நினைவில் உள்ள தொலைபேசியை அழைக்க" to
        "முதல் உரையாடலுக்குப் பிறகு அந்தத் தொலைபேசி “நினைவில் உள்ள தொலைபேசிகள்” பட்டியலில் வரும். பெயர் வைக்க " +
        "அதன் பெயரைத் தொடவும். “உரையாடு” என்பதைத் தொட்டால், மற்ற தொலைபேசிக்கு அறிவிப்பு வரும் " +
        "(கணிப்பான் முறையில் பொதுவான அறிவிப்பு); செயலியிலும் கேட்கும். அதை அல்லது “பதிலளி” என்பதைத் " +
        "தொட்டதும், சாவி மாறாததால் குறியீட்டை மீண்டும் ஒப்பிடாமலே இரண்டு தொலைபேசிகளிலும் உரையாடல் திறக்கும். " +
        "இரண்டு தொலைபேசிகளும் ஒரே நேரத்தில் “உரையாடு” என்பதைத் தொட்டால், அவை தானாகவே இணையும். பச்சைப் புள்ளி: " +
        "இப்போது தயார். சாம்பல் புள்ளி: " +
        "இப்போது தொடர்பு கொள்ள முடியாது. இரண்டு தொலைபேசிகளிலும் Secret Message 1.1.0 அல்லது புதிய பதிப்பு " +
        "இருக்க வேண்டும்; அதில் ஒருமுறை உரையாடியிருக்க வேண்டும்.",
    "3. செய்திகள்" to
        "உள்ளமைந்த தமிழ் அல்லது ஆங்கில விசைப்பலகையில் தட்டச்சு செய்யலாம்; வரைபலகையையும் பயன்படுத்தலாம். " +
        "நினைவில் உள்ள உரையாடலைக் குறியாக்கப்பட்ட வரலாற்றிலிருந்து மீண்டும் திறக்கலாம். மறுமுனைத் தொலைபேசி " +
        "இணைப்பில் இல்லாதபோது சேமித்த செய்தி இங்கே காத்திருக்கும். செயலி இயங்கும்போது அதே சரிபார்க்கப்பட்ட " +
        "தொலைபேசி இணைந்தால் மீண்டும் அனுப்ப முயலும். செய்தி சென்றபின் தேர்ந்தெடுத்த வாழ்நேரம் தொடங்கும்; " +
        "பார்ப்பதால் அது மீண்டும் தொடங்காது. மறுமுனையில் நீக்க இணைப்பு தேவை; இணைப்பு இல்லாதபோது நீக்கம் உறுதியல்ல.",
    "உரையாடல் கட்டுப்பாடுகளும் ஒலிகளும்" to
        "திறந்த உரையாடலில் கோப்புக் குறியீட்டின் சுவிட்ச் கோப்புகளையும் குரல் செய்திகளையும், தொலைபேசிக் குறியீடு " +
        "குரல் அழைப்புகளையும், ஒலிபெருக்கிக் குறியீடு வரும் செய்தி ஒலியையும் கட்டுப்படுத்தும். அனைத்தும் முதலில் " +
        "இயக்கத்தில் இருக்கும்; மாற்றம் நினைவில் இருக்கும். அணைத்தால் நடப்பு பரிமாற்றம் அல்லது அழைப்பு முடியும். " +
        "படக்கருவி அறிவிப்பு இந்தத் தொலைபேசியின் திரைப் பட அமைப்பை மட்டுமே காட்டும். அழைப்பில் மற்றவர் ஒலிபெருக்கி " +
        "கோரியதை எச்சரிக்கை காட்டலாம்; பழைய செயலி, செய்தி சேராமை அல்லது தானியங்கி ஒலிப் பாதையால் அது முழுமையாக " +
        "இருக்காது. தனியுரிமைக்கு அதை நம்ப வேண்டாம். உரையாடல் அழைப்புகளின் ஒலி Android அறிவிப்பு அமைப்பைப் பின்பற்றும்; " +
        "ஏற்கனவே தேர்ந்தெடுத்த ஒலி தானாக மாற்றப்படாது.",
    "4. நேரம், ஒலி, செயலிப் பூட்டு" to
        "அமைப்புகளில் செய்தி வாழ்நேரத்தை 10,080 வினாடிகள், ஒரு நாள் அல்லது ஏழு நாட்களாகத் தேர்ந்தெடுக்கலாம். " +
        "வரும் செய்தி ஒலியைத் தேர்ந்தெடுத்து முன்னோட்டமாகக் கேட்கலாம்; விருப்பமாக சாதனத்தின் கைரேகை அல்லது " +
        "திரைப் பூட்டால் செயலியைப் பாதுகாக்கலாம். வாழ்நேரத்தை முடக்க முடியாது. நீங்கள் கட்டுப்படுத்தும் சாதனத் " +
        "திரைப் பூட்டை பயன்படுத்துங்கள்.",
    "5. Secret Message-ஐ உரையாடலுக்குத் தயாராக வைத்திருக்க" to
        "அமைப்புகளில் “உரையாடலுக்குத் தயார்” என்பதை இயக்கத்தில் வைத்து, “பின்னணியில் இயங்க அனுமதி” என்பதைத் " +
        "தொட்டு அனுமதியுங்கள். பின்னணி அறிவிப்பு தேவை; கணிப்பான் முறையில் அது பொதுவாக இருக்கும். " +
        "Xiaomi, Redmi, POCO: Settings > Apps > Manage apps > Calculator > Autostart இயக்கவும்; Battery saver: " +
        "No restrictions. Samsung: Settings > Battery > Background usage limits-இல் Calculator-ஐ sleeping apps " +
        "பட்டியலில் சேர்க்க வேண்டாம். அழைப்பில் “இப்போது தொடர்பு கொள்ள முடியாது” என்று வந்தால், மற்ற " +
        "தொலைபேசியில் Secret Message-ஐ ஒருமுறை திறக்கவும்.",
    "6. பாதுகாப்பும் தனியுரிமையும்" to
        "“எச்சரிக்கை: சாவி மாறியுள்ளது” என்று வந்தால் ஒவ்வொரு இலக்கத்தையும் ஒப்பிடுங்கள்; சந்தேகம் இருந்தால் " +
        "“குறியீடுகள் வேறுபடுகின்றன” என்பதைத் தொடவும். “சாவியை மீட்டமை” மற்றும் “நினைவில் உள்ள தொலைபேசிகளை " +
        "மறத்தல்” ஆகியவை அமைப்புகளில் உள்ளன. இணைய relay பயன்படுத்தினால், இரு போன்களின் IP முகவரி, இணைப்பு நேரம், தரவு அளவு, " +
        "குறியீடு ஒப்பிடுவதற்கு முன் அனுப்பப்படும் invite token, சாதன ID, பொது விசைகள் ஆகியவற்றை அது பார்க்க முடியும். " +
        "உரையாடல் அழைப்புகளும் செய்திகளும் குறியாக்கப்பட்டவை; செய்தி, வரைபடம், படங்களை relay படிக்க முடியாது; " +
        "அரட்டை வரலாற்றையும் " +
        "வைத்திருக்காது. Cloudflare கணக்கு நிலைச் சேவை புள்ளிவிவரங்களை வைத்திருக்கலாம். ஒரே Wi-Fi வழி இணைய relay-ஐத் " +
        "தவிர்க்கும்; ஆனால் நம்பகமற்ற Wi-Fi-ஐப் பாதுகாப்பானதாக்காது. இந்தச் செயலி சுயாதீனப் பாதுகாப்பு மதிப்பாய்வு " +
        "செய்யப்படவில்லை.",
    "9. நேரடி குரல் அழைப்பு" to
        "இரு போன்களிலும் சரிபார்த்த உரையாடலைத் திறந்து திரையில் வைத்திருங்கள். குரல் அழைப்பைத் தொடவும்; மறுமுனை நபர் " +
        "பதிலளிக்கலாம் அல்லது மறுக்கலாம். கேட்கும்போது இரு போன்களிலும் ஒலிவாங்கி அனுமதி அளிக்க வேண்டும். அழைப்பில் " +
        "ஒலி முடக்கு அல்லது குரலை முடி பயன்படுத்தவும். Android அனுமதித்தால் பின்னணியிலும் அறிவிப்புடன் அழைப்பு தொடரும்; " +
        "இல்லையேல் வெளியேறும்போது முடியும். தற்போதைய relay உரையாடல் மற்றும் அழைப்பு அமைப்பை மட்டும் கடத்தும்; குரலை அல்ல. " +
        "TURN relay இல்லாததால் சில இணையங்களில் நேரடி அழைப்பு தோல்வியடையலாம். Cloudflare மற்றும் Google STUN, மறுமுனை " +
        "போன் IP முகவரிகளைக் காணலாம். ஒலி ஸ்பீக்கரில் வரலாம்; Android ஒலிவாங்கிப் பயன்பாட்டைக் காட்டும். குரல் " +
        "அழைப்பு சுயாதீனப் பாதுகாப்பு மதிப்பாய்வு செய்யப்படவில்லை.",
    "10. முன்திரையில் காணொளி அழைப்புகள்" to
        "சரிபார்த்த உரையாடலில் காணொளிக் குறியீட்டைத் தொட்டு, அறிவிப்பைப் படித்துத் தொடங்கவும். மற்றவர் வெளிப்படையாக ஏற்க வேண்டும். " +
        "இரு சாதனங்களிலும் காணொளி வசதியுள்ள பதிப்பும் ஒலிவாங்கி அனுமதியும் தேவை. கேமரா இல்லாத சாதனமும் சேர்ந்து மற்றவரின் காணொளியைக் காணலாம். " +
        "கேமரா அனுமதி விருப்பமானது: அது இல்லாமலும் மற்றவரின் ஒலியையும் காணொளியையும் பெறலாம், ஆனால் உங்கள் காணொளி அனுப்பப்படாது. " +
        "அனுமதி இருந்தால் முன் கேமராவுக்கு முன்னுரிமை; அது இல்லையெனில் பின் கேமரா பயன்படும். " +
        "கேமரா, கேமரா மாற்றம், ஒலிவாங்கி, அழைப்பு முடிவு குறியீடுகளால் கட்டுப்படுத்தவும். Back, Home, செயலிப் பூட்டு அல்லது " +
        "உரையாடலை விட்டு வெளியேறினால் காணொளி முடியும். மற்றவர் பதிவு செய்யலாம்; ஒலி ஸ்பீக்கரில் வரலாம். TURN relay இல்லாத " +
        "நேரடி காணொளி சில வலையமைப்புகளில் தோல்வியடையலாம். Cloudflare, Google STUN மற்றும் மற்றவர் IP முகவரிகளைக் காணலாம். " +
        "காணொளி அழைப்பு சுயாதீனப் பாதுகாப்பு மதிப்பாய்வு செய்யப்படவில்லை.",
    "8. கணிப்பான் முறை" to
        "அமைப்புகளில் கணிப்பான் முறையை இயக்கி, 6–16 இலக்க PIN-ஐ உறுதிப்படுத்தவும். கணிப்பானில் PIN தட்டிச் சமம் குறியை அழுத்தினால் Secret Message திறக்கும். PIN மீட்பு இல்லை; செயலித் தரவை அழித்தால் அடையாளம், நினைவில் உள்ள போன்கள், அமைப்புகள் அழியலாம். செயலிக்குள் அமைப்பில் அணைத்தால் Secret Message முகப்புச் சின்னம் திரும்பும். Android செயலி விவரத்தில் Calculator என்றே இருக்கும்; தொகுப்புப் பெயர், அனுமதிகள், கணினிக் குறிகள், சாதன வரலாற்றில் செயலி தெரியலாம். PIN உள்ளூர் திரைப் பூட்டு; பாதுகாப்புத் தணிக்கை அல்ல.",
    "7. புதுப்பிப்புகள்" to
        "செயலி திறக்கும்போது அல்லது மீண்டும் முன்வரும்போது நாளுக்கு ஒருமுறை பொதுப் பதிப்பு விவரங்கள் மட்டும் சரிபார்க்கப்படும். புதிய நிலையான பதிப்பு இருந்தால் அறிவிப்பு அதிகாரப்பூர்வ இணையதளத்தை உலாவியில் திறக்கும். அங்கே பதிவிறக்கி Android காட்டும் வழக்கமான உறுதிப்படுத்தலைப் பின்பற்றவும். இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது. செயலியைத் திறப்பது, இணைப்பு, வெளியீட்டு விவரங்கள் கிடைப்பதைச் சரிபார்ப்பு பொறுத்தது; வெற்றி உறுதி இல்லை. பாதுகாப்பு எச்சரிக்கை வந்தால் நிறுத்துங்கள்.",
)
