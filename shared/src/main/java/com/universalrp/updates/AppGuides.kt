package com.universalrp.updates

/**
 * The RP Ideas guide: one tap on a topic, and its text opens.
 *
 * Owner's wording, 19 October 2026: "all our 6 application have built in detailed tamil and
 * english guide ... like oor arivippu like click and expand show the info like text". So the
 * guide now covers ten apps: the original six, plus Expense Tracker, Voice Notes and
 * Vasanthi AI.
 * screen is a list of short topic titles; only the topic the user taps is open. Nothing is
 * longer than a few sentences, because a wall of text on a phone is never read.
 *
 * Why one shared file: the four older apps had no guide at all, and the two newer ones had
 * their own. Keeping the text here means a step that changes on a phone (a menu path, a
 * notification name) is corrected once, for every app, in both languages. It also means the
 * text cannot silently drift apart from the app it explains.
 *
 * Secret Message is the one exception: it is a separate Gradle build (secretmessage/wifi-test has
 * its own settings.gradle.kts and forked the shared updater), so it keeps its own detailed
 * bilingual guide in GuideScreen.kt, using the same tap-to-open shape. Copy the text here only if
 * that app is ever pulled into the shared source set.
 *
 * Text rules, same as the rest of the project:
 *  - Never invent a menu path. Android settings paths differ per maker; the ones written here
 *    are the generic ones, with the Xiaomi/Samsung names only where the app itself needs them.
 *  - Never promise something the app does not do (no "system-wide" equalizer, no silent
 *    install, no background guarantee).
 *  - Tamil and English are separate complete texts, not a machine translation at runtime.
 */
data class GuideTopic(
    /** English title, short enough for one line on a phone. */
    val title: String,
    val titleTa: String,
    /** English body. A few sentences; the remaining detail goes in another topic. */
    val body: String,
    val bodyTa: String,
)

/** One app's guide. [intro] is the single paragraph shown above the topic list. */
data class GuideContent(
    val intro: String,
    val introTa: String,
    val topics: List<GuideTopic>,
) {
    fun intro(tamil: Boolean): String = if (tamil) introTa else intro
}

private fun topic(title: String, titleTa: String, body: String, bodyTa: String) =
    GuideTopic(title, titleTa, body, bodyTa)

object AppGuides {

    // ---------------------------------------------------------------------------------------
    // Live Guard (CleanSweep)
    // ---------------------------------------------------------------------------------------
    val liveGuard = GuideContent(
        intro = "Live Guard watches your own phone: battery, storage, memory, data and heat. " +
            "Nothing here reads another app's messages or notifications. Tap a topic to open it.",
        introTa = "கைபேசி காவலன் உங்கள் போனையே கவனிக்கிறது: பேட்டரி, சேமிப்பு, நினைவகம், தரவு, வெப்பம். " +
            "மற்ற செயலிகளின் செய்திகளையோ அறிவிப்புகளையோ இது படிக்காது. ஒரு தலைப்பைத் தொட்டு விரிவாக்குங்கள்.",
        topics = listOf(
            topic(
                "Finding the tools",
                "கருவிகளைக் கண்டறிதல்",
                "The Home screen groups related readings into sections that open when tapped. Use the menu " +
                    "button at the top left (or swipe in from the left edge) to open the grouped cleaning, phone, " +
                    "network, security, assistant and settings screens. The small book button at the top of Home " +
                    "opens this guide directly.",
                "முகப்புத் திரையில் தொடர்புடைய அளவீடுகள் தலைப்புகளாகக் குழுவாக உள்ளன; தொட்டால் திறக்கும். " +
                    "சுத்தம், போன், நெட்வொர்க், பாதுகாப்பு, உதவியாளர், அமைப்புகள் திரைகளுக்குச் செல்ல மேல் இடது " +
                    "மெனு பொத்தானைத் தட்டுங்கள் அல்லது இடது ஓரத்திலிருந்து உள்ளே இழுக்கவும். Home மேல் உள்ள சிறிய " +
                    "புத்தகப் பொத்தான் இந்த வழிகாட்டியை நேரடியாகத் திறக்கும்.",
            ),
            topic(
                "Cleaning storage",
                "சேமிப்பு சுத்தம்",
                "Tap Scan to measure junk and unused files, review the list, and only then remove what you " +
                    "choose. Nothing is deleted without your tap, and the app never removes another app's data " +
                    "by itself. If Android asks for file permission, grant it once; without it the scan can only " +
                    "see what Android allows.",
                "கழிவு மற்றும் பயன்படாத கோப்புகளை அளக்க 'ஸ்கேன்' தட்டுங்கள்; பட்டியலைப் பார்த்த பிறகே நீங்கள் " +
                    "தேர்ந்தெடுப்பதை நீக்குங்கள். உங்கள் தொடுதல் இல்லாமல் எதுவும் நீக்கப்படாது. Android கோப்பு " +
                    "அனுமதி கேட்டால் ஒருமுறை வழங்குங்கள்; இல்லாவிட்டால் Android அனுமதிக்கும் அளவை மட்டுமே ஸ்கேன் பார்க்கும்.",
            ),
            topic(
                "Battery and heat",
                "பேட்டரி மற்றும் வெப்பம்",
                "The battery figure and the temperature come from the phone's own sensors. Some phones do not " +
                    "report every value, and then the app says it is unavailable instead of guessing. The 44 °C " +
                    "warning is battery-only: unreliable OEM CPU zones never trigger speech. Set the low-battery " +
                    "slider from 10 to 40% in Voice. Full-charge speech requires a working current counter " +
                    "observed charging earlier in this connection, Android FULL, 100% and near-zero battery " +
                    "current (within 20 mA) for 60 seconds. Zero-only or unavailable counters stay silent. " +
                    "Keep monitoring active; interrupted observations must start again. This is not charger " +
                    "input power. The warning does not stop any app or start cooling.",
                "பேட்டரி அளவும் வெப்பநிலையும் போனின் சென்சார்களிலிருந்தே வருகின்றன. சில போன்கள் எல்லா மதிப்புகளையும் " +
                    "தருவதில்லை; அப்போது ஊகிக்காமல் 'கிடைக்கவில்லை' என்று காட்டும். 44 °C எச்சரிக்கை எச்சரிக்கை மட்டுமே: " +
                    "பேட்டரிக்கு மட்டும். நம்பகமற்ற OEM செயலி சென்சாரால் குரல் எச்சரிக்கை வராது. குரல் பகுதியில் " +
                    "பேட்டரி குறைவு அளவை 10 முதல் 40% வரை மாற்றலாம். இணைத்ததிலிருந்து முன்பு மின்னோட்டம் " +
                    "இருந்ததை அளந்த செயல்படும் சென்சார், Android முழு சார்ஜ் நிலை, 100% மற்றும் 60 நொடிகள் " +
                    "பூஜ்ஜியத்திற்கு அருகில் (20 mA வரம்பில்) பேட்டரி மின்னோட்டம் இருந்தால்தான் நிறைவு ஒலிக்கும். " +
                    "எப்போதும் பூஜ்ஜியம் அல்லது அளவு கிடைக்காத சென்சாரில் ஒலிக்காது. கண்காணிப்பு செயலில் இருக்க " +
                    "வேண்டும்; இடைநிறுத்தப்பட்ட அளவீடு மீண்டும் தொடங்கும். இது சார்ஜர் உள்ளீட்டு சக்தி அல்ல. " +
                    "எந்தச் செயலியையும் நிறுத்தாது, குளிர்விக்கவும் செய்யாது.",
            ),
            topic(
                "Mobile data and the daily 4G limit",
                "மொபைல் தரவு மற்றும் தினசரி 4G வரம்பு",
                "Mobile → Data shows today's mobile data and Wi-Fi data separately, plus your recharge total. " +
                    "If your plan gives 1.5 GB, 2 GB or 3 GB a day, set Daily 4G limit once: the app then shows " +
                    "what is left today with a bar, and it starts again at midnight by itself. Nothing is reset " +
                    "by hand, and Wi-Fi is never counted.",
                "மொபைல் → தரவு என்பதில் இன்றைய மொபைல் மற்றும் Wi-Fi தரவு தனித்தனியாகவும், ரீசார்ஜ் மொத்தமும் தெரியும். " +
                    "உங்கள் திட்டம் நாளொன்றுக்கு 1.5, 2 அல்லது 3 GB தந்தால் 'தினசரி 4G வரம்பு' ஒருமுறை அமைக்கவும்: " +
                    "இன்று மீதம் எவ்வளவு என்பதை பட்டையுடன் காட்டும், நள்ளிரவில் தானாகவே மீண்டும் தொடங்கும். " +
                    "கைமுறை மீட்டமைப்பு தேவையில்லை; Wi-Fi எப்போதும் கணக்கில் வராது.",
            ),
            topic(
                "Nearby cell towers and location",
                "அருகிலுள்ள செல் டவர்கள் மற்றும் இருப்பிடம்",
                "Mobile → Data can list the towers your SIM can see: the serving cell and its neighbours, " +
                    "with PCI/TAC and dBm. Android shares that list only with apps that have Precise " +
                    "location — Approximate is not enough — and some carriers hide it. Allow it on that " +
                    "screen; Live Guard reads it only while the screen is open, never in the background, " +
                    "and nothing is uploaded.",
                "மொபைல் → தரவு என்பதில் உங்கள் சிம் பார்க்கும் டவர்களைப் பட்டியலிடலாம்: பயன்பாட்டில் உள்ள செல், " +
                    "அதன் அண்டை செல்கள், PCI/TAC மற்றும் dBm உடன். அந்தப் பட்டியலை Android 'துல்லியமான' " +
                    "இருப்பிடம் உள்ள ஆப்களுக்கு மட்டுமே தரும் — தோராயமானது போதாது — சில நிறுவனங்கள் அதை " +
                    "மறைக்கின்றன. அத்திரையிலேயே அனுமதி தாருங்கள்; திரை திறந்திருக்கும்போது மட்டுமே கைபேசி காவலன் " +
                    "அதைப் படிக்கும், பின்னணியில் ஒருபோதும் படிக்காது, எதுவும் பதிவேற்றப்படுவதில்லை.",
            ),
            topic(
                "SIM signal pill, news timing and steady startup",
                "சிம் சிக்னல் பட்டி, செய்தி நேரம் மற்றும் நிலையான தொடக்கம்",
                "Home → Phone, network & security → Status Bar Pill & LED Meter lets you choose First SIM (default), Both SIMs or Off for the signal text. The pill now shows coloured percentages only, left to right in physical-slot order, with no S1/S2 labels and no ≈: 46% then 76% means the first installed SIM, then the second. Each percentage is a rough estimate of where that subscription's own measured dBm sits inside its radio's range — not reception reliability, not Android's four bars, and not a speed promise. Android gives very poor readings the same small number, so read the colour (red low, yellow middle, green high) and the trend, not the last digit. Unavailable signal and mobile details are hidden, never shown as zero or an error. If the normal signal is missing, only the registered serving cell of the current query can replace it, never a stronger neighbour and never another SIM; that fallback needs an already-granted precise-location permission while the app is visible and exactly one active SIM, and a dated sample older than a minute is refused. Some phones never date a cell sample (or date it in a different unit); Live Guard then uses the registered cell from that same on-screen query and says so, instead of hiding a real reading forever. No new permission prompt, background cell poller or tower-identity storage/upload. Allow Phone permission and overlay permission yourself; ordinary per-SIM readings need no location. Charging keeps watts-only; unplugging restores data and signal plus two four-band rows: fastest CPU clock relative to its maximum (not CPU workload) and RAM used. Bands fill dark green, green, amber, red; unavailable rows are hidden. G/M/B indicate measured internet response quality; N means Android has no validated internet and ? is unknown. The SIM percentage is signal strength, not internet quality. Your move/drag/resize and Wi-Fi hiding choices are unchanged. News: Home shows the headlines already saved on the phone as soon as it opens, and an automatic fresh fetch waits one minute after opening so a slow phone is not asked to open many feeds at once; Read and Refresh still work immediately. Voice → News language defaults to Tamil + English-to-Tamil translation when no language was saved; every explicit earlier choice is preserved. Translation needs a working provider and must not invent a result on failure.",
                "முகப்பு → Phone, network & security → Status Bar Pill & LED Meter பகுதியில் முதல் சிம் (இயல்பு), இரு சிம்கள் அல்லது வேண்டாம் என்பதைத் தேர்ந்தெடுக்கலாம். பட்டியில் இப்போது நிறமுள்ள சதவீதங்கள் மட்டுமே, இடமிருந்து வலமாக சிம் இட வரிசையில்; S1/S2 குறியோ ≈ குறியோ இல்லை: 46% பின்னர் 76% என்றால் முதலில் பொருத்திய சிம், பிறகு இரண்டாவது. ஒவ்வொரு சதவீதமும் அந்த சிம்மின் அளந்த dBm அதன் ரேடியோ வரம்புக்குள் எங்கே உள்ளது என்பதன் தோராயம் — வரவேற்பு நம்பகத்தன்மையோ ஆண்ட்ராய்டின் நான்கு பட்டைகளோ வேக உறுதியோ அல்ல. மிக மோசமான அளவுகளுக்கும் ஆண்ட்ராய்டு சிறிய எண்ணையே தரும்; எனவே நிறத்தையும் (சிவப்பு குறைவு, மஞ்சள் நடுத்தரம், பச்சை அதிகம்) போக்கையும் பாருங்கள், கடைசி இலக்கத்தை அல்ல. கிடைக்காத சிக்னல்/மொபைல் விவரங்கள் பூஜ்ஜியம் அல்லது பிழையாகக் காட்டாமல் மறைக்கப்படும். வழக்கமான சிக்னல் இல்லாவிட்டால் இப்போது அளந்த இணைந்த செல் மட்டுமே மாற்றாகும்; வலுவான அண்டை டவர் அல்ல, வேறு சிம் அல்ல. அதற்கு ஏற்கனவே வழங்கிய துல்லிய இருப்பிட அனுமதி, திரையில் திறந்த செயலி, செயலில் ஒரே சிம் தேவை; ஒரு நிமிடத்துக்கு முற்பட்ட தேதியுள்ள அளவு நிராகரிக்கப்படும். சில போன்கள் செல் அளவுக்கு தேதியே தருவதில்லை (அல்லது வேறு அலகில் தரும்); அப்போது அதே திரை அளவீட்டின் இணைந்த செல்லைப் பயன்படுத்தி அதைத் தெளிவாகச் சொல்கிறோம் — உண்மையான அளவை என்றென்றும் மறைப்பதில்லை. புதிய அனுமதிக் கேள்வி, பின்னணி செல் சுழற்சி, டவர் அடையாளச் சேமிப்பு/பதிவேற்றம் இல்லை. தொலைபேசி மற்றும் மேலடுக்கு அனுமதிகளை நீங்களே வழங்க வேண்டும்; வழக்கமான தனிச் சிம் வாசிப்பிற்கு இருப்பிட அனுமதி தேவையில்லை. சார்ஜில் வாட்ஸ் மட்டும்; அகற்றியதும் தரவு, சிக்னல் மற்றும் நான்கு வண்ண விளக்குகளுடன் CPU கடிகார வேக விகிதம் (வேலைச்சுமை அல்ல), RAM பயன்பாடு வரும். வரிசை அடர் பச்சை, பச்சை, மஞ்சள், சிவப்பு; கிடைக்காத வரி மறையும். G/M/B இணைய பதில் தரம்; N சரிபார்க்கப்பட்ட இணையம் இல்லை, ? தெரியவில்லை. சிம் சதவீதம் இணைய தரம் அல்ல. நகர்த்தல்/அளவு/Wi-Fi விருப்பங்கள் தொடரும். செய்திகள்: செயலி திறக்கும்போது போனில் சேமித்த செய்திகள் உடனே தெரியும்; தானியங்கி புதிய செய்தி சேகரிப்பு திறந்த ஒரு நிமிடம் கழித்துதான் தொடங்கும் — மெதுவான போனில் பல ஊட்டங்கள் ஒரே நேரத்தில் திறக்கப்படுவதைத் தவிர்க்க. வாசி/புதுப்பி உடனே வேலை செய்யும். குரல் → செய்தி மொழி பகுதியில் முன்பு மொழி சேமிக்காவிட்டால் தமிழ் + ஆங்கிலத்திலிருந்து தமிழாக்கம் இயல்பு; முன்பு தேர்ந்தெடுத்த மொழி மாறாது. மொழிபெயர்ப்பு சேவைக்கு இணைப்பு தேவை; தோல்வியில் கற்பனை மொழிபெயர்ப்பு வராது.",
            ),
            topic(
                "My plan and the pill colours",
                "என் திட்டம் மற்றும் பட்டி நிறங்கள்",
                "Mobile → My plan records your recharge: daily or total data, amount, start date, duration, optional booster and unlimited 5G. Enter the pack total, not what is left today. The data count stays neutral rather than flashing as a warning. Your own plan entries are not carrier billing; correct them when needed.",
                "Mobile → என் திட்டம் பகுதியில் தினசரி அல்லது மொத்த தரவு, தொடக்கத் தேதி, கால அளவு, பூஸ்டர் மற்றும் வரம்பற்ற 5G பதிவிடலாம். இன்று மீதமல்ல, பேக்கின் மொத்தத்தை உள்ளிடவும். தரவு எண்ணிக்கை எச்சரிக்கையாக மின்னாது. உங்கள் பதிவு நிறுவனத்தின் கணக்கு அல்ல; தேவைப்பட்டால் சரிசெய்யவும்.",
            ),
            topic(
                "4G and 5G counted separately",
                "4G மற்றும் 5G தனித்தனி கணக்கு",
                "Android keeps one mobile counter, so Live Guard samples it and files each increase under the radio " +
                    "that was active at that moment. Set a 5G plan as unlimited and only your 4G is counted. " +
                    "The Auto / On / Off buttons under the radio card decide whether the app identifies 4G and 5G " +
                    "at all; Off leaves one mobile total, as older versions did.",
                "Android ஒரே மொபைல் கணக்கைத்தான் வைத்திருக்கிறது; எனவே கைபேசி காவலன் அதை அளந்து, அந்த நேரத்தில் " +
                    "இயங்கிய ரேடியோவின் கீழ் ஒவ்வொரு கூட்டத்தையும் சேர்க்கிறது. 5G திட்டம் வரம்பற்றது எனில் 4G மட்டும் " +
                    "கணக்கிடப்படும். ரேடியோ அட்டையின் கீழ் உள்ள Auto / On / Off 4G, 5G அடையாளத்தை முடக்கவும் இயக்கவும் உதவும்; " +
                    "Off எனில் பழைய பதிப்புகளைப் போல ஒரே மொபைல் மொத்தம்.",
            ),
            topic(
                "Voice announcements and calls",
                "குரல் அறிவிப்புகள் மற்றும் அழைப்புகள்",
                "Voice defaults ON with 10 Studio Ultra-HD online voices (5 Male + 5 Female) and automatic daily " +
                    "Male ↔ Female rotation. Only online HD voices are used; offline or service failures wait " +
                    "without a robotic fallback. It can tell you about charging, battery heat, transport changes (Wi-Fi ⇄ " +
                    "mobile) and 4G ⇄ 5G hops in Tamil or English. Nothing is ever spoken during a phone call: " +
                    "announcements wait and show \"Blocked: phone call in progress\".",
                "குரல் அறிவிப்பு இயல்பாகவே (Default ON) 10 ஸ்டுடியோ Ultra-HD ஆன்லைன் குரல்களுடன் (5 ஆண் + 5 பெண்) " +
                    "தினமும் ஆண் ↔ பெண் தானியங்கி மாற்றத்துடன் இயங்கும். ஆன்லைன் HD குரல் மட்டுமே; இணையம் அல்லது " +
                    "சேவை கிடைக்காதபோது இயந்திரக் குரலுக்கு மாறாமல் காத்திருக்கும். சார்ஜிங், பேட்டரி வெப்பம், Wi-Fi ⇄ மொபைல் மற்றும் 4G ⇄ 5G மாற்றங்களைத் " +
                    "தமிழ் அல்லது ஆங்கிலத்தில் கூறும். தொலைபேசி அழைப்பின்போது எதுவும் ஒலிக்காது (\"தடுக்கப்பட்டது: " +
                    "தொலைபேசி அழைப்பு நடைபெறுகிறது\").",
            ),
            topic(
                "Rain and cyclone voice alerts",
                "மழை மற்றும் புயல் குரல் எச்சரிக்கை",
                "When switched on, Live Guard watches short-range rainfall and cyclone advisories without sending " +
                    "daily routine weather spam. Normal 30-minute rain alerts stay silent during Quiet Hours, while " +
                    "very heavy rain and cyclone warnings speak at any hour (still muted during live phone calls). " +
                    "If phone GPS is on, location is automatic; if GPS is off, search your PIN code or village name " +
                    "(such as 622301 or alangudi 622301) and pick your exact town once.",
                "இயக்கும்போது, தினசரி சாதாரண வானிலை தொந்தரவு இல்லாமல் மழை மற்றும் புயல் முன்னறிவிப்பை கைபேசி காவலன் " +
                    "கண்காணிக்கும். சாதாரண 30 நிமிட மழை முன்னறிவிப்பு அமைதி நேரத்தில் ஒலிக்காது; ஆனால் மிகக் கனமழை " +
                    "மற்றும் புயல் எச்சரிக்கைகள் இரவு-பகல் எப்போதும் ஒலிக்கும் (தொலைபேசி அழைப்பின்போது மட்டும் காத்திருக்கும்). " +
                    "GPS இயக்கத்தில் இருந்தால் இடம் தானாகத் தேர்ந்தெடுக்கப்படும்; GPS அணைந்திருந்தால் உங்கள் PIN எண் " +
                    "அல்லது ஊர்ப் பெயரை (உதா: 622301 அல்லது alangudi 622301) தேடி ஒருமுறை சேமிக்கலாம்.",
            ),
            topic(
                "Updating Live Guard",
                "லைவ் கார்டைப் புதுப்பித்தல்",
                "A read-only check reads public stable-release metadata at most once per rolling 24 hours when the app opens or resumes. If a newer stable version is found, an in-app notice appears. Tap it to open this app’s section of the official website in your browser, then download there and follow Android’s normal confirmation. This app never downloads or installs APKs. Checks depend on opening the app, connectivity and available release metadata, so they are not guaranteed. Stop if a security warning appears.",
                "செயலி திறக்கும்போது அல்லது மீண்டும் முன்வரும்போது, நாளுக்கு ஒருமுறை அதிகபட்சம் பொதுப் பதிப்பு விவரங்கள் மட்டும் தானாகச் சரிபார்க்கப்படும். புதிய நிலையான பதிப்பு இருந்தால் செயலிக்குள் அறிவிப்பு வரும். அதைத் தொட்டு அதிகாரப்பூர்வ இணையதளத்தை உலாவியில் திறந்து, அங்கே பதிவிறக்கி Android காட்டும் வழக்கமான உறுதிப்படுத்தலைப் பின்பற்றவும். இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது. சரிபார்ப்பு செயலியைத் திறப்பது, இணைய இணைப்பு, வெளியீட்டு விவரங்கள் கிடைப்பதைப் பொறுத்தது; வெற்றி உறுதி இல்லை. பாதுகாப்பு எச்சரிக்கை வந்தால் நிறுத்துங்கள்.",
            ),
            topic(
                "Smart news headlines reader & auto screen-off announcements",
                "இன்றைய செய்திகள் வாசிப்பு & திரை அணைந்த நேரத் தானியங்கி அறிவிப்பு",
                "Live Guard fetches today's real Tamil headlines when Tamil is selected, and today's real English " +
                    "headlines when English is selected. Noisy prefixes (Breaking News, Just Now, Video tags), " +
                    "timestamps, trailing site tags, and incomplete clickbait teasers are automatically filtered out. " +
                    "Tap 'Read today's news' on Home or inside Today's headlines to listen anytime (with a Stop button), " +
                    "or configure the automatic interval (ON by default at 3h, selectable 30m / 1h / 2h / 3h) in Settings — automatic news speaks ONLY " +
                    "new unannounced headlines when the screen is OFF, outside night Quiet Hours, and when no phone call " +
                    "or other music/video is playing.",
                "லைவ் கார்டில் தமிழ் தேர்ந்தெடுத்தால் இன்றைய தமிழ் செய்திகளும், ஆங்கிலம் தேர்ந்தெடுத்தால் இன்றைய ஆங்கிலச் " +
                    "செய்திகளும் காட்டப்பட்டு வாசிக்கப்படும். 'Breaking News', 'Just Now', 'காணொளி:', நேரக் குறிப்புகள் மற்றும் " +
                    "முழுமையற்ற கிளிக்பெய்ட் வரிகள் தானாகவே நீக்கப்படும். முகப்பு அல்லது செய்திப் பட்டியலில் 'இன்றைய செய்தி படி' " +
                    "பொத்தானால் எப்போதும் கேட்கலாம்; தானியங்கி செய்தி அறிவிப்பு இயல்பாக 3 மணி (3h) இடைவெளியில் இயங்கும் " +
                    "(30 நிமி / 1 மணி / 2 மணி / 3 மணி மாற்றலாம்) — திரை அணைந்திருக்கும்போது, அழைப்பு/பாடல் இல்லாத நேரத்தில், " +
                    "ஏற்கனவே வாசிக்காத புதிய செய்திகளை மட்டுமே வாசிக்கும்.",
            ),
            topic(
                "Rain charts and storm alerts",
                "மழை வரைபடமும் புயல் எச்சரிக்கைகளும்",
                "When enabled, rain and storm checks use the configured current or saved place and depend on permission, connectivity, provider coverage and Android background scheduling. The app and a sufficiently sized weather widget offer 1, 3 and 6 hour charts. Bars show supplied samples only; gaps do not mean dry weather and hourly/model outlook is not minute-precision rain. Fresh rain alerts can include a chart in the expanded notification; appearance depends on Android. The optional Tom Orrow link opens a separate service. Forecasts are not official warnings: follow IMD and SACHET for emergency information.",
                "இயக்கிய மழை மற்றும் புயல் சரிபார்ப்பு தேர்ந்தெடுத்த தற்போதைய அல்லது சேமித்த இடத்தையும், அனுமதி, இணையம், வழங்குநர் தரவு மற்றும் Android பின்னணி நேரத்தையும் சார்ந்தது. செயலியிலும் போதிய அளவுள்ள வானிலை விட்ஜெட்டிலும் 1, 3, 6 மணி வரைபடம் உள்ளது. வழங்கப்பட்ட அளவுகள் மட்டுமே காட்டப்படும்; இடைவெளி மழையில்லை என்று பொருளல்ல; மணிநேர மாதிரி முன்னறிவிப்பு நிமிடத் துல்லியம் அல்ல. புதிய மழை அறிவிப்பை விரிவாக்கினால் வரைபடம் வரலாம்; தோற்றம் Android-ஐப் பொறுத்தது. விருப்ப Tom Orrow இணைப்பு தனி சேவையைத் திறக்கும். முன்னறிவிப்பு அதிகாரப்பூர்வ எச்சரிக்கை அல்ல; அவசர தகவலுக்கு IMD மற்றும் SACHET-ஐப் பின்பற்றவும்.",
            ),
            topic(
                "The other RP Ideas apps",
                "மற்ற RP Ideas செயலிகள்",
                "About lists our RP Ideas apps with their official release pages and website links, so you can " +
                    "read what changed or download a fresh copy. Tapping an app that is installed on this phone opens " +
                    "it; tapping one that is not opens its release page.",
                "About பகுதியில் நமது செயலிகளின் அதிகாரப்பூர்வ வெளியீட்டுப் பக்கங்கள் உள்ளன; என்ன மாறியது " +
                    "என்பதைப் படிக்கலாம் அல்லது புதிய நகலைப் பதிவிறக்கலாம். நிறுவிய செயலியைத் தொட்டால் உடனே திறக்கும்.",
            ),
        ),
    )

    // ---------------------------------------------------------------------------------------
    // Ramesh Radio
    // ---------------------------------------------------------------------------------------
    val rameshRadio = GuideContent(
        intro = "Ramesh Radio plays Tamil FM stations from the internet and your own audio files. " +
            "Tap a topic to open it.",
        introTa = "ரமேஷ் ரேடியோ இணையத்திலிருந்து தமிழ் FM நிலையங்களையும் உங்கள் சொந்த ஒலிக் கோப்புகளையும் " +
            "இயக்கும். ஒரு தலைப்பைத் தொட்டு விரிவாக்குங்கள்.",
        topics = listOf(
            topic("Local continuous, random and repeat", "உள்ளூர் தொடர்ச்சி, சீரற்ற வரிசை, மீண்டும் இயக்கம்", "Choose a folder for a local queue. Continuous is on by default; turn it off to pause after the current track. Random uses the player shuffle order; Repeat is off, one or all. These settings are remembered for local files, not live radio stations.", "உள்ளூர் பாடல் வரிசைக்குக் கோப்புறையைத் தேர்ந்தெடுக்கவும். இயல்பாகத் தொடர்ச்சி இயக்கத்தில் இருக்கும்; அதை நிறுத்தினால் தற்போதைய பாடலுடன் இடைநிறுத்தப்படும். சீரற்ற வரிசை, ஒரு பாடலை மீண்டும் இயக்குதல், அனைத்தையும் மீண்டும் இயக்குதல் ஆகியவை உள்ளன. இவை உள்ளூர் கோப்புகளுக்கான சேமித்த அமைப்புகள்; நேரடி வானொலிக்கானவை அல்ல."),
            topic(
                "Playing a live station",
                "நேரடி நிலையம் இயக்குதல்",
                "Open the station list, tap a station, and playback starts. Opening the app starts the " +
                    "station you played last; More has a switch to open quietly instead. Live radio has no " +
                    "\"forward\": the seek bar shows LIVE and moves only inside the few seconds the app has " +
                    "already buffered. If a station does not start, it is usually the station's own server; " +
                    "try another station before changing anything.",
                "நிலையப் பட்டியலைத் திறந்து ஒரு நிலையத்தைத் தட்டுங்கள், இயக்கம் தொடங்கும். ஆப்பைத் திறந்தால் " +
                    "நீங்கள் கடைசியாகக் கேட்ட நிலையம் தொடங்கும்; அமைதியாகத் திறக்க 'More' பகுதியில் சுவிட்ச் உள்ளது. " +
                    "நேரடி வானொலிக்கு \"முன்னோக்கி\" கிடையாது: சீக் பட்டை LIVE என்று காட்டும், ஏற்கனவே இடையகத்தில் " +
                    "உள்ள சில வினாடிகளுக்குள் மட்டுமே நகரும். நிலையம் தொடங்கவில்லை என்றால் பெரும்பாலும் அந்த " +
                    "நிலையத்தின் சேவையகம்தான் காரணம்; வேறு நிலையத்தை முயற்சியுங்கள்.",
            ),
            topic(
                "Playing a file from your phone",
                "உங்கள் போனிலிருந்து கோப்பு இயக்குதல்",
                "Open the side menu and select Local music. Choose a folder once to list only audio in that folder and its " +
                    "subfolders, or choose Open a file for one item. Tap a song to play it. While a local file is " +
                    "playing, the Local screen and Now Playing sheet show elapsed time, total length and a seek bar; " +
                    "drag it to any point in the recording. Live stations have no total duration and can seek only " +
                    "inside the short buffered window. Folder access is granted by Android's picker; the app does " +
                    "not scan the whole phone.",
                "பக்கப் பட்டியலில் உள்ளூர் பாடல்களைத் தேர்ந்தெடுக்கவும். ஒரு கோப்புறையைத் தேர்ந்தெடுத்தால் அதிலும் அதன் துணைக் " +
                    "கோப்புறைகளிலும் உள்ள ஒலி மட்டும் பட்டியலாகும்; அல்லது ஒரு கோப்பிற்கு கோப்பைத் திற (Open a file)-ஐத் " +
                    "தேர்ந்தெடுக்கவும். பாடலைத் தொட்டு இயக்குங்கள். உள்ளூர் கோப்பு இயங்கும்போது பாடல்கள் (Local) திரையிலும் " +
                    "Now Playing திரையிலும் கடந்த நேரம், மொத்த நீளம், சீக் பட்டை தெரியும்; பதிவின் எந்த இடத்திற்கும் " +
                    "இழுக்கலாம். நேரடி நிலையத்திற்கு மொத்த நேரம் கிடையாது; ஏற்கனவே இடையகத்தில் உள்ள சிறிய " +
                    "பகுதிக்குள் மட்டுமே நகரலாம். கோப்புறை அனுமதியை Android தேர்வி தரும்; போன் முழுவதையும் " +
                    "செயலி ஸ்கேன் செய்யாது.",
            ),
            topic(
                "News and local pages",
                "செய்திகள் மற்றும் உள்ளூர் பக்கங்கள்",
                "The news list and the local page load from their sources when you open them, so they need " +
                    "internet. If a page is empty, it is the source that did not answer; the app does not invent " +
                    "headlines. Reading an item marks it read for that page.",
                "செய்திப் பட்டியலும் உள்ளூர் பக்கமும் திறக்கும்போது அவற்றின் மூலங்களிலிருந்து ஏற்றப்படும்; எனவே " +
                    "இணையம் தேவை. பக்கம் காலியாக இருந்தால் மூலம் பதிலளிக்கவில்லை என்று பொருள்; செயலி செய்திகளை " +
                    "கற்பனையாக உருவாக்காது. ஒரு செய்தியைப் படித்தால் அது அந்தப் பக்கத்தில் படித்ததாகக் குறியிடப்படும்.",
            ),
            topic(
                "Sound controls",
                "ஒலிக் கட்டுப்பாடுகள்",
                "The equalizer, the bass and clarity controls and the recording tools work on audio played " +
                    "inside Ramesh Radio. Android does not let one app equalize another app's sound on every " +
                    "phone, so nothing here claims to change YouTube or your music player.",
                "சமநிலைப்படுத்தி, பாஸ் மற்றும் தெளிவு கட்டுப்பாடுகள், பதிவுக் கருவிகள் அனைத்தும் ரேமஷ் ரேடியோவுக்குள் " +
                    "இயங்கும் ஒலியிலேயே வேலை செய்யும். எல்லா போன்களிலும் ஒரு செயலி மற்றொரு செயலியின் ஒலியை மாற்ற " +
                    "Android அனுமதிக்காது; எனவே YouTube அல்லது உங்கள் இசை செயலியை இது மாற்றும் என்று கூறவில்லை.",
            ),
            topic(
                "Favourites, your stations, and sleep timer",
                "விருப்ப நிலையங்கள், உங்கள் நிலையங்கள், தூக்க நேரம்",
                "Tap the star on a station to add or remove it from Favourites; open the Favourites category " +
                    "to find it again. In More, add your own station with its name and a direct stream URL (prefer " +
                    "HTTPS; some legacy HTTP streams are not encrypted). The Sleep timer stops playback after " +
                    "the selected time. More also has a switch to stop the last station from auto-starting when " +
                    "you open the app; your favourites and settings stay on this phone.",
                "நிலையத்தில் உள்ள நட்சத்திரத்தைத் தொட்டு விருப்பத்தில் சேர்க்கவும் அல்லது நீக்கவும்; மீண்டும் காண " +
                    "விருப்பமானவை (Favourites) வகையைத் திறக்கவும். மேலும் (More) பகுதியில் பெயரும் நேரடி ஒளிபரப்பு இணைப்பும் கொடுத்து " +
                    "உங்கள் நிலையத்தைச் சேர்க்கலாம் (HTTPS விரும்பத்தக்கது; பழைய HTTP இணைப்புகள் குறியாக்கம் " +
                    "செய்யப்படாமல் இருக்கலாம்). தேர்ந்த நேரம் முடிந்ததும் தூக்க நேரக் கணிப்பான் (Sleep timer) ஒலிப்பை நிறுத்தும். " +
                    "செயலியைத் திறக்கும்போது கடைசி நிலையம் தானாகத் தொடங்குவதை மேலும் (More)-இல் முடக்கலாம்; விருப்பங்களும் " +
                    "அமைப்புகளும் இந்தப் போனிலேயே இருக்கும்.",
            ),
            topic(
                "Weather alert settings",
                "வானிலை எச்சரிக்கை அமைப்புகள்",
                "Open the side menu, choose Settings & more, then Weather alert settings. Turn alerts on or off and manage your saved places. When enabled, forecast checks can send saved coordinates to a weather provider. If device location is on and you have not made an explicit choice, weather may be enabled automatically; switching it off saves your choice.",
                "பக்கப் பட்டியலில் அமைப்புகள் மற்றும் மேலும், பிறகு வானிலை எச்சரிக்கை அமைப்புகளைத் திறக்கவும். எச்சரிக்கைகளை இயக்கலாம் அல்லது நிறுத்தலாம்; சேமித்த ஊர்களை நிர்வகிக்கலாம். இயக்கத்தில் இருந்தால் ஊரின் ஆயத்தொலைகள் வானிலைச் சேவைக்கு அனுப்பப்படலாம். முன்பு தேர்வு செய்யாத நிலையில் கைபேசியின் இருப்பிடம் இயக்கத்தில் இருந்தால் வானிலை தானாக இயங்கலாம்; அதை நிறுத்தினால் உங்கள் தேர்வு சேமிக்கப்படும்.",
            ),
            topic(
                "Updating Ramesh Radio",
                "ரமேஷ் ரேடியோவைப் புதுப்பித்தல்",
                "A read-only check reads public stable-release metadata at most once per rolling 24 hours when the app opens or resumes. If a newer stable version is found, an in-app notice appears. Tap it to open this app’s section of the official website in your browser, then download there and follow Android’s normal confirmation. This app never downloads or installs APKs. Checks depend on opening the app, connectivity and available release metadata, so they are not guaranteed. Stop if a security warning appears.",
                "செயலி திறக்கும்போது அல்லது மீண்டும் முன்வரும்போது, நாளுக்கு ஒருமுறை அதிகபட்சம் பொதுப் பதிப்பு விவரங்கள் மட்டும் தானாகச் சரிபார்க்கப்படும். புதிய நிலையான பதிப்பு இருந்தால் செயலிக்குள் அறிவிப்பு வரும். அதைத் தொட்டு அதிகாரப்பூர்வ இணையதளத்தை உலாவியில் திறந்து, அங்கே பதிவிறக்கி Android காட்டும் வழக்கமான உறுதிப்படுத்தலைப் பின்பற்றவும். இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது. சரிபார்ப்பு செயலியைத் திறப்பது, இணைய இணைப்பு, வெளியீட்டு விவரங்கள் கிடைப்பதைப் பொறுத்தது; வெற்றி உறுதி இல்லை. பாதுகாப்பு எச்சரிக்கை வந்தால் நிறுத்துங்கள்.",
            ),
        ),
    )

    // ---------------------------------------------------------------------------------------
    // PulseEQ
    // ---------------------------------------------------------------------------------------
    val pulseEq = GuideContent(
        intro = "PulseEQ shapes the sound of audio you play inside it, and can also tune a few phones' " +
            "system sound. Tap a topic to open it.",
        introTa = "பல்ஸ்இக்யூ தனக்குள் இயக்கும் ஒலியின் தன்மையை மாற்றும்; சில போன்களில் கணினி ஒலியையும் " +
            "சரிசெய்யும். ஒரு தலைப்பைத் தொட்டு விரிவாக்குங்கள்.",
        topics = listOf(
            topic("Continuous local playlist", "உள்ளூர் பாடல்களைத் தொடர்ந்து கேட்க", "Choose a folder queues every song inside that folder and its sub-folders in file-manager order, so songs need not be ticked one by one; choose the folder again after adding songs to it. Choose audio files supports multiple selection. Tracks play through the existing DSP in the selected order; Random visits each track once per cycle. Continuous off stops after the current track. Repeat is off, one or all while Continuous is on. Previous/Next change track. The Playlist under the buttons shows every queued song: scroll it and tap a song to play it; the song now loaded is highlighted. The buttons are symbols: the crossed arrows are Random, the loop is Repeat and the infinity sign is Continuous, each lit while on. The queue and modes are saved; document access must still be valid and cloud files must be available offline.", "கோப்புறையைத் தேர்ந்தெடு பொத்தான் அந்தக் கோப்புறையிலும் அதன் உள் கோப்புறைகளிலும் உள்ள எல்லாப் பாடல்களையும் கோப்பு மேலாளர் வரிசையில் சேர்க்கும்; பாடல்களை ஒவ்வொன்றாகத் தேர்ந்தெடுக்க வேண்டியதில்லை. புதிய பாடல்களைச் சேர்த்த பின் கோப்புறையை மீண்டும் தேர்ந்தெடுக்கவும். ஒலிக் கோப்புகளைத் தேர்ந்தெடு பொத்தானில் பல கோப்புகளைத் தேர்ந்தெடுக்கலாம். அவை ஒலி அமைப்புகள் வழியாகத் தொடர்ந்து இயங்கும். சீரற்ற வரிசையில் ஒரு சுற்றில் ஒவ்வொரு பாடலும் ஒருமுறை இயங்கும். தொடர்ச்சியை நிறுத்தினால் தற்போதைய பாடலுடன் நிற்கும். தொடர்ச்சி இயக்கத்தில் இருக்கும்போது ஒரு பாடலையோ அனைத்தையுமோ மீண்டும் இயக்கலாம். பொத்தான்களுக்குக் கீழே உள்ள பாடல் பட்டியல் வரிசையில் உள்ள எல்லாப் பாடல்களையும் காட்டும்: அதை மேலும் கீழும் நகர்த்தி ஒரு பாடலைத் தொட்டால் அது இயங்கும்; தற்போது ஏற்றப்பட்ட பாடல் தனியாக ஒளிரும். பொத்தான்கள் சின்னங்களாக உள்ளன: குறுக்கு அம்புகள் சீரற்ற வரிசை, வளையம் மீண்டும் இயக்கம், முடிவிலிக் குறி தொடர்ச்சி; இயக்கத்தில் இருக்கும்போது ஒளிரும். வரிசையும் அமைப்புகளும் சேமிக்கப்படும். கோப்பு அணுகல் செல்லுபடியாகவும் கோப்புகள் இணையமின்றிக் கிடைக்கவும் வேண்டும்."),
            topic(
                "Choosing a file and playing it",
                "கோப்பைத் தேர்ந்தெடுத்து இயக்குதல்",
                "Tap the folder symbol to choose a folder, or the music-library symbol to choose audio files, then " +
                    "use the play, pause and stop symbols. The time slider shows the " +
                    "current position and the total length. Drag it, or tap anywhere on it, to jump to that part " +
                    "of the song; the time on the left follows your finger and the song jumps when you let go. " +
                    "It works while playing and while paused. When Android cannot read a song's length the " +
                    "slider is switched off for that song. Streaming is not supported in this built-in player.",
                "கோப்புறைச் சின்னத்தைத் தொட்டு ஒரு கோப்புறையையோ, இசை நூலகச் சின்னத்தைத் தொட்டு ஒலிக் கோப்புகளையோ " +
                    "தேர்ந்தெடுத்து, இயக்கு, இடைநிறுத்து, நிறுத்து சின்னங்களைப் " +
                    "பயன்படுத்துங்கள். நேரப் பட்டை தற்போதைய இடத்தையும் மொத்த நீளத்தையும் காட்டும். அதை இழுத்தோ " +
                    "அதன் மேல் தட்டியோ பாடலின் விரும்பிய பகுதிக்குச் செல்லலாம்; இடது பக்க நேரம் விரலைப் பின்தொடரும், " +
                    "விரலை எடுத்ததும் பாடல் அங்கே செல்லும். பாடல் இயங்கும்போதும் இடைநிறுத்தத்திலும் இது வேலை செய்யும். " +
                    "பாடலின் நீளத்தை Android கண்டறிய முடியாவிட்டால் அந்தப் பாடலுக்கு நேரப் பட்டை செயல்படாது. இந்த " +
                    "உள்ளமைந்த இயக்கியில் இணைய ஒலிபரப்பு ஆதரிக்கப்படாது.",
            ),
            topic(
                "The equalizer bands",
                "சமநிலைப்படுத்தி பட்டைகள்",
                "Each slider changes one frequency range: the left side is bass, the middle is voices, and the " +
                    "right side is treble. Small changes sound natural; pulling every band to the top mostly " +
                    "makes it louder and harsher. Preamp lowers the whole curve so big boosts cannot clip.",
                "ஒவ்வொரு ஸ்லைடரும் ஒரு அதிர்வெண் பகுதியை மாற்றும்: இடது பக்கம் பாஸ், நடு பகுதி குரல்கள், " +
                    "வலது பக்கம் ட்ரெபிள். சிறிய மாற்றங்கள் இயல்பாக ஒலிக்கும்; எல்லாப் பட்டைகளையும் மேலே " +
                    "இழுத்தால் பெரும்பாலும் சத்தம் கூடும், கடினமாகும். Preamp முழு வளைவையும் தாழ்த்தி, " +
                    "அதிகரிப்புகள் சிதைவடையாமல் தடுக்கும்.",
            ),
            topic(
                "Presets",
                "முன்னமைவுகள்",
                "A preset is only a saved set of band positions. Loading one does not change your file, and you " +
                    "can move any band afterwards. To keep your own curve, tap Save on the Bands tab or Save " +
                    "current on the Presets tab and give it a name; it then appears under Your saved curves. " +
                    "Tap it to load it; the bin symbol deletes it after asking. Saving again under the same " +
                    "name replaces the old curve. Up to 30 curves are kept on this phone; they are not " +
                    "uploaded anywhere.",
                "முன்னமைவு என்பது பட்டைகளின் நிலைகளின் சேமிக்கப்பட்ட தொகுப்பு மட்டுமே. ஒன்றை ஏற்றினால் உங்கள் " +
                    "கோப்பு மாறாது; பிறகு எந்தப் பட்டையையும் நகர்த்தலாம். உங்கள் சொந்த வளைவை வைத்துக்கொள்ள, " +
                    "பட்டைகள் பக்கத்தில் சேமி அல்லது முன்னமைவுகள் பக்கத்தில் தற்போதையதைச் சேமி என்பதைத் தொட்டு " +
                    "ஒரு பெயர் கொடுங்கள்; அது நீங்கள் சேமித்த வளைவுகள் பகுதியில் தோன்றும். அதைத் தொட்டால் " +
                    "ஏற்றப்படும்; குப்பைத்தொட்டிச் சின்னம் கேட்டுவிட்டு நீக்கும். அதே பெயரில் மீண்டும் சேமித்தால் " +
                    "பழைய வளைவு மாற்றப்படும். 30 வளைவுகள் வரை இந்தப் போனில் மட்டுமே சேமிக்கப்படும்; எங்கும் " +
                    "பதிவேற்றப்படாது.",
            ),
            topic(
                "Reset and bypass",
                "மீட்டமை, பைபாஸ்",
                "Drag a band to change its frequency range; double-tap its label to return just that band to " +
                    "zero. Reset to flat clears the whole curve. Bypass temporarily turns processing off without " +
                    "erasing the curve, so you can compare the original and adjusted sound.",
                "ஒரு அதிர்வெண் பகுதியை மாற்ற அதன் பட்டையை இழுக்கவும்; அந்தப் பட்டையை மட்டும் பூஜ்யத்திற்குத் " +
                    "திருப்ப அதன் பெயரை இருமுறை தட்டவும். Reset to flat முழு வளைவையும் சமமாக்கும். Bypass " +
                    "வளைவை அழிக்காமல் செயலாக்கத்தைத் தற்காலிகமாக அணைத்து, அசல் ஒலியுடன் ஒப்பிட உதவும்.",
            ),
            topic(
                "This song's sound",
                "இந்தப் பாடலின் ஒலி",
                "On the Player tab, a few seconds after a song starts, This song's sound names the strongest and " +
                    "the weakest of six sound ranges, from Deep bass to Treble. Tap it to see all six as plain " +
                    "bars. The strongest range reads 0 dB and the others show how far below it they are. The " +
                    "numbers beside each name are the faders of that range on the Bands tab. It is measured " +
                    "from the song file itself, before the equalizer, as an average of the part played so far, " +
                    "so it describes the song and does not change when you move a fader. It is a guide to the " +
                    "balance of the recording, not a measurement of your speakers or of sound quality. The " +
                    "moving light display of earlier versions was removed in 1.14 because it kept the " +
                    "processor busy all the time.",
                "இயக்கி பக்கத்தில், ஒரு பாடல் தொடங்கிய சில விநாடிகளில், இந்தப் பாடலின் ஒலி என்ற பகுதி ஆழ்ந்த பேஸ் " +
                    "முதல் உயர் ஒலி வரையான ஆறு ஒலி வரம்புகளில் மிக வலுவானதையும் மிகக் குறைவானதையும் காட்டும். " +
                    "அதைத் தொட்டால் ஆறும் எளிய பட்டைகளாகத் தெரியும். மிக வலுவான வரம்பு 0 dB எனக் காட்டப்படும்; " +
                    "மற்றவை அதைவிட எவ்வளவு குறைவு என்பதைக் காட்டும். ஒவ்வொரு பெயருக்கும் அருகிலுள்ள எண்கள் " +
                    "பட்டைகள் பக்கத்தில் அந்த வரம்பின் கட்டுப்பாடுகளைக் குறிக்கும். இது சமநிலையாக்கிக்கு முன், " +
                    "பாடல் கோப்பிலிருந்தே, இதுவரை ஒலித்த பகுதியின் சராசரியாக அளக்கப்படுகிறது; எனவே அது பாடலை " +
                    "விவரிக்கிறது, கட்டுப்பாட்டை நகர்த்தினால் மாறாது. இது பதிவின் ஒலிச் சமநிலைக்கான வழிகாட்டி " +
                    "மட்டுமே; உங்கள் ஒலிபெருக்கிகளின் அல்லது ஒலித் தரத்தின் அளவீடு அல்ல. முந்தைய பதிப்புகளில் " +
                    "இருந்த நகரும் ஒளிக் காட்சி, செயலியை எப்போதும் வேலையில் வைத்திருந்ததால் 1.14-இல் நீக்கப்பட்டது.",
            ),
            topic(
                "Changing other apps' sound",
                "மற்ற செயலிகளின் ஒலியை மாற்றுதல்",
                "Only a few phones let one app tune the sound of other apps, and it depends on the maker and the " +
                    "Android version. The app says plainly whether this phone allows it; where it does not, " +
                    "PulseEQ only shapes its own playback. Nothing here can be forced on a phone that refuses.",
                "சில போன்களில் மட்டுமே ஒரு செயலி மற்ற செயலிகளின் ஒலியை மாற்ற முடியும்; அது தயாரிப்பாளரையும் " +
                    "Android பதிப்பையும் பொறுத்தது. இந்தப் போன் அனுமதிக்கிறதா என்பதை செயலி தெளிவாகக் கூறும்; " +
                    "இல்லாத போன்களில் பல்ஸ்இக்யூ தன் இயக்கத்தை மட்டுமே மாற்றும். மறுக்கும் போனில் எதையும் " +
                    "வலுக்கட்டாயமாகச் செய்ய முடியாது.",
            ),
            topic(
                "Updating PulseEQ",
                "பல்ஸ்இக்யூவைப் புதுப்பித்தல்",
                "PulseEQ reads public stable-release metadata at most once per day when opened or resumed. A newer stable release shows an in-app notice; Update opens the official website in the browser. INTERNET is used only for this metadata check, which sends no audio. PulseEQ never downloads or installs APKs. Checks depend on app use, connectivity and available metadata. Stop if a security warning appears.",
                "பல்ஸ்இக்யூ திறக்கும்போது அல்லது முன்வரும்போது நாளுக்கு ஒருமுறை பொதுப் பதிப்பு விவரங்களை மட்டும் சரிபார்க்கும். புதிய நிலையான பதிப்பு இருந்தால் அறிவிப்பு வரும்; புதுப்பிப்பு பொத்தான் அதிகாரப்பூர்வ இணையதளத்தை உலாவியில் திறக்கும். இந்தச் சரிபார்ப்பிற்கே இணையம் பயன்படுத்தப்படும்; ஒலி அனுப்பப்படாது. APK-ஐ செயலி பதிவிறக்கவோ நிறுவவோ செய்யாது. சரிபார்ப்பு பயன்பாடு, இணைப்பு, வெளியீட்டு விவரங்களைப் பொறுத்தது. பாதுகாப்பு எச்சரிக்கை வந்தால் நிறுத்துங்கள்.",
            ),
        ),
    )

    // ---------------------------------------------------------------------------------------
    // RP Vocal Remover Studio
    // ---------------------------------------------------------------------------------------
    val vocalRemover = GuideContent(
        intro = "RP Vocal Remover Studio takes the singing out of a song on this phone. Nothing is uploaded. " +
            "Tap a topic to open it.",
        introTa = "வோக்கல் ரிமூவர் ஸ்டுடியோ பாடலின் பாடும் குரலை இந்தப் போனிலேயே பிரிக்கும். எதுவும் " +
            "பதிவேற்றப்படாது. ஒரு தலைப்பைத் தொட்டு விரிவாக்குங்கள்.",
        topics = listOf(
            topic(
                "First steps",
                "முதல் படிகள்",
                "The first time, the app downloads its processing model, which needs internet; after that it " +
                    "works offline. Choose one or more MP3 files, select Slow, Medium or Fast, then start the " +
                    "queue. Keep the phone cool and connected to power for long songs; you can pause or cancel " +
                    "the job from its progress card.",
                "முதல் முறை செயலாக்க மாதிரியைப் பதிவிறக்கும்; அதற்கு இணையம் தேவை, பிறகு இணையம் இல்லாமலும் " +
                    "இயங்கும். ஒன்று அல்லது பல MP3 கோப்புகளைத் தேர்ந்தெடுத்து Slow, Medium அல்லது Fast முறையைத் " +
                    "தேர்ந்து வரிசையைத் தொடங்குங்கள். நீண்ட பாடலுக்கு போனைக் குளிர்ச்சியாகவும் மின்சாரத்தில் " +
                    "இணைத்தும் வைத்திருங்கள்; முன்னேற்ற அட்டையிலிருந்து இடைநிறுத்தவோ ரத்து செய்யவோலாம்.",
            ),
            topic(
                "Choosing a processing speed",
                "செயலாக்க வேகத்தைத் தேர்வு",
                "Slow uses one inference thread and longer cool-downs for lower device load. Medium balances " +
                    "time and CPU use. Fast can use more threads when Android reports a normal thermal state; it " +
                    "may run hotter and is not guaranteed to finish sooner on every phone. The app may pause a " +
                    "job for safety and show you what to do next.",
                "Slow ஒரு inference thread மற்றும் நீண்ட குளிர்விப்பு இடைவெளிகளைப் பயன்படுத்தி சாதனச் சுமையைக் " +
                    "குறைக்கும். Medium நேரத்தையும் CPU பயன்பாட்டையும் சமப்படுத்தும். Android வெப்ப நிலை இயல்பாக " +
                    "இருக்கும்போது Fast அதிக thread-களைப் பயன்படுத்தலாம்; போன் அதிகம் சூடாகலாம், எல்லா " +
                    "போன்களிலும் விரைவாக முடியும் என உறுதி இல்லை. பாதுகாப்பிற்காக வேலை இடைநிறுத்தப்பட்டால் " +
                    "அடுத்து என்ன செய்ய வேண்டும் என்பதைச் செயலி காட்டும்.",
            ),
            topic(
                "What you get",
                "என்ன கிடைக்கும்",
                "The first pass saves a separate instrumental stereo WAV in Music/Vocal Remover Studio. The " +
                    "original is never changed. Listen to the WAV before doing anything else; if singing remains, " +
                    "you can start one optional extra-reduction pass, which may also soften some instruments and " +
                    "creates another separate WAV.",
                "முதல் சுற்று Music/Vocal Remover Studio-வில் தனி இசைக்கருவி ஸ்டீரியோ WAV-ஐச் சேமிக்கும். " +
                    "அசல் கோப்பு எப்போதும் மாறாது. வேறு செயலைச் செய்வதற்கு முன் WAV-ஐக் கேளுங்கள்; பாடுதல் " +
                    "மீதமிருந்தால் விருப்பமான ஒரு கூடுதல் குறைப்புச் சுற்றைத் தொடங்கலாம்; அது சில கருவியிசையையும் " +
                    "மென்மையாக்கி இன்னொரு தனி WAV உருவாக்கும்.",
            ),
            topic(
                "Pause, resume and long files",
                "இடைநிறுத்தம், தொடர்வு, நீண்ட கோப்புகள்",
                "Processing keeps running while the screen is off, and a long song can take many minutes. " +
                    "Pause and resume whenever you like. If Android stops the work because of low memory, heat " +
                    "or a storage problem, the app says so and keeps the job, and you choose when to continue.",
                "திரை அணைந்திருந்தாலும் செயலாக்கம் தொடரும்; நீண்ட பாடலுக்கு பல நிமிடங்கள் ஆகலாம். எப்போது " +
                    "வேண்டுமானாலும் இடைநிறுத்தி மீண்டும் தொடங்குங்கள். நினைவகக் குறைவு, வெப்பம் அல்லது " +
                    "சேமிப்புப் பிரச்சினையால் Android வேலையை நிறுத்தினால், செயலி அதைக் கூறி வேலையை வைத்திருக்கும்; " +
                    "எப்போது தொடர்வது என்பதை நீங்கள் தேர்வு செய்வீர்கள்.",
            ),
            topic(
                "Saving an MP3 as well",
                "MP3 ஆகவும் சேமித்தல்",
                "You can also export a 320 kb/s MP3 for sharing. MP3 is lossy: it throws away some detail to be " +
                    "small, so keep the WAV as the good copy. The MP3 is a separate file; the WAV is not replaced.",
                "பகிர்வதற்காக 320 kb/s MP3 ஆகவும் ஏற்றுமதி செய்யலாம். MP3 இழப்பு வடிவம்: சிறியதாக இருக்கச் சில " +
                    "விவரங்களை விட்டுவிடும், எனவே நல்ல நகலாக WAV-ஐ வைத்திருங்கள். MP3 தனிக் கோப்பு; WAV " +
                    "மாற்றப்படாது.",
            ),
            topic(
                "Playing the result",
                "முடிவை இயக்குதல்",
                "The player stays inside the app, so pause and stop are always on screen, and the volume slider " +
                    "sets how loud this app plays. A bar for jumping to a part of the song is not there yet.",
                "இயக்கி செயலிக்குள்ளேயே இருப்பதால் இடைநிறுத்தம், நிறுத்தம் எப்போதும் திரையில் இருக்கும்; " +
                    "ஒலி அளவு ஸ்லைடர் இந்தச் செயலி எவ்வளவு சத்தமாக இயக்கும் என்பதை அமைக்கும். பாடலின் ஒரு " +
                    "பகுதிக்குத் தாவும் பட்டை இன்னும் இல்லை.",
            ),
            topic(
                "Queue, saved work, and safety pauses",
                "வரிசை, சேமித்த பணி, பாதுகாப்பு இடைநிறுத்தங்கள்",
                "Songs in the queue are processed one at a time. The app saves progress checkpoints so a long " +
                    "job can resume after a restart. A low-memory pause may resume automatically after recovery; " +
                    "thermal, storage and user pauses wait for you. Check the reason shown on the job card, free " +
                    "space or let the phone cool, then tap Resume when it is safe.",
                "வரிசையிலுள்ள பாடல்கள் ஒவ்வொன்றாகச் செயலாக்கப்படும். நீண்ட வேலை மறுதொடக்கத்திற்குப் பிறகும் " +
                    "தொடர முன்னேற்றச் சோதனைப் புள்ளிகளைச் செயலி சேமிக்கும். நினைவகம் குறைந்து நின்றது மீண்டதும் " +
                    "தானாகத் தொடரலாம்; வெப்பம், சேமிப்பு, பயனர் இடைநிறுத்தங்கள் உங்கள் செயலைக் காத்திருக்கும். " +
                    "வேலை அட்டையில் காட்டும் காரணத்தைப் பார்த்து, இடம் காலி செய்யவோ போனை குளிரவைக்கவோ செய்து, " +
                    "பாதுகாப்பானதும் Resume தட்டுங்கள்.",
            ),
            topic(
                "Updating Vocal Remover",
                "வோக்கல் ரிமூவரைப் புதுப்பித்தல்",
                "A read-only check reads public stable-release metadata at most once per rolling 24 hours when the app opens or resumes. If a newer stable version is found, an in-app notice appears. Tap it to open this app’s section of the official website in your browser, then download there and follow Android’s normal confirmation. This app never downloads or installs APKs. Checks depend on opening the app, connectivity and available release metadata, so they are not guaranteed. Stop if a security warning appears.",
                "செயலி திறக்கும்போது அல்லது மீண்டும் முன்வரும்போது, நாளுக்கு ஒருமுறை அதிகபட்சம் பொதுப் பதிப்பு விவரங்கள் மட்டும் தானாகச் சரிபார்க்கப்படும். புதிய நிலையான பதிப்பு இருந்தால் செயலிக்குள் அறிவிப்பு வரும். அதைத் தொட்டு அதிகாரப்பூர்வ இணையதளத்தை உலாவியில் திறந்து, அங்கே பதிவிறக்கி Android காட்டும் வழக்கமான உறுதிப்படுத்தலைப் பின்பற்றவும். இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது. சரிபார்ப்பு செயலியைத் திறப்பது, இணைய இணைப்பு, வெளியீட்டு விவரங்கள் கிடைப்பதைப் பொறுத்தது; வெற்றி உறுதி இல்லை. பாதுகாப்பு எச்சரிக்கை வந்தால் நிறுத்துங்கள்.",
            ),
        ),
    )

    // ---------------------------------------------------------------------------------------
    // Oor Arivippu
    // ---------------------------------------------------------------------------------------
    val oorArivippu = GuideContent(
        intro = "Oor Arivippu announces places while you travel and optionally shares encrypted last-reported towns with mutually confirmed family connections. Tap a topic to open it.",
        introTa = "ஊர் அறிவிப்பு பயணத்தில் ஊரை அறிவிக்கும்; இருவரும் உறுதிப்படுத்திய குடும்ப இணைப்புகளுக்கு விருப்பமாக மறையாக்கிய கடைசி ஊரைப் பகிரலாம். ஒரு தலைப்பைத் " +
            "தொட்டு விரிவாக்குங்கள்.",
        topics = listOf(
            topic(
                "Turning it on",
                "இயக்குதல்",
                "Tap the main switch, allow location, and keep the ongoing notification: Android needs it for " +
                    "tracking, and it is also your visible off switch. Oor Arivippu includes 10 Studio Ultra-HD " +
                    "online voices (5 Male + 5 Female) with automatic daily Male ↔ Female rotation turned ON by " +
                    "default, plus instant automatic fallback to your phone's installed Android TTS voice offline.",
                "முதன்மை சுவிட்சைத் தட்டி, இருப்பிடத்தை அனுமதித்து, நிலை அறிவிப்பை வைத்திருங்கள்: கண்காணிப்புக்கு " +
                    "Android அதைக் கேட்கிறது, அதுவே உங்கள் நிறுத்தும் பொத்தான். ஊர் அறிவிப்பில் 10 ஸ்டுடியோ Ultra-HD " +
                    "ஆன்லைன் குரல்களும் (5 ஆண் + 5 பெண்) தினசரி ஆண் ↔ பெண் தானியங்கி மாற்றமும் இயல்பாகவே (Default ON) " +
                    "இயங்கும்; இணையம் இல்லாதபோது போனின் சிஸ்டம் குரலுக்குத் தானாக மாறும்.",
            ),
            topic(
                "What is announced",
                "என்ன அறிவிக்கப்படும்",
                "As you travel, the app can announce a new town or village, an optional new sub-area in the " +
                    "same town, a changed district, and a recognized highway/major landmark name. It speaks " +
                    "place names without filler such as \"Entering\" and gives no turn-by-turn directions. " +
                    "Repeat protection avoids saying the same town again for ten minutes; a language/script " +
                    "change alone does not trigger another place announcement.",
                "பயணத்தின் போது புதிய ஊர் அல்லது கிராமம், ஒரே ஊருக்குள் விருப்பமாக புதிய பகுதி, மாறிய மாவட்டம், " +
                    "அடையாளம் காணப்பட்ட நெடுஞ்சாலை/முக்கிய இடப் பெயர் ஆகியவற்றைச் செயலி அறிவிக்கலாம். \"நுழைகிறீர்கள்\" " +
                    "போன்ற நிரப்பு வார்த்தைகள் இல்லாமல் இடப் பெயர்களைச் சொல்லும்; திருப்பம்-திருப்பமான வழிகாட்டல் " +
                    "இல்லை. அதே ஊரை பத்து நிமிடங்களுக்கு மீண்டும் சொல்லாமல் தடுக்கும்; மொழி/எழுத்து மாற்றம் மட்டும் " +
                    "இன்னொரு அறிவிப்பைத் தூண்டாது.",
            ),
            topic(
                "Choosing a destination",
                "இலக்கைத் தேர்ந்தெடுத்தல்",
                "Enter a destination and tap Set destination. When names match multiple places, compare the district, " +
                    "state, PIN code and distance, then choose the right result yourself; the app never silently " +
                    "selects the first match. With internet available, it uses GPS/geocoder distance for alerts " +
                    "at about 10 km, 5 km, 2 km and 500 m (arrival). GPS and geocoder accuracy can vary.",
                "இலக்கை உள்ளிட்டு “இலக்கை அமை” தட்டுங்கள். ஒரே பெயரில் பல இடங்கள் வந்தால் மாவட்டம், மாநிலம், அஞ்சல் " +
                    "குறியீடு, தூரத்தை ஒப்பிட்டு சரியான முடிவை நீங்களே தேர்ந்தெடுக்கவும்; முதல் முடிவைச் செயலி " +
                    "அமைதியாகத் தேர்ந்தெடுக்காது. இணையம் இருக்கும்போது GPS/Geocoder தூரத்தைப் பயன்படுத்தி சுமார் " +
                    "10 km, 5 km, 2 km, 500 m (வந்தடைந்தது) இடங்களில் அறிவிக்கும். GPS/Geocoder துல்லியம் மாறலாம்.",
            ),
            topic(
                "Compact Home screen, தமிழ் | ENG switch & Settings",
                "சுருக்கமான முகப்புத் திரை, தமிழ் | ENG பொத்தான் & அமைப்புகள்",
                "The compact Home screen gives you a clear Start / Stop (தொடங்கு / நிறுத்து) button, live rain banner " +
                    "(shown when Rain Alert is on and active), current City/Village card, current session distance " +
                    "traveled in km, and destination proximity card. Verified family connections also have name/town/sharing cards above trip status. The top தமிழ் | ENG button switches both app UI " +
                    "and voice announcement language together with automatic daily Male ↔ Female Studio HD voices " +
                    "(and automatic Male/Female Android system voice fallback offline). All extra options live inside Settings (⚙️).",
                "சுருக்கமான முகப்புத் திரையில் பெரிய தொடங்கு / நிறுத்து பொத்தான், மழை எச்சரிக்கைப் பட்டை, தற்போதைய " +
                    "ஊர்/பகுதி விவரம், இந்தப் பயணத்தில் கடந்த தூரம் (km) மற்றும் இலக்கு தூரப் பெட்டி ஆகியவை மட்டும் " +
                    "தெளிவாக இருக்கும். உறுதிப்படுத்திய குடும்ப இணைப்புகளின் பெயர்/ஊர்/பகிர்வு அட்டைகளும் பயண நிலைக்கு மேலே இருக்கும். மேலே உள்ள தமிழ் | ENG பொத்தான் செயலி மொழியையும் குரல் மொழியையும் ஒருசேர மாற்றும் " +
                    "(ஆன்லைனில் தினசரி ஆண் ↔ பெண் HD குரல்களும், ஆஃப்லைனில் போனின் ஆண்/பெண் சிஸ்டம் குரலும் தானாக இயங்கும்). " +
                    "மற்ற அனைத்து விருப்பங்களும் அமைப்புகள் (⚙️) உள்ளே உள்ளன.",
            ),
            topic(
                "Connecting family — up to six connections",
                "குடும்ப இணைப்பு — ஆறு இணைப்புகள் வரை",
                "Family town sharing is optional and starts OFF. A phone can have up to six connections, including pending invitations; a pending removal can still occupy a slot. Enter a local member label, create a private invitation and send it only to the intended person. It expires after ten minutes and connects one other phone. The recipient accepts the connection only, with sharing still OFF. Compare the code on both phones over a trusted channel, then both confirm only if it matches. Local labels stay on your phone. Each connection is separate, not automatic access for an entire family group.",
                "குடும்ப ஊர் பகிர்வு விருப்பமானது; இயல்பாக அணைந்திருக்கும். காத்திருக்கும் அழைப்புகள் உட்பட ஆறு இணைப்புகள் வரை சேர்க்கலாம்; நீக்கம் நிறைவடையும் வரை அதுவும் இடத்தைப் பயன்படுத்தலாம். உள்ளூர் பெயரை உள்ளிட்டு தனிப்பட்ட அழைப்பை உருவாக்கி குறிப்பிட்ட நபருக்கு மட்டும் அனுப்பவும். அழைப்பு பத்து நிமிடத்தில் காலாவதியாகும்; ஒரு கைப்பேசி மட்டுமே இணையலாம். மற்றவர் இணைப்பை மட்டும் ஏற்ற பிறகும் பகிர்வு அணைந்தே இருக்கும். நம்பகமான வழியில் இரு கைப்பேசிக் குறியீடுகளையும் ஒப்பிட்டு பொருந்தினால் மட்டுமே இருவரும் உறுதிப்படுத்தவும். உள்ளூர் பெயர் உங்கள் கைப்பேசியில் மட்டும் இருக்கும். ஒரு இணைப்பு குடும்பத்தினர் அனைவருக்கும் தானாக அணுகலை வழங்காது.",
            ),
            topic(
                "Remembered sharing ON/OFF and paused trips",
                "நினைவில் இருக்கும் பகிர்வு இயக்கம்/அணைப்பு",
                "My sharing controls YOUR outgoing town for that one person, not their sharing. ON stays remembered across trips until you turn it OFF or the connection becomes invalid; there are no 1/4/8-hour controls. Uploads require your user-started running Oor trip, fresh usable location, internet and a valid verified connection. Stopping the trip pauses uploads but keeps saved ON; a later trip can resume. OFF, Stop all my family sharing and Remove connection revoke your local intent; remote stopping can be delayed offline. An earlier report can remain until expiry. Existing connections remain saved on update, but old timed sharing migrates OFF and must be explicitly enabled again. Update without uninstalling or clearing data.",
                "எனது பகிர்வு என்பது அந்த நபருக்கு உங்கள் ஊரை அனுப்பும் அனுமதி; அவருடைய பகிர்வை அது இயக்காது. நீங்கள் அணைக்கும் வரை அல்லது இணைப்பு செல்லாததாகும் வரை தேர்வு அடுத்த பயணங்களிலும் நினைவில் இருக்கும்; ஒன்று/நான்கு/எட்டு மணி கட்டுப்பாடுகள் இல்லை. நீங்கள் தொடங்கிய Oor பயணம், புதிய இடம், இணையம் மற்றும் உறுதிப்படுத்திய இணைப்பு தேவை. பயணத்தை நிறுத்தினால் பதிவேற்றம் இடைநிறுத்தப்படும்; இயக்கத் தேர்வு நினைவில் இருக்கும். அடுத்த பயணத்தில் மீண்டும் தொடங்கலாம். தனியாக அணைக்கலாம், அனைத்தையும் நிறுத்தலாம் அல்லது இணைப்பை நீக்கலாம். இணையமில்லாமல் தொலை நிறுத்தம் தாமதமாகலாம்; பழைய அறிக்கை காலாவதியாகும் வரை தெரியலாம். புதுப்பிப்பில் இணைப்புகள் இருக்கும்; பழைய நேரவரம்புப் பகிர்வு அணைந்தே தொடங்கும். விரும்பினால் மீண்டும் இயக்கவும். செயலியை நீக்கவோ தரவை அழிக்கவோ வேண்டாம்.",
            ),
            topic(
                "Received towns, freshness and family speech",
                "பெறப்பட்ட ஊர், காலாவதி மற்றும் குடும்பக் குரல்",
                "The main family card shows a local member label, last-reported town and observation time above trip status. This is not a live position. Senders normally attempt updates no more often than every five minutes during their trip; usable reports expire within fifteen minutes. No fresh town shared is not an all-clear. Receiving needs the resumed app window or an existing visible Oor trip service; with the app closed and no trip running there is no continuous family polling. You do not need to share your own town to receive. Each new report gets at most one on-device speech attempt; reopening does not replay it. Family details are not sent to online HD voices or ordinary travel/speech history. Calls, silent/vibrate/DND, mute, busy audio, denied audio focus or missing device voices can prevent speech; unlike normal trip speech, do not assume a family report will play after a call. Contact the person directly when needed; this is not an emergency tracker.",
                "முதன்மைக் குடும்ப அட்டை பயண நிலைக்கு மேலே உள்ளூர் பெயர், கடைசியாகத் தெரிவித்த ஊர் மற்றும் பதிவுநேரத்தைக் காட்டும்; அது நேரலை இடம் அல்ல. அனுப்புபவர் பயணத்தின்போது வழக்கமாக ஐந்து நிமிட இடைவெளியில் புதுப்பிக்க முயல்வார்; அறிக்கை பதினைந்து நிமிடத்திற்குள் காலாவதியாகும். புதிய ஊர் இல்லாதது பாதுகாப்பிற்கான உறுதி அல்ல. செயலித் திரை முன்வந்திருக்கும்போதோ அறிவிப்புடன் Oor பயணம் இயங்கும்போதோ அறிக்கைகள் பார்க்கப்படும்; இரண்டும் இல்லாவிட்டால் தொடர்ந்து பார்க்காது. பெறுவதற்கு உங்கள் ஊரைப் பகிர வேண்டியதில்லை. புதிய அறிக்கைக்கு அதிகபட்சம் ஒருமுறை கைப்பேசிக் குரல் முயற்சி; மீண்டும் திறந்தால் அதையே மீண்டும் பேசாது. குடும்ப விவரங்கள் இணைய HD குரலுக்கோ சாதாரண பயண/பேச்சு வரலாற்றுக்கோ அனுப்பப்படாது. அழைப்பு, அமைதி/அதிர்வு/தொந்தரவு செய்யாதே முறை, ஒலி அணைப்பு, வேறு ஒலி அல்லது சாதனக் குரல் இல்லாமை குரலைத் தடுக்கலாம். அழைப்புக்குப் பிறகு குடும்ப அறிக்கை பேசும் என்று கருத வேண்டாம். தேவையெனில் நேரடியாகத் தொடர்புகொள்ளவும்; இது அவசரக் கண்காணிப்பு அல்ல.",
            ),
            topic(
                "Family privacy and the web guide",
                "குடும்பத் தனியுரிமையும் இணைய வழிகாட்டியும்",
                "Only end-to-end encrypted town, district and observation time go through the separate Oor relay. Family uploads do not include precise coordinates, address, roads, PIN, speed, contacts or route history. The relay/provider can see network metadata such as IP addresses and timing; this is not a promise that nothing leaves the phone or provider backups have no traces. Local labels, keys and the latest-report cache are encrypted on the phone, with expiry checked before use. Existing positioning/geocoding and ordinary online trip voices have separate provider boundaries. Source availability is not an independent audit or universal Android/background/audio guarantee. About includes Web guide & redacted screenshots for the full English/Tamil instructions and reviewed masked screenshots.",
                "தனி Oor சேவைக்கு ஊர், மாவட்டம், பதிவுநேரம் மட்டும் முனையிலிருந்து முனை வரை மறையாக்கி அனுப்பப்படும். துல்லிய இடம், முகவரி, சாலை, அஞ்சல் குறியீடு, வேகம், தொடர்புகள் அல்லது பாதை வரலாறு குடும்பப் பதிவேற்றத்தில் இல்லை. சேவை/வழங்குநருக்கு IP முகவரி மற்றும் நேரம் போன்ற இணைய விவரங்கள் தெரியலாம்; எதுவும் வெளியே செல்லாது அல்லது வழங்குநர் காப்பில் தடயமே இல்லை என்ற உறுதி அல்ல. உள்ளூர் பெயர்கள், விசைகள் மற்றும் கடைசி அறிக்கை கைப்பேசியில் மறையாக்கப்படும்; பயன்படுத்தும் முன் காலாவதி பார்க்கப்படும். இடச் சேவை, ஊர் தேடல் மற்றும் சாதாரண இணையப் பயணக் குரல்களுக்கு தனி வழங்குநர் எல்லைகள் உள்ளன. திறந்த மூலக் குறியீடு தனிச் சுயாதீனத் தணிக்கையோ எல்லாச் சாதன/பின்னணி/ஒலி உறுதியோ அல்ல. செயலி விவரத்தில் இணைய வழிகாட்டி மற்றும் மறைக்கப்பட்ட படங்களுக்கான இணைப்பு உள்ளது.",
            ),
            topic(
                "Travel and repeat settings",
                "பயணம் மற்றும் மீண்டும் அறிவிப்பு அமைப்புகள்",
                "Bike/car detection can keep announcements quiet while you are stationary. The minimum-distance " +
                    "control filters small GPS changes. Turn on the same-city option only if you want new areas " +
                    "within one town announced; it is off by default. The option to announce immediately when " +
                    "tracking starts can also be changed. Adaptive location intervals vary by movement; actual " +
                    "battery use differs by phone.",
                "பைக்/கார் பயணக் கண்டறிதல், ஒரே இடத்தில் இருக்கும்போது அறிவிப்பை அமைதியாக வைத்திருக்கலாம். " +
                    "குறைந்தபட்ச தூரக் கட்டுப்பாடு சிறிய GPS மாற்றங்களை வடிகட்டும். ஒரே ஊருக்குள் புதிய பகுதிகளையும் " +
                    "அறிவிக்க வேண்டும் என்றால் same-city விருப்பத்தை இயக்குங்கள்; இயல்பாக அது முடக்கப்பட்டுள்ளது. " +
                    "கண்காணிப்பைத் தொடங்கியவுடன் அறிவிக்கும் விருப்பத்தையும் மாற்றலாம். நகர்வைப் பொறுத்து இருப்பிட " +
                    "இடைவெளிகள் மாறும்; உண்மையான பேட்டரி பயன்பாடு போனைப் பொறுத்தது.",
            ),
            topic(
                "No internet, location and privacy",
                "இணையம், இருப்பிடம், தனியுரிமை",
                "Place and destination lookups/announcements pause when validated internet is unavailable; " +
                    "offline reminders are optional and use only an on-device TTS voice or a beep. Location " +
                    "permission is needed for trip tracking, and Android may require background-location access " +
                    "to continue with the screen off. GPS/geocoder results and battery use vary by device. The " +
                    "app keeps its settings and announcement history on this phone; Android's geocoder provider " +
                    "may process lookups under its own policy.",
                "சரிபார்க்கப்பட்ட இணையம் இல்லாதபோது இடம்/இலக்கு தேடலும் அறிவிப்பும் நிற்கும்; இணையமில்லா " +
                    "நினைவூட்டல் விருப்பமானது, சாதன TTS குரல் அல்லது பீப்பை மட்டுமே பயன்படுத்தும். பயணத்தைக் " +
                    "கண்காணிக்க இருப்பிட அனுமதி தேவை; திரை அணைந்தபோதும் தொடர Android பின்னணி இருப்பிட அனுமதி " +
                    "கேட்கலாம். GPS/Geocoder முடிவுகளும் பேட்டரி பயன்பாடும் சாதனத்தைப் பொறுத்து மாறும். " +
                    "அமைப்புகளையும் அறிவிப்பு வரலாறையும் செயலி இந்தப் போனில் வைத்திருக்கும்; Android " +
                    "Geocoder வழங்குநர் தனது கொள்கைப்படி தேடலைச் செயலாக்கலாம்.",
            ),
            topic(
                "Trip calls and the headset button",
                "அழைப்புகள் மற்றும் ஹெட்செட் பொத்தான்",
                "Ordinary travel speech is held while the phone is ringing or you are on a call: the announcement waits and " +
                    "plays after the call ends. With a headset, its button asks \"Where am I?\" and you get the " +
                    "current place once.",
                "சாதாரண பயணக் குரல் போன் அடிக்கும்போதோ நீங்கள் அழைப்பில் இருக்கும்போதோ ஒலிக்காது: அறிவிப்பு காத்திருந்து " +
                    "அழைப்பு முடிந்த பிறகு ஒலிக்கும். ஹெட்செட்டின் பொத்தான் \"நான் எங்கே இருக்கிறேன்?\" என்று " +
                    "கேட்கும்; தற்போதைய இடம் ஒருமுறை கூறப்படும்.",
            ),
            topic(
                "Rain and cyclone alerts — active-session limits",
                "மழை மற்றும் புயல் எச்சரிக்கை — இயங்கும் நேர வரம்புகள்",
                "Open Settings > Rain & cyclone voice alert. Automatic checks need the Oor window open or your announcer/trip host active, the alert switch enabled and the scheduled check due; this is not a separate always-on 24×7 monitoring service. GPS can supply the place, otherwise a saved place or destination may be used; check the selected place. Explicitly saved OFF is preserved. Rain timing and warnings depend on the available provider data, freshness, internet, quota and coverage. A personal Tomorrow.io key needs suitable plan access; keyless evaluation and model fallback are not guaranteed minute-precise rain arrival, raw radar or verified landfall. Quiet hours and Android/audio restrictions can prevent announcements. No banner or speech is not an all-clear.",
                "அமைப்புகளில் மழை & புயல் குரல் எச்சரிக்கையைத் திறக்கவும். தானியங்கிச் சோதனைக்கு Oor திரை திறந்திருத்தல் அல்லது பயண அறிவிப்பு இயங்குதல், எச்சரிக்கைத் தேர்வு இயக்கம் மற்றும் சோதனை நேரம் வந்திருத்தல் தேவை. இது தனியான எப்போதும் இயங்கும் கண்காணிப்புச் சேவை அல்ல. GPS இடம் அல்லது சேமித்த ஊர்/இலக்கு பயன்படுத்தப்படலாம்; தேர்ந்த இடத்தைச் சரிபார்க்கவும். நீங்கள் அணைத்த தேர்வு பாதுகாக்கப்படும். மழை நேரமும் எச்சரிக்கையும் வழங்குநர் தகவல், புதுமை, இணையம், பயன்பாட்டு வரம்பு மற்றும் பரப்பைப் பொறுத்தவை. தனிப்பட்ட Tomorrow.io விசைக்கு பொருத்தமான திட்ட அனுமதி தேவை; விசையில்லா மதிப்பீடு/மாதிரி முன்னறிவிப்பு துல்லிய நிமிட வருகை, நேரடி ரேடார் அல்லது உறுதியான கரைகடப்பைக் குறிக்காது. அமைதி நேரம் மற்றும் Android/ஒலி கட்டுப்பாடுகள் அறிவிப்பைத் தடுக்கலாம். பட்டை அல்லது குரல் இல்லாதது பாதுகாப்பு உறுதி அல்ல.",
            ),
            topic(
                "Updating Oor Arivippu",
                "ஊர் அறிவிப்பைப் புதுப்பித்தல்",
                "A read-only check reads public stable-release metadata at most once per rolling 24 hours when the app opens or resumes. If a newer stable version is found, an in-app notice appears. Tap it to open this app’s section of the official website in your browser, then download there and follow Android’s normal confirmation. This app never downloads or installs APKs. Checks depend on opening the app, connectivity and available release metadata, so they are not guaranteed. Stop if a security warning appears.",
                "செயலி திறக்கும்போது அல்லது மீண்டும் முன்வரும்போது, நாளுக்கு ஒருமுறை அதிகபட்சம் பொதுப் பதிப்பு விவரங்கள் மட்டும் தானாகச் சரிபார்க்கப்படும். புதிய நிலையான பதிப்பு இருந்தால் செயலிக்குள் அறிவிப்பு வரும். அதைத் தொட்டு அதிகாரப்பூர்வ இணையதளத்தை உலாவியில் திறந்து, அங்கே பதிவிறக்கி Android காட்டும் வழக்கமான உறுதிப்படுத்தலைப் பின்பற்றவும். இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது. சரிபார்ப்பு செயலியைத் திறப்பது, இணைய இணைப்பு, வெளியீட்டு விவரங்கள் கிடைப்பதைப் பொறுத்தது; வெற்றி உறுதி இல்லை. பாதுகாப்பு எச்சரிக்கை வந்தால் நிறுத்துங்கள்.",
            ),
        ),
    )

    // SMS Guard (குறுஞ்செய்தி காவலன்)
    val smsGuard = GuideContent(
        intro = "SMS Guard (குறுஞ்செய்தி காவலன்) protects you from phishing links, fake payment SMS tricks " +
            "and cyber scams while giving full everyday SMS, verified voice alerts and spoof-proof finance tracking. " +
            "Tap any topic below to expand.",
        introTa = "குறுஞ்செய்தி காவலன் (SMS Guard) போலி இணைப்புகள், போலி பண வரவு குறுஞ்செய்திகள் மற்றும் " +
            "சைபர் மோசடிகளிலிருந்து உங்களைப் பாதுகாக்கிறது; முழு SMS வசதி, குரல் அறிவிப்பு மற்றும் துல்லியமான " +
            "வரவு-செலவு கணக்கையும் வழங்குகிறது. தலைப்பைத் தொட்டு விரிவாக்குங்கள்.",
        topics = listOf(
            topic(
                "Setting SMS Guard as your Default SMS App (Android 8–17)",
                "இயல்புநிலை SMS செயலியாக அமைத்தல் (Android 8–17)",
                "Tap 'Set as Default SMS App' at the top of Messages to send, receive and manage all SMS threads. " +
                    "On Android 15 and newer, sideloaded APKs show a greyed permission switch once: tap 'Open App Info', " +
                    "tap the top-right 3-dot menu (⋮) -> 'Allow restricted settings', then tap 'Set as Default SMS App'. " +
                    "You can also switch back to your previous SMS app anytime with one tap.",
                "அனைத்து SMS செய்திகளையும் அனுப்பவும் பெறவும் Messages மேல் உள்ள 'இயல்புநிலை SMS ஆப்பாக அமை' " +
                    "பொத்தானைத் தட்டுங்கள். Android 15+ போன்களில் அனுமதி மங்கலாக இருந்தால், 'App Info திற' தட்டி மேல் " +
                    "வலது மூலை (⋮) மெனுவில் 'Allow restricted settings' என்பதை இயக்கிய பின் இயல்புநிலை SMS ஆப்பாக " +
                    "தேர்ந்தெடுக்கவும். எப்போது வேண்டுமானாலும் பழைய SMS ஆப்பிற்கு ஒரே தட்டலில் மாறலாம்.",
            ),
            topic(
                "Green Tick Safe vs Red Don't-Touch Link Scanner",
                "பச்சை டிக் பாதுகாப்பு vs சிவப்பு எச்சரிக்கை இணைப்பு சோதனை",
                "Every link inside every SMS is checked without ever uploading your personal SMS text. Malicious " +
                    ".apk files, fake KYC/bank lookalike sites and scam short-links show a red 'Unsafe — Do Not Touch' " +
                    "shield that blocks accidental taps. Safe verified HTTPS links show a green tick with the real domain.",
                "உங்கள் தனிப்பட்ட SMS உரையை எங்கும் அனுப்பாமலேயே ஒவ்வொரு இணைப்பும் சோதிக்கப்படும். ஆபத்தான .apk கோப்புகள், " +
                    "போலி வங்கி/KYC இணையதளங்கள் மற்றும் சுருக்கப்பட்ட மோசடி இணைப்புகளுக்கு 'ஆபத்தான இணைப்பு — தொடாதீர்கள்' " +
                    "என்ற சிவப்புத் தடுப்புக் கவசம் காட்டப்படும். பாதுகாப்பான இணைப்புகளுக்கு உண்மையான தளப் பெயருடன் பச்சை டிக் காட்டப்படும்.",
            ),
            topic(
                "Offline Honesty & Automatic Reconnect Verification",
                "இணையம் இல்லாத நேரப் பாதுகாப்பு & தானியங்கி மறுசோதனை",
                "If your phone has no internet (or if you switch Internet Access OFF inside Controls), SMS Guard never " +
                    "guesses: it warns by screen badge and voice that it cannot verify the link yet, queues the link safely, " +
                    "and automatically verifies and speaks the real verdict as soon as internet reconnects.",
                "போனில் இணையம் இல்லையென்றாலோ (அல்லது Controls-இல் இணைய அணுகல் நிறுத்தப்பட்டிருந்தாலோ) செயலி ஊகிக்காது: " +
                    "'இப்போது சரிபார்க்க முடியவில்லை — தொடாதீர்கள்' என்று எச்சரித்துப் பட்டியலில் வைக்கும்; இணையம் " +
                    "கிடைத்தவுடன் தானாகவே சரிபார்த்து உண்மையான தகவலைக் குரலில் தெரிவிக்கும்.",
            ),
            topic(
                "Sender Identification & TRAI -T / -S / -P / -G Verification",
                "அனுப்புநர் நிறுவன அடையாளம் & TRAI சான்று சோதனை",
                "SMS Guard decodes Indian TRAI DLT carrier headers: -T (Transactional bank/OTP), -S (Service update), " +
                    "-G (Official Government) and -P (Promotional ad), naming over 150 banks, UPI apps, carriers and " +
                    "services clearly in Tamil and English while exposing personal SIM numbers pretending to be banks.",
                "இந்திய TRAI விதிகளின்படி -T (வங்கி/பரிவர்த்தனை), -S (சேவை), -G (அரசு) மற்றும் -P (விளம்பரம்) " +
                    "குறியீடுகளைப் பிரித்து 150-க்கும் மேற்பட்ட வங்கிகள், UPI ஆப்கள் மற்றும் நிறுவனங்களின் பெயரைத் " +
                    "தெளிவாகக் காட்டி ஒலிக்கும்; வங்கி போல நடிக்கும் தனிப்பட்ட மொபைல் எண்களை உடனே காட்டிக்கொடுக்கும்.",
            ),
            topic(
                "OTP Privacy Rule (100% Voice Silence)",
                "OTP இரகசியப் பாதுகாப்பு (குரல் அறிவிப்பு இல்லை)",
                "One-Time Passwords (OTPs) are never read aloud so nobody nearby can hear your bank or login code. " +
                    "Instead, SMS Guard extracts the exact code and gives you a one-tap 'Copy OTP' chip.",
                "உங்கள் வங்கி அல்லது கணக்கு OTP இரகசிய எண்களை அருகிலுள்ளவர்கள் கேட்டுவிடக் கூடாது என்பதற்காக OTP " +
                    "எப்போதும் குரலில் படிக்கப்படாது. திரையில் ஒரே தட்டலில் 'OTP நகலெடு' பொத்தான் மட்டும் காட்டப்படும்.",
            ),
            topic(
                "Spoof-Proof Finance Ledger & Separate Bank / UPI Calculation",
                "ஏமாற்ற முடியாத வரவு-செலவு கணக்கு & தனித்தனி வங்கி / UPI கணக்கு",
                "If anyone sends 'Rs. 5,000 credited' from a personal phone number (+91...) or a -P promotional ad, " +
                    "SMS Guard completely blocks it from your income/spend totals and warns you aloud of a fake payment " +
                    "message. Real bank & UPI alerts are separated by Bank Account, Card, GPay and PhonePe with UTR " +
                    "deduplication across This Month, Selected Month, Yearly and Custom Date periods.",
                "தனிப்பட்ட மொபைல் எண்ணிலிருந்து (+91...) யாராவது 'ரூ.5,000 வரவு' என டைப் செய்து அனுப்பினாலோ விளம்பரச் " +
                    "செய்தி (-P) வந்தாலோ அது உங்கள் கணக்கில் ஒருபோதும் சேராது — மாறாக 'போலி பணச் செய்தி' என எச்சரிக்கும்! " +
                    "உண்மையான வங்கி, GPay, PhonePe கணக்குகள் தனித்தனியாகப் பிரிக்கப்பட்டு இந்த மாதம், தேர்ந்தெடுத்த " +
                    "மாதம், முழு ஆண்டு மற்றும் குறிப்பிட்ட தேதிகளுக்கான வரவு-செலவு துல்லியமாகக் கணக்கிடப்படும்.",
            ),
            topic(
                "Self Volume Slider, Call Guard & Full ON/OFF Controls",
                "தனி ஒலி அளவு கட்டுப்பாடு & முழு ON/OFF சுதந்திரம்",
                "Controls gives independent switches for Internet Access, Voice Announcement, Short Summary for Every " +
                    "SMS, Finance Calculation and Promo Muting, plus a dedicated 0%–100% SMS Voice Volume slider and " +
                    "Test Voice button. Announcements automatically stay silent during phone calls.",
                "Controls திரையில் இணைய அணுகல், குரல் அறிவிப்பு, ஒவ்வொரு செய்திக்கும் சுருக்க அறிவிப்பு, வரவு-செலவு " +
                    "கணக்கு, விளம்பர அமைதி ஆகிய அனைத்திற்கும் தனித்தனி ON/OFF சுவிட்சுகளும், 0%–100% தனி ஒலி அளவு " +
                    "கட்டுப்பாடும் உள்ளன. போன் அழைப்பில் இருக்கும்போது குரல் அறிவிப்பு குறுக்கிடாது.",
            ),
            topic(
                "தமிழ் | ENG Switch, Full Govt/Ration/Exam Readout & Instant Voice Stop",
                "தமிழ் | ENG பொத்தான், அரசு/ரேஷன்/தேர்வு முழு வாசிப்பு & உடனடி நிறுத்து பொத்தான்",
                "Tap தமிழ் | ENG at the top to switch both UI and voice language together with automatic daily rotating " +
                    "Male ↔ Female Studio HD voices online and offline system voice fallback. Government, Ration Shop " +
                    "(TNEPDS), School Exam Results (TNSEDU), utility and normal non-OTP messages read completely by default " +
                    "(while OTPs stay 100% silent). Turning ON your phone screen stops ongoing speech immediately, a compact " +
                    "'⏹ Stop' button appears on every window whenever voice is playing, and all message/history threads " +
                    "always display the newest messages at the very top.",
                "மேலே உள்ள தமிழ் | ENG பொத்தான் செயலி மொழியையும் குரல் மொழியையும் ஒருசேர மாற்றும். தமிழ்நாடு ரேஷன் கடை " +
                    "(TNEPDS), பள்ளிக் கல்வித் தேர்வு முடிவுகள் (TNSEDU), மின்சாரம், எரிவாயு உள்ளிட்ட அரசு மற்றும் சாதாரண " +
                    "செய்திகள் இயல்பாகவே முழுமையாக வாசிக்கப்படும் (OTP எப்போதும் இரகசியமாக மௌனமாக இருக்கும்). குரல் " +
                    "ஒலிக்கும்போது போன் திரையை இயக்கினால் (Screen ON) உடனே குரல் நின்றுவிடும்; மேலும் எல்லாத் திரைகளிலும் " +
                    "சிறிய '⏹ நிறுத்து' பொத்தான் தோன்றும். எல்லா உரையாடல்களிலும் புதிய செய்திகள் எப்போதும் மேலேயே தெரியும்.",
            ),
            topic(
                "Optional Free Google Safe Browsing API Key Guide",
                "விருப்பத்தேர்வு: இலவச Google Safe Browsing API விசை பெறும் முறை",
                "Built-in DNS and heuristic link protection works free with zero key. Power users who also want Google " +
                    "Safe Browsing v4 checks can open Shield -> 'How to Get Free API Key', enable 'Safe Browsing API' in " +
                    "Google Cloud Console, create an 'AIza...' key under Credentials, and save it encrypted in Android Keystore.",
                "எந்த விசையும் இல்லாமலேயே உள்ளமைந்த இணைப்புப் பாதுகாப்பு இலவசமாக இயங்கும். கூடுதலாக Google Safe Browsing v4 " +
                    "சோதனை வேண்டுமெனில் Shield பகுதியில் உள்ள வழிகாட்டியைத் திறந்து Google Cloud Console-இல் Safe Browsing API " +
                    "இயக்கி 'AIza...' விசையை உருவாக்கி Android Keystore பாதுகாப்பில் சேமிக்கலாம்.",
            ),
            topic(
                "Verified Updates & Zero Message Upload Privacy",
                "சரிபார்க்கப்பட்ட புதுப்பிப்பு & முழுத் தனியுரிமை",
                "A read-only check reads public stable-release metadata at most once per rolling 24 hours when the app opens or resumes. If a newer stable version is found, an in-app notice appears. Tap it to open this app’s section of the official website in your browser, then download there and follow Android’s normal confirmation. This app never downloads or installs APKs. Checks depend on opening the app, connectivity and available release metadata, so they are not guaranteed. Stop if a security warning appears.",
                "செயலி திறக்கும்போது அல்லது மீண்டும் முன்வரும்போது, நாளுக்கு ஒருமுறை அதிகபட்சம் பொதுப் பதிப்பு விவரங்கள் மட்டும் தானாகச் சரிபார்க்கப்படும். புதிய நிலையான பதிப்பு இருந்தால் செயலிக்குள் அறிவிப்பு வரும். அதைத் தொட்டு அதிகாரப்பூர்வ இணையதளத்தை உலாவியில் திறந்து, அங்கே பதிவிறக்கி Android காட்டும் வழக்கமான உறுதிப்படுத்தலைப் பின்பற்றவும். இந்தச் செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது. சரிபார்ப்பு செயலியைத் திறப்பது, இணைய இணைப்பு, வெளியீட்டு விவரங்கள் கிடைப்பதைப் பொறுத்தது; வெற்றி உறுதி இல்லை. பாதுகாப்பு எச்சரிக்கை வந்தால் நிறுத்துங்கள்.",
            ),
        ),
    )
    // ---------------------------------------------------------------------------------------
    // Vasanthi AI (என்னைச் சுற்றி)
    // ---------------------------------------------------------------------------------------
    val vasanthi = GuideContent(
        intro = "Vasanthi AI turns the sound around you into Tamil text. It names what it hears, " +
            "writes down what somebody says, and keeps all of it so you can read it again. " +
            "Tap any topic below to expand.",
        introTa = "என்னைச் சுற்றி உங்கள் சுற்றியுள்ள ஒலியை தமிழ் எழுத்தாக காட்டுகிறது. கேட்கிறதைப் " +
            "பெயர்படுத்துகிறது, யாரோ பேசினாரோ அதை எழுதிக் காட்டுகிறது, அனைத்தையும் " +
            "சேமிக்கிறது. தலைப்பைத் தொட்டு விரிவாக்குங்கள்.",
        topics = listOf(
            topic(
                "What Vasanthi AI does",
                "என்னைச் சுற்றி என்ன செய்கிறது",
                "It listens to the room and writes what it hears in Tamil. A sound gets a Tamil " +
                    "name and a bar showing how sure the app is; the room gets a loudness bar and a " +
                    "word; and what somebody says is written down as Tamil text, as it arrives.",
                "அது அறையை கேட்கிறது, கேட்கியதை தமிழ் எழுத்தாக எழுதுகிறது. ஒலிக்கு ஒரு தமிழ் " +
                    "பெயர் மற்றும் எவ்வளவு நம்பகத்திரும் கோடு காட்டுகிறது; அறைக்கு எதனை சத்தம் " +
                    "மற்றும் ஒரு வார்த்தை காட்டுகிறது; யாரோ பேசினார்கல் அது தமிழ் எழுத்தாக " +
                    "வருகிறது.",
            ),
            topic(
                "The floating circle",
                "மிதக்கும் வட்டு",
                "A small circle floats over every app, so it is there while you are reading a " +
                    "message or watching something. Drag it anywhere out of the way; tap it and the " +
                    "panel opens. It stays over other apps because a service adds it to the window " +
                    "manager, not a screen.",
                "ஒரு சிறிய வட்டு எந்த செயலிட்டியும் மேலும் தோறும், உங்கள் ஒரு செய்தியை " +
                    "படிக்கும்போது அங்கீட்டும் தெரியும். வேறு இடமைக்கு இழுத்து செல்லுங்கள்; " +
                    "தட்டினால் படி திறக்கும். மற்ற செயலிக்கு மேலே இருக்கிறது, ஏனொரு திரையால் " +
                    "அல்லது ஒரு சேவை சேர்த்துக் கொள்கிறது.",
            ),
            topic(
                "The two switches",
                "இரண்டு சுவிட்சுகள்",
                "ஒலி names sounds and பேச்சு writes down speech. They are two switches because both " +
                    "want the same microphone and only one of them can have it properly. பேச்சு is " +
                    "on by default, because that is the one most people want. Turn ஒலி off and the " +
                    "recogniser gets the microphone outright, which is both more accurate and " +
                    "reaches further.",
                "ஒலி ஒலிக்கு பெயர் சொல்லுகிறது, பேச்சு பேச்சை எழுதிக் காட்டுகிறது. " +
                    "இரண்டுக்கும் இரண்டு சுவிட்சுகளாக இருக்கிறது, ஏனொரு மைக் தேவை ஒரு " +
                    "மட்டுமே முழுவியாக வைக்க முடியாது. பேச்சு முன்னிருப்பாக உள்ளது, " +
                    "அது பலர் விரும்பும். ஒலியை நிறுத்தியால் மைக் முழுவதாகக் கிடைக்கும், " +
                    "அது துல்லியமாகவும் தொலைவிலேயே பேச்சையும் பிடிக்கும்.",
            ),
            topic(
                "English becomes Tamil",
                "ஆங்கிலம் தமிழாக வருகிறது",
                "The recogniser is asked for Tamil and usually gives Tamil. When it does not - a " +
                    "name, a word it knows only in English, or someone who actually spoke English - " +
                    "those words are translated to Tamil on the phone before the line is written " +
                    "down. The translation model is about thirty megabytes and downloads the first " +
                    "time it is needed, so a phone that never hears English never downloads it.",
                "அறிதலிடம் தமிழ் கேட்கப்படுகிறது, பொதுவாக தமிழ் கிடைக்கும். கிடாதது ஒரு " +
                    "பெயர், ஆங்கிலத்தில் மட்டும் அறிந்த ஒரு வார்த்தை, அல்லது உண்மையாக ஆங்கிலம் " +
                    "பேசிய ஒருவர் - அந்த வார்த்தைகள் எழுதப்படுக்கும் முன் தமிழாக " +
                    "மாற்றப்படும். மாதிரி முப்பது மெகாபைட், தேவையான முறை " +
                    "பதிவிறக்கப்படும்.",
            ),
            topic(
                "The permanent notification",
                "நிரந்தர அறிவிப்பு",
                "The app keeps one notification for as long as it has been started, whether or not " +
                    "it is listening. It carries தொடங்கு and நிறுத்து, so listening can be turned " +
                    "on or off without opening the app, and மூடு closes it properly.",
                "செயலி தொடங்கிய பிறகு ஒரு அறிவிப்பை எப்போதும் வைக்கிறது, கேட்கிறதா இல்லையா " +
                    "என்பதைப் பொருட்படுத்தாமல். அதில் தொடங்கு மற்றும் நிறுத்து உள்ளன, " +
                    "அதனால் செயலியைத் திறக்காமலே கேட்பதை ஆன் ஆஃப் செய்யலாம், மூடு " +
                    "செயலியை முழுவதுமாக மூடும்.",
            ),
            topic(
                "Saved history",
                "சேமித்த விவரம்",
                "Every line of speech and every named sound is kept, newest first, and can be read " +
                    "again later. The list can be filtered to show only sounds or only speech, and " +
                    "cleared in one tap. A sentence that repeats is dropped for twenty-five " +
                    "seconds, so a television left on does not fill the list with the same line.",
                "ஒவ்வொரு பேச்சு வரியும் ஒவ்வொரு ஒலிப் பெயரும் சேமிக்கப்படும், புதியது " +
                    "முதலில், பின்னால் படிக்கலாம். ஒலி மட்டும் அல்லது பேச்சு மட்டும் என்று " +
                    "வடிகட்டலாம், ஒரே தட்டில் அழிக்கலாம். திரும்பத் திரும்ப வரும் வாக்கியம் " +
                    "இருபத்தைந்து நொடி வரை போடப்படாது, அதனால் ஓடும் டெலிவி அதே வரியை " +
                    "நிரப்பாது.",
            ),
            topic(
                "Who it is for",
                "யாருக்கு இது பயன்படும்",
                "Anyone who wants to see what is being said, or what is happening in the room, in " +
                    "Tamil. That includes people who are deaf or hard of hearing, people who cannot " +
                    "hear a television or a call clearly, and anyone who would rather read than " +
                    "listen. It is an open app for everyone, not for one person.",
                "எவருக்கும் என்ன சொல்கிறார்கள், அல்லது அறையில் என்ன நடக்கிறது என்பதைத் தமிழில் " +
                    "பார்க்க வேண்டுமானாலும் இது பயன்படும். செவிடு அல்லது கேள்வி மெதுவானவர்கள், " +
                    "டெலிவி அல்லது அழைப்பைத் தெளிவாகக் கேட்க முடியாதவர்கள், கேட்பதை விட " +
                    "படிக்க விரும்புவோர் - அனைவருக்கும். இது அனைவருக்கும் ஒரு திறந்த செயலி, " +
                    "ஒரே ஒரு நபருக்கு அல்ல.",
            ),
            topic(
                "Privacy",
                "தனியுரிமை",
                "Sound naming runs entirely on the phone: YAMNet is inside the app and no audio " +
                    "leaves it. Speech recognition uses Google's cloud recogniser, so the audio of " +
                    "speech is sent over the internet - the app says so on its own screen. Nothing " +
                    "is stored anywhere but on this phone, and there is no account, no tracking and " +
                    "no advertising.",
                "ஒலி அறிதல் முழுவதுமாகத் தொலைபேசியில் நடக்கிறது: YAMNet செயலிக்குள்ளேயே " +
                    "உள்ளது, ஒலி வெளியே செல்வதில்லை. பேச்சு அறிதல் Google-இன் மேகச் சேவையை " +
                    "பயன்படுத்துகிறது, அதனால் பேச்சின் ஒலி இணையம் வழியாகச் செல்கிறது - " +
                    "செயலி தன் சொந்த திரையிலேயே அதைச் சொல்கிறது. இந்தத் தொலைபேசியைத் தவிர " +
                    "எங்கும் சேமிக்கப்படுவதில்லை, கணக்கோ கண்காணிப்போ விளம்பரமோ இல்லை.",
            ),
            topic(
                "What it cannot do",
                "இது செய்யாதது",
                "It cannot hear a phone call. Android does not allow any app to capture the other " +
                    "side of a call, at the system level, and there is no permission to request. " +
                    "Speech spoken to you in person is written down; a phone call is not. Speech " +
                    "recognition is also imperfect - good for clear Tamil, weaker in noise and with " +
                    "fast or dialect-heavy speech.",
                "தொலைபேசி அழைப்பின் ஒலியைக் கேட்க முடியாது. ஆண்ட்ராய்டு எந்தச் செயலிக்கும் " +
                    "அதை அனுமதிக்காது, கோரக்கூடிய அனுமதியும் இல்லை. முகமுகமாகப் பேசுபவரின் " +
                    "பேச்சு மட்டுமே எழுத்தாகும்; அழைப்பு அல்ல. பேச்சு அறிதல் முழுமையாகவும் " +
                    "இல்லை - தெளிவான தமிழுக்கு நல்லது, சத்தத்திலும் விரைவான பேச்சிலும் " +
                    "பலவீனம்.",
            ),
        ),
    )

    val podcast = GuideContent(
        "Choose a category, show and episode. Stream from the publisher or download first and play offline from Downloads.",
        "பிரிவையும் நிகழ்ச்சியையும் தேர்ந்தெடுத்துப் பகுதியை இயக்குங்கள். இணையத்தில் கேட்கலாம்; அல்லது முதலில் பதிவிறக்கிப் பதிவிறக்கங்கள் பகுதியில் இணையமின்றிக் கேட்கலாம்.",
        listOf(
            topic("Continuous stories", "தொடர்ந்து கதைகளைக் கேட்க", "Playing a show queues its episodes in feed order. Continuous is on by default; toggle it in the player. Previous and Next select neighbouring episodes. At the end the queue stops. Play offline queues only completed downloads and never falls back to the network for a missing file.", "ஒரு நிகழ்ச்சியை இயக்கினால் அதன் பகுதிகள் ஊட்ட வரிசையில் தொடரும். இயல்பாகத் தொடர்ச்சி இயக்கத்தில் இருக்கும்; இயக்கக் கட்டுப்பாட்டில் மாற்றலாம். முந்தைய, அடுத்த பகுதியைத் தேர்ந்தெடுக்கலாம். கடைசிப் பகுதியுடன் வரிசை முடியும். இணையமின்றி இயக்கும்போது முழுமையாகப் பதிவிறக்கியவை மட்டுமே தொடரும்; கோப்பு இல்லாவிட்டால் இணைய ஒலிக்கு மாறாது."),
            topic("Play and seek", "இயக்கமும் தேடலும்", "The player stays at the bottom while you browse shows and episodes. Pause, resume, drag the seek bar, or skip 15 seconds. Duration appears after the audio is prepared.", "ஊட்டங்களையும் பகுதிகளையும் பார்க்கும்போதும் இயக்கக் கட்டுப்பாடுகள் திரையின் கீழே இருக்கும். இடைநிறுத்தலாம், தொடரலாம், பட்டையை இழுத்துத் தேடலாம் அல்லது பதினைந்து நொடிகள் நகர்த்தலாம். ஒலி தயாரான பிறகு நீளம் தெரியும்."),
            topic("Continue listening", "கேட்பதைத் தொடர", "Continue listening restores your last episode and saved position. Progress is saved every five seconds and on pause; after a sudden kill a few seconds may repeat.", "தொடர்ந்து கேள் பொத்தான் கடைசியாகக் கேட்ட பகுதியைச் சேமித்த இடத்திலிருந்து இயக்கும். ஐந்து நொடிகளுக்கு ஒருமுறையும் இடைநிறுத்தும்போதும் இடம் சேமிக்கப்படும். திடீரெனச் செயலி நின்றால் சில நொடிகள் மீண்டும் கேட்கலாம்."),
            topic("Feeds and playlists", "ஊட்டங்களும் பகுதிகளும்", "Browse news, history, literature, science, learning, children's stories, love stories, short stories, science fiction, crime, horror and mystery/thrillers. Crime/horror can include violence and adult themes; publisher claims are not independently verified facts. This is a curated list, not every Tamil podcast on the web. Shows belong to their publishers; not every episode is for children. Add another published RSS URL if needed.", "செய்திகள், வரலாறு, இலக்கியம், அறிவியல், கற்றல், சிறுவர் கதைகள், காதல் கதைகள், சிறுகதைகள், அறிவியல் புனைகதைகள், குற்றச் சம்பவங்கள், திகில், மர்மத் திரில்லர் என்று பிரிவுகளாகப் பார்க்கலாம். குற்றம் மற்றும் திகில் பகுதிகளில் வன்முறையும் பெரியவர்களுக்கான உள்ளடக்கமும் இருக்கலாம். வெளியீட்டாளரின் கூற்றுகளை நாங்கள் தனியாக உறுதிசெய்யவில்லை. இது தேர்ந்தெடுத்த பட்டியல்; இணையத்திலுள்ள அனைத்து நிகழ்ச்சிகளும் அல்ல. உள்ளடக்கம் வெளியீட்டாளருடையது; அனைத்துப் பகுதிகளும் சிறுவர்களுக்கானவை அல்ல. வேறு வெளியிடப்பட்ட ஊட்ட இணைப்பையும் சேர்க்கலாம்."),
            topic("Download and play offline", "பதிவிறக்கமும் இணையமின்றிக் கேட்பதும்", "Tap Download beside an episode, then open Downloads. Wi-Fi only is on by default for new transfers; changes require removing and restarting an existing transfer. System downloads can continue when the app closes. Only complete recognised audio files have Play offline, which never falls back to streaming. See file sizes, retry failures, cancel or delete downloads there. Files are removed on uninstall; do not download content you are not entitled to keep.", "பகுதிக்கு அருகிலுள்ள பதிவிறக்கு பொத்தானைத் தொட்டுப் பதிவிறக்கங்கள் பக்கத்தைத் திறக்கவும். புதிய பதிவிறக்கங்களுக்கு இயல்பாக வைஃபை மட்டும் தேர்ந்தெடுக்கப்பட்டுள்ளது. மாற்றிய பிறகு பழைய பதிவிறக்கத்தை நீக்கி மீண்டும் தொடங்க வேண்டும். செயலியை மூடியும் பதிவிறக்கம் தொடரலாம். முழுமையான ஒலிக் கோப்பை மட்டுமே இணையமின்றிக் கேட்க முடியும்; அது இணைய ஒலியாக மாறாது. அளவைப் பார்க்கலாம்; மீண்டும் முயலலாம்; ரத்து செய்யலாம்; நீக்கலாம். செயலியை அகற்றினால் கோப்புகளும் நீங்கும். உங்களுக்கு உரிமையுள்ள உள்ளடக்கத்தை மட்டும் சேமிக்கவும்."),
            topic("Permissions and notifications", "அனுமதிகளும் அறிவிப்புகளும்", "Android 13 and later ask for notifications when you first play. Denial does not block listening. Use app Settings to enable a denied notification permission. No microphone, contacts or storage permission is needed.", "புதிய ஆண்ட்ராய்டு பதிப்புகளில் முதல் இயக்கத்தின்போது அறிவிப்பு அனுமதி கேட்கப்படும். மறுத்தாலும் கேட்கலாம். மறுத்த அனுமதியைச் செயலி அமைப்புகளில் மாற்றலாம். ஒலிவாங்கி, தொடர்புகள், சேமிப்பு அனுமதி தேவையில்லை."),
            topic("Back and updates", "பின்செல்லலும் புதுப்பிப்பும்", "Back returns to the previous page. About & update opens official releases in your browser, sister apps and project links. This app no longer requests package-install access. Stop if Play Protect warns; the reported classification is still under review.", "பின்செல் முந்தைய பக்கத்திற்குத் திரும்பும். இந்தச் செயலி மற்றும் புதுப்பிப்பு பக்கத்தில் அதிகாரப்பூர்வ வெளியீடுகள் உலாவியில் திறக்கும்; பிற செயலிகளின் இணைப்புகளும் உள்ளன. தொகுப்புகளை நிறுவும் அனுமதியை இந்தச் செயலி இனி கேட்காது. பாதுகாப்பு எச்சரிக்கை வந்தால் நிறுத்துங்கள்; அதன் காரணம் இன்னும் உறுதியாகவில்லை."),
        ),
    )

    val launcher = GuideContent(
        "A large-button home screen. Set it as your default home app with the dedicated button.",
        "பெரிய பொத்தான்கள் கொண்ட முகப்புத் திரை. அதற்கான பொத்தானால் இதை இயல்புநிலை முகப்புத் திரையாகத் தேர்ந்தெடுங்கள்.",
        listOf(
            topic("Default home", "இயல்புநிலை முகப்புத் திரை", "Set default home opens Android's home-role chooser, or Home settings. Choose Elderly Launcher there. This is a system role, not a runtime permission. You can return here and try again after cancellation.", "முகப்புத் திரையாக அமை பொத்தான் ஆண்ட்ராய்டின் தேர்வைத் திறக்கும். அங்கே முதியவர் திரையைத் தேர்ந்தெடுங்கள். இது அமைப்பின் பங்கு; சாதாரண அனுமதி அல்ல. ரத்து செய்தாலும் மீண்டும் முயலலாம்."),
            topic("Calls and contacts", "அழைப்புகளும் தொடர்புகளும்", "Adding a favourite requests contacts access, then opens the phone-number picker. Calling a favourite or confirming 108 requests phone access. If denied, the number opens in the dialler instead. Do not call 108 for testing.", "விருப்ப நபரைச் சேர்க்கும்போது தொடர்புகள் அனுமதி கேட்டு எண்ணைத் தேர்ந்தெடுக்கலாம். விருப்ப நபரை அழைக்கும்போதும் அவசர அழைப்பை உறுதிப்படுத்தும்போதும் அழைப்பு அனுமதி கேட்கப்படும். மறுத்தால் எண் அழைப்புத் திரையில் திறக்கும். சோதனைக்காக அவசர எண்ணை அழைக்காதீர்கள்."),
            topic("Clock and sound", "நேரமும் ஒலியும்", "The clock uses 12-hour time with AM/PM; battery and charging text is compact. Select Media or Ringtone, then use minus/plus to change that stream's real index directly. The normal audio-settings permission is used; fixed/policy-blocked volume is reported, not bypassed. Silent/vibrate transitions stay in Android settings. Use hardware keys for in-call voice volume. Ringtone and media show their actual level/maximum separately, not decibels or a guessed active stream. Do Not Disturb is not overridden. Scroll the home screen to reach controls, including with large text.", "கடிகாரம் AM/PM உடன் 12 மணி நேரத்தைக் காட்டும்; மின்கலமும் மின்னேற்றமும் சிறிய எழுத்தில் தெரியும். ஊடகம் அல்லது அழைப்பு மணியைத் தேர்ந்தெடுத்து கழித்தல், கூட்டல் பொத்தான்களால் அதன் படிநிலையை நேரடியாக மாற்றலாம். சாதாரண ஒலி அமைப்பு அனுமதி பயன்படும்; அமைப்பு தடுத்தால் மீறாது. அமைதிநிலையை மாற்ற ஆண்ட்ராய்டு அமைப்பையும், பேசும் அழைப்பின் ஒலிக்கு வன்பொருள் பொத்தான்களையும் பயன்படுத்துங்கள். அழைப்பு மணியும் ஊடகமும் உண்மையான அளவு/அதிகபட்ச அளவைத் தனித்தனியாகக் காட்டும்; டெசிபல் அல்லது எந்த ஒலி செயலில் உள்ளது என்ற ஊகம் அல்ல. தொந்தரவு செய்யாதே அமைப்பு மீறப்படாது. பெரிய எழுத்திலும் பொத்தான்களை அடைய முகப்பை உருட்டலாம்."),
            topic("Favourite apps", "பிடித்த செயலிகள்", "Below favourite contacts, two-column icon/name tiles open your apps. Add/manage opens the launchable-app picker: plus adds a shortcut, minus removes a saved shortcut without uninstalling the app. Stay there to make several changes, then tap Back. Up to eight shortcuts are saved. Only package identities are saved locally, separately from contacts. An unavailable app cannot be added; remove its old shortcut if it was uninstalled. These choices are not uploaded.", "விருப்ப தொடர்புகளுக்குக் கீழே இரண்டு நெடுவரிசைகளில் சின்னம், பெயரைத் தொட்டுச் செயலிகளைத் திறக்கலாம். செயலிகளைச் சேர் / நீக்கு பக்கத்தில் + குறுக்குவழியைச் சேர்க்கும்; − குறுக்குவழியை மட்டும் நீக்கும், செயலியை நிறுவல் நீக்கம் செய்யாது. பல மாற்றங்கள் செய்து பின்செல் அழுத்தலாம். எட்டு குறுக்குவழிகள் வரை சேமிக்கலாம். செயலியின் தொகுப்புப் பெயர் மட்டும் தொடர்புகளிலிருந்து தனியாகச் சாதனத்தில் சேமிக்கப்படும்; பதிவேற்றப்படாது. கிடைக்காத செயலியைச் சேர்க்க முடியாது; நிறுவல் நீக்கம் செய்த செயலியின் பழைய குறுக்குவழியை நீக்கலாம்."),
            topic("Torch and battery", "விளக்கும் மின்கலமும்", "The torch needs camera permission on supported phones. Battery percentage and charging status come from Android, and update when they change. Unknown battery data is labelled unknown, not zero.", "ஆதரவு உள்ள தொலைபேசிகளில் விளக்கிற்கு கேமரா அனுமதி தேவை. மின்கல அளவும் மின்னேற்ற நிலையும் ஆண்ட்ராய்டிலிருந்து பெற்று மாறும்போது புதுப்பிக்கப்படும். தகவல் கிடைக்காவிட்டால் பூஜ்யம் என்று காட்டாது."),
            topic("Back and permissions", "பின்செல்லலும் அனுமதிகளும்", "Back closes the app list or guide but never closes the home screen. Permissions are requested only when used. This launcher posts no notifications, so it does not ask for notification access. Denied permissions can be changed in Android app Settings.", "பின்செல் செயலிப் பட்டியலையோ வழிகாட்டியையோ மூடும்; முகப்புத் திரையை மூடாது. பயன்படுத்தும்போதுதான் அனுமதி கேட்கப்படும். அறிவிப்பு அனுப்பாததால் அறிவிப்பு அனுமதி கேட்காது. மறுத்த அனுமதிகளை ஆண்ட்ராய்டின் செயலி அமைப்புகளில் மாற்றலாம்."),
            topic("About and updates", "செயலி விவரமும் புதுப்பிப்பும்", "About & update lists other apps and official project links. A read-only release-metadata check runs at most once per day when opened or resumed; a newer stable version shows an in-app notice and opens its official website section in the browser. The launcher does not download or install APKs. Checks depend on connectivity and available release metadata. Stop if Play Protect warns; the reported classification remains unresolved.", "இந்தச் செயலி மற்றும் புதுப்பிப்பு பக்கத்தில் மற்ற செயலிகளும் அதிகாரப்பூர்வ இணைப்புகளும் உள்ளன. திறக்கும்போது அல்லது முன்வரும்போது நாளுக்கு ஒருமுறை பொதுப் பதிப்பு விவரங்களை மட்டும் சரிபார்க்கும். புதிய நிலையான பதிப்புக்கான அறிவிப்பு அதிகாரப்பூர்வ இணையதளத்தை உலாவியில் திறக்கும். செயலி APK-ஐப் பதிவிறக்கவோ நிறுவவோ செய்யாது. இணைப்பு மற்றும் வெளியீட்டு விவரங்கள் கிடைப்பதைச் சரிபார்ப்பு பொறுத்தது. Play Protect எச்சரித்தால் நிறுத்துங்கள்; அதன் காரணம் இன்னும் உறுதியாகவில்லை."),
        ),
    )
    // Android TV Guard: keep the TV guide in the same shared bilingual directory.
    val tvGuard = GuideContent(
        intro = "Choose a topic with the remote and press OK to expand it.",
        introTa = "ரிமோட்டில் தலைப்பைத் தேர்ந்தெடுத்து OK அழுத்தி விரிவாக்குங்கள்.",
        topics = listOf(
            topic(
                "Home and default launcher", "முகப்பும் இயல்புநிலை முகப்பு செயலியும்",
                "In Tools & Settings choose Default Launcher and select TV Guard in Android. Home should return from other apps, tools and dialogs to the first available app tile. When there are no apps, the Tools tile is focused. Home routing depends on the TV system and its default-home setting.",
                "கருவிகள் & அமைப்புகளில் இயல்புநிலை முகப்பைத் தேர்ந்தெடுத்து Android-இல் TV Guard-ஐ அமைக்கவும். Home அழுத்தினால் பிற செயலி, கருவி அல்லது சாளரத்திலிருந்து முகப்பின் முதல் செயலிக்கு வர வேண்டும். செயலி இல்லாவிட்டால் கருவிகள் பெட்டி தேர்வாகும். இது டிவி அமைப்பையும் இயல்புநிலை முகப்பையும் பொறுத்தது."
            ),
            topic(
                "Lightweight and Expert settings", "எளிய முகப்பும் நிபுணர் அமைப்புகளும்",
                "TV Guard starts with only the launcher and basic settings. Open Tools & Settings → Expert settings, turn Expert on, and press OK on each optional switch you want. Turning Expert off pauses all extras but keeps your choices and launcher data. Turning it on again restores those choices and can restart a previously enabled file hub. CPU, RAM, storage and network pills need the top status bar; browser controls need the file hub. Memory savings depend on the device.",
                "முதலில் முகப்பும் அடிப்படை அமைப்புகளும் மட்டும் இயங்கும். கருவிகள் & அமைப்புகள் → நிபுணர் அமைப்புகளில் நிபுணர் முறையை இயக்கி, தேவையான ஒவ்வொரு வசதியிலும் OK அழுத்துங்கள். நிபுணர் முறையை நிறுத்தினால் கூடுதல் வசதிகள் நிற்கும்; தேர்வுகளும் முகப்புத் தகவல்களும் அழியாது. மீண்டும் இயக்கினால் தேர்வுகள் திரும்பும்; முன்பு இயக்கிய கோப்பு மையமும் தொடங்கலாம். CPU, RAM, சேமிப்பகம், இணையக் காட்டிகளுக்கு மேல் நிலைப் பட்டி தேவை; உலாவி ரிமோட்டுக்குக் கோப்பு மையம் தேவை. நினைவகச் சேமிப்பு சாதனத்தைப் பொறுத்தது."
            ),
            topic(
                "App options and remote", "செயலி விருப்பங்களும் ரிமோட்டும்",
                "Move with the D-pad and press OK to open a tile. Hold OK on an app or press Menu for its options. The arrow keys move among the dialog actions; Back closes the dialog or returns to the previous tools screen.",
                "திசைப் பொத்தான்களால் நகர்ந்து OK அழுத்தித் திறக்கவும். செயலியில் OK-ஐ அழுத்திப் பிடிக்கவும் அல்லது Menu அழுத்தவும்; விருப்பங்கள் திறக்கும். அம்புப் பொத்தான்கள் சாளரத்திலுள்ள செயல்களுக்கு நகரும். Back சாளரத்தை மூடும் அல்லது முந்தைய கருவித் திரைக்குத் திரும்பும்."
            ),
            topic(
                "Voice helper and privacy", "குரல் உதவியும் தனியுரிமையும்",
                "First enable Voice helper in Expert settings. Use its Tools button, a delivered voice/search key, or hold OK on the Home tab. Allow microphone access when asked. Some TVs reserve physical Home long-press and voice keys for Android, so those keys may not reach this app. Speech and text-to-speech services may use the internet. Basic TV answers need Hardware audit and are not general AI; screenshot and RAM boost need their own switches. Enable System assistant separately for an installed external assistant; its privacy policy applies.",
                "முதலில் நிபுணர் அமைப்பில் குரல் உதவியை இயக்குங்கள். கருவிகள் பொத்தான், டிவி அனுப்பும் குரல் விசை அல்லது முகப்பு தாவலில் OK-ஐ அழுத்திப் பிடிப்பதைப் பயன்படுத்தலாம். ஒலிவாங்கி அனுமதி தேவை. சில டிவிகள் Home நீண்ட அழுத்தத்தையும் குரல் விசைகளையும் Android-க்கே ஒதுக்குவதால் செயலிக்கு வராமல் போகலாம். பேச்சறிதலும் குரல் இயந்திரமும் இணையத்தைப் பயன்படுத்தலாம். அடிப்படை டிவி பதில்களுக்கு வன்பொருள் சோதனை தேவை; இது பொதுவான AI அல்ல. திரைப் படத்திற்கும் RAM பூஸ்டுக்கும் தனி சுவிட்சுகள் தேவை. நிறுவப்பட்ட வெளி உதவியாளருக்கான சுவிட்சைத் தனியாக இயக்கவும்; அதன் தனியுரிமை விதிகள் பொருந்தும்."
            ),
            topic(
                "Storage and Android evidence", "சேமிப்பகமும் ஆண்ட்ராய்டு சான்றுகளும்",
                "Enable Hardware audit in Expert settings; Tools then shows the candidate disk, reported data sizes, a rough accounting remainder and version/class probes. A mismatch is a warning, not proof of spoofing; the disk may be different or the firmware may change the readings. The remainder is not measured writable space. GB and GiB use different units. Do not fill the drive as a test without a backup.",
                "நிபுணர் அமைப்பில் வன்பொருள் சோதனையை இயக்கினால் கருவிகள் பகுதியில் கண்டறிந்த வட்டு, data அளவுகள், தோராய மீதி மற்றும் பதிப்பு/வகுப்புச் சோதனைகள் தெரியும். முரண்பாடு ஒரு எச்சரிக்கை மட்டுமே; வேறு வட்டாக இருக்கலாம் அல்லது firmware தகவலை மாற்றியிருக்கலாம். தோராய மீதி எழுதக்கூடிய காலி இடத்தின் அளவீடு அல்ல. GB மற்றும் GiB வெவ்வேறு அலகுகள். காப்பு இல்லாமல் சோதனைக்காக வட்டை நிரப்ப வேண்டாம்."
            ),
            topic(
                "CPU indicator", "செயலி பயன்பாட்டுக் காட்டி",
                "Enable the top status bar and CPU pill in Expert settings. The CPU pill samples Linux counters only while TV Guard is visible. A dash means the reading is unavailable. The percentage is not the one-minute load average.",
                "நிபுணர் அமைப்பில் மேல் நிலைப் பட்டியையும் CPU காட்டியையும் இயக்குங்கள். TV Guard திரையில் இருக்கும்போது மட்டும் லினக்ஸ் CPU எண்ணிக்கைகளின் மாற்றத்தை அளக்கும். கோடு காட்டினால் தகவல் கிடைக்கவில்லை. இது ஒரு நிமிட load average அல்ல."
            ),
            topic(
                "Wi-Fi file hub", "வைஃபை கோப்பு மையம்",
                "The file hub is off by default. Enabling it starts a local server while the activity exists; stop it from Wi-Fi Hub or Expert settings. It has no password or encryption: anyone on the local network may view, upload or delete Downloads and saved screenshots. Use only a trusted network. Browser remote actions are a separate switch; review files before installing. Re-enabling Expert can restart a saved hub choice.",
                "கோப்பு மையம் முதலில் நிறுத்தத்தில் இருக்கும். அதை இயக்கினால் செயலி இருக்கும் வரை உள்ளூர் சேவையகம் தொடங்கும்; வைஃபை மையம் அல்லது நிபுணர் அமைப்பில் நிறுத்தலாம். கடவுச்சொல்லோ குறியாக்கமோ இல்லை: உள்ளூர் வலையமைப்பில் யாரும் Downloads மற்றும் பழைய படங்களைப் பார்க்க, பதிவேற்ற அல்லது நீக்கலாம். நம்பகமான வலையமைப்பில் மட்டும் பயன்படுத்துங்கள். உலாவி ரிமோட் தனி சுவிட்சு; நிறுவுமுன் கோப்பைச் சரிபார்க்கவும். நிபுணர் முறையை மீண்டும் இயக்கினால் சேமித்த கோப்பு மையத் தேர்வும் தொடங்கலாம்."
            )
        )
    )

    // ---------------------------------------------------------------------------------------
    // Animal Sounds (விலங்கு ஒலிகள்)
    // ---------------------------------------------------------------------------------------
    val animalSounds = GuideContent(
        intro = "Animal Sounds listens for a few seconds after you tap, then lists possible sound sources using models that run on this phone. Nothing is confirmed by the app. Tap a topic to open it.",
        introTa = "விலங்கு ஒலிகள் நீங்கள் அழுத்தியபிறகு சில விநாடிகள் கேட்டு, இந்தப் போனிலேயே இயங்கும் மாடல்களால் சாத்தியமான ஒலி வகைகளைக் காட்டும். செயலி எதையும் உறுதிப்படுத்தாது. ஒரு தலைப்பைத் தொட்டு விரிவாக்குங்கள்.",
        topics = listOf(
            topic("What this app does", "இந்தச் செயலி என்ன செய்கிறது",
                "It guesses which animal or other sound source a short recording may contain, with a species model (BirdNET+ 3.0, about 79 MB, downloaded once) and a bundled basic model (YAMNet). It is experimental: scores are uncalibrated guesses, not probabilities, and the same sound can come from different animals. It does not translate an animal's thoughts, determine meaning or generate replies.",
                "குறுகிய பதிவில் எந்த விலங்கோ பிற ஒலி மூலமோ இருக்கலாம் என்று இது ஊகிக்கிறது; உயிரின மாடல் (BirdNET+ 3.0, சுமார் 79 MB, ஒருமுறை பதிவிறக்கம்) மற்றும் உட்பொதிக்கப்பட்ட அடிப்படை மாடல் (YAMNet) பயன்படுகின்றன. இது ஒரு சோதனை: மதிப்பெண்கள் சரிசெய்யப்படாத ஊகங்களே, நிகழ்தகவுகள் அல்ல; ஒரே ஒலி வேறு விலங்குகளிடமிருந்தும் வரலாம். விலங்கின் எண்ணத்தை மொழிபெயராது, பொருளை அறியாது, பதில் உருவாக்காது."),
            topic("First download (about 79 MB)", "முதல் பதிவிறக்கம் (சுமார் 79 MB)",
                "The Species model card on the main screen shows Download species model when the model is not installed. Tap it, read the mobile-data note and confirm. Model and label files download separately with real byte progress; keep the app open. Stop download cancels only the file still missing; files already verified stay installed. Each file is checked by SHA-256 before installation. Afterwards identification works offline, and a same-key app update keeps the files.",
                "உயிரின மாடல் நிறுவப்படாதபோது முதன்மைத் திரையின் உயிரின மாடல் அட்டையில் உயிரின மாடலைப் பதிவிறக்கு பொத்தான் தெரியும். அழுத்தி, மொபைல் தரவு குறிப்பைப் படித்து உறுதிப்படுத்துங்கள். மாடலும் பெயர்ப் பட்டியலும் தனித்தனியே, உண்மையான பைட் முன்னேற்றத்துடன் பதிவிறக்கப்படும்; செயலியைத் திறந்தே வைக்கவும். பதிவிறக்கத்தை நிறுத்து என்பது இன்னும் கிடைக்காத கோப்பை மட்டும் ரத்து செய்யும்; சரிபார்க்கப்பட்ட கோப்புகள் நீக்கப்படாது. ஒவ்வொரு கோப்பும் நிறுவுவதற்கு முன் SHA-256 மூலம் சரிபார்க்கப்படும். அதன்பிறகு இணையமின்றி அறிதல் வேலை செய்யும்; அதே கையொப்ப விசையிலான புதுப்பிப்பு கோப்புகளைக் காப்பாற்றும்."),
            topic("Listen: 3 seconds or 9 seconds", "கேட்பது: 3 விநாடி அல்லது 9 விநாடி",
                "Tap Identify animal sound; Android asks for microphone permission the first time. 3 seconds (default) listens to one window. 9 seconds listens to three windows and shows up to three guesses with the seconds each one qualified in; it may catch a quiet call but can also add false guesses. Stop ends listening. Replay my sample plays your own recording after a confirmation; it is not a generated reply.",
                "உயிரின ஒலியைக் கேள் பொத்தானை அழுத்துங்கள்; முதல் முறை Android ஒலிவாங்கி அனுமதியைக் கேட்கும். 3 விநாடி (இயல்பு) ஒரு பகுதியைக் கேட்கும். 9 விநாடி மூன்று பகுதிகளைக் கேட்டு, ஒவ்வொன்றும் எந்தெந்த விநாடிகளில் தகுதி பெற்றது என்பதுடன் மூன்று ஊகங்கள் வரை காட்டும்; மெல்லிய ஒலியைக் கண்டறியலாம், ஆனால் தவறான ஊகங்களும் கூடலாம். நிறுத்து பொத்தான் கேட்பதை நிறுத்தும். பதிவைக் கேள் உறுதிப்படுத்தியபிறகு உங்கள் சொந்தப் பதிவை மீண்டும் இயக்கும்; அது உருவாக்கப்பட்ட பதில் அல்ல."),
            topic("Reading the results", "முடிவுகளைப் படித்தல்",
                "Possible sound sources lists up to three guesses; they are unverified and can include people or other sounds. Unknown means nothing qualified, often because the sound was quiet or distant. The Group line (Bird, Insect, Amphibian, Mammal, Fish, Reptile, Arachnid, or a non-animal class) is display only; nothing is filtered or reordered. A species far from its known range, such as Wood Frog in Tamil Nadu, shows a caveat instead of being hidden. Human speech is shown as a real guess with a note that talking may mask quieter calls.",
                "சாத்தியமான ஒலி வகைகள் பகுதி மூன்று ஊகங்கள் வரை காட்டும்; அவை சரிபார்க்கப்படாதவை, மனிதர்களையோ பிற ஒலிகளையோ கூடக் காட்டலாம். தெளிவாகத் தெரியவில்லை என்றால் எதுவும் தகுதி பெறவில்லை; பெரும்பாலும் ஒலி மெல்லியதாகவோ தொலைவிலோ இருந்திருக்கும். வகை வரி (பறவை, பூச்சி, நீர்நில வாழ்வன், பாலூட்டி, மீன், ஊர்வன், சிலந்தி வகை அல்லது உயிரினமல்லாத வகை) காட்சிக்கு மட்டுமே; எதுவும் வடிகட்டப்படவோ மறுவரிசைப்படுத்தப்படவோ மாட்டாது. தமிழ்நாட்டில் Wood Frog போன்று இயல்பான எல்லைக்கு அப்பாற்பட்ட இனம் மறைக்கப்படாமல் எச்சரிக்கையுடன் காட்டப்படும். மனிதப் பேச்சும் ஒரு ஊகமாகவே காட்டப்படும்; பேச்சு மெல்லிய ஒலிகளை மறைக்கலாம் என்ற குறிப்புடன்."),
            topic("Reference photos", "மாதிரிப் படங்கள்",
                "On by default: after each identification the app sends only the species names to Wikipedia/Wikimedia Commons and shows a free-licence reference photo with its credit and licence links; the photo does not confirm what you heard, and not every species has one. Show reference photo does the same on demand, and Search images in browser sends the name to Google in your browser. The Load reference photos automatically switch is in ⚙ Settings; turning it off clears photos already shown.",
                "இயல்பாக இயக்கப்பட்டுள்ளது: ஒவ்வொரு அடையாளத்திற்கும் பிறகு செயலி இனப் பெயர்களை மட்டும் Wikipedia/Wikimedia Commons-க்கு அனுப்பி, இலவச உரிமமுள்ள மாதிரிப் படத்தை அதன் நன்றியும் உரிம இணைப்பும் கொண்டு காட்டும்; படம் நீங்கள் கேட்டதை உறுதிப்படுத்தாது; எல்லா இனங்களுக்கும் படம் கிடைக்காது. இணையத்தில் படங்களைத் தேடு என்பது உலாவியில் பெயரை Google-க்கு அனுப்பும். மாதிரிப் படங்களைத் தானாகக் காட்டு மாற்றி ⚙ அமைப்புகளில் உள்ளது; அணைத்தால் ஏற்கனவே காட்டிய படங்கள் நீங்கும்."),
            topic("Basic offline model (YAMNet)", "அடிப்படை இணையமில்லாத மாடல் (YAMNet)",
                "⚙ Settings → Basic offline listening → Listen with basic model runs the bundled YAMNet model without any download. It returns broad sound categories only, not species, and has no lizard class. The result appears on the main screen as Basic model result with its own replay button.",
                "⚙ அமைப்புகள் → அடிப்படை இணையமில்லாத கேட்பு → பொது ஒலியைக் கேள் என்பது உட்பொதிக்கப்பட்ட YAMNet மாடலை எந்தப் பதிவிறக்கமும் இல்லாமல் இயக்கும். இது பரந்த ஒலி வகைகளை மட்டுமே காட்டும், இனங்களை அல்ல; பல்லி வகை இல்லை. முடிவு முதன்மைத் திரையில் அடிப்படை மாடல் முடிவு என்று தனிப் பதிவைக் கேள் பொத்தானுடன் தோன்றும்."),
            topic("Species model files (advanced)", "உயிரின மாடல் கோப்புகள் (மேலதிகம்)",
                "⚙ Settings → Species model files (every control is shown in full; nothing hides behind a dropdown). Import the BirdNET+ 3.0 .tflite model and its labels CSV yourself from the Zenodo page (never the .onnx file); each file is SHA-256 verified before it replaces the installed one. Remove v3 files deletes the model and labels. The old bird-only model is no longer used; its remove button only reclaims storage.",
                "⚙ அமைப்புகள் → உயிரின மாடல் கோப்புகள் (எல்லாக் கட்டுப்பாடுகளும் முழுமையாகக் காட்டப்படும்; எதுவும் மறைக்கப்படாது). Zenodo பக்கத்திலிருந்து BirdNET+ 3.0 .tflite மாடலையும் அதன் பெயர்ப் பட்டியல் CSV-ஐயும் நீங்களே தேர்ந்தெடுக்கவும் (.onnx கோப்பை அல்ல); ஒவ்வொரு கோப்பும் நிறுவப்பட்டதற்குப் பதிலாக வருவதற்கு முன் SHA-256 மூலம் சரிபார்க்கப்படும். புதிய மாடல் கோப்புகளை நீக்கு மாடலையும் பெயர்ப் பட்டியலையும் நீக்கும். பழைய பறவை மாடல் இனி பயன்படுத்தப்படாது; அதன் நீக்கு பொத்தான் சேமிப்பிடத்தை மட்டுமே மீட்கும்."),
            topic("What it cannot do", "எதை முடியாது",
                "It cannot tell what a sound means, an animal's mood or any reply. There is no validated lizard or gecko classifier; rat calls are often ultrasonic and need a special microphone; ants use chemical signals that cannot be heard. Quiet, distant, wind-blown or overlapping sounds are missed or confused. No location filter is applied, so a species from another region can appear. A listed species is never a guarantee.",
                "ஒலியின் பொருளை, விலங்கின் மனநிலையை அல்லது எந்தப் பதலையும் இது சொல்ல முடியாது. சரிபார்க்கப்பட்ட பல்லி வகுப்பாளர் இல்லை; எலி ஒலிகள் பெரும்பாலும் மீயொலி, அதற்கு சிறப்பு ஒலிவாங்கி தேவை; எறும்புகளின் இரசாயக் குறிகளைக் கேட்க முடியாது. மெல்லிய, தொலைவான, காற்றில் கலந்த அல்லது ஒன்றின்மேல் ஒன்றான ஒலிகள் தவறவிடப்படலாம் அல்லது குழப்பமாகலாம். இடத்தை அடிப்படையாக எதுவும் வடிகட்டப்படாததால் வேறு பகுதியின் இனமும் தோன்றலாம். பட்டியலில் உள்ள இனம் என்பது எப்போதும் உறுதியல்ல."),
            topic("Privacy and permissions", "தனியுரிமையும் அனுமதிகளும்",
                "The microphone runs only after your tap and Android's permission, for the chosen 3 or 9 seconds. The sample stays in memory, is cleared when listening stops and is never written to a file or uploaded. Internet is used only for the one-time model download, reference photos (on by default; species names only) and a once-a-day read-only check of public release metadata; the website or GitHub sees ordinary request data such as your IP address. No location, analytics, accounts, ads or background listening. A recording can include nearby people's voices: get consent and use headphones for replay.",
                "ஒலிவாங்கி நீங்கள் அழுத்தி Android அனுமதியளித்த பிறகு மட்டுமே, தேர்ந்தெடுத்த 3 அல்லது 9 விநாடிகளுக்கு மட்டுமே இயங்கும். மாதிரி நினைவகத்திலேயே இருக்கும், கேட்பது நின்றதும் அழிக்கப்படும், கோப்பாக எழுதப்படாது, பதிவேற்றப்படாது. இணையம் பயன்படுவது ஒருமுறை மாடல் பதிவிறக்கம், மாதிரிப் படங்கள் (இயல்பாக இயக்கம்; இனப் பெயர்கள் மட்டும்), நாளுக்கு ஒருமுறை பொது வெளியீட்டு விவரங்களின் வாசிப்பு மட்டும்; இணையதளமோ GitHub ஆகியவை உங்கள் IP முகவரி போன்ற வழக்கமான கோரிக்கைத் தகவலைப் பெறலாம். இடம், புள்ளிவிவரம், கணக்கு, விளம்பரம், பின்னணிக் கேட்பு எதுவும் இல்லை. பதிவில் அருகில் உள்ளவர்களின் குரலும் இருக்கலாம்; ஒப்புதல் பெறுங்கள், மீண்டும் கேட்க ஹெட்ஃபோன் பயன்படுத்துங்கள்."),
            topic("Language and text size", "மொழியும் எழுத்தளவும்",
                "English / தமிழ் at the top of the main screen and of Settings switches the whole interface; the choice is remembered. The app follows your system font size and was checked at twice the default size in both languages; every control stays reachable by scrolling. Tamil text is drawn slightly smaller than English so both languages read at the same visual size.",
                "முதன்மைத் திரையின் மேலேயும் அமைப்புகளிலும் உள்ள English / தமிழ் முழு இடைமுகத்தையும் மாற்றும்; தேர்வு நினைவில் இருக்கும். செயலி உங்கள் அமைப்பின் எழுத்தளவைப் பின்பற்றும்; இரு மொழிகளிலும் இரு மடங்கு அளவில் சோதிக்கப்பட்டது; உருட்டி எல்லாக் கட்டுப்பாடுகளையும் அடையலாம். தமிழ் எழுத்து ஆங்கிலத்துடன் ஒரே தெரிவளவில் இருக்க சற்றுச் சிறியதாக வரையப்படும்."),
            topic("Settings, Back, About and updates", "அமைப்புகள், பின்செல்லல், பற்றி, புதுப்பிப்பு",
                "⚙ opens Settings; ← Back or the system Back button returns to the main screen. Guide and About are at the end of Settings; About lists our apps by name (Tamilan Store and DailyVault first) with the official website as the download place, the GitHub repository and credits. When online, the app reads public release metadata at most once a day; if a newer version exists it shows a notice whose button opens the official website. Download in your browser; Android then asks you to confirm the install. The app never downloads or installs an APK itself. Do not bypass an Android security warning.",
                "⚙ அமைப்புகளைத் திறக்கும்; ← பின் அல்லது அமைப்பு பொத்தான் முதன்மைத் திரைக்குத் திரும்பும். வழிகாட்டியும் இந்தச் செயலி பற்றியும் அமைப்புகளின் இறுதியில் உள்ளன; பற்றி பக்கம் எமது செயலிகளின் பெயர்களை (தமிழன் / Tamilan Store மற்றும் தினக்கணக்கு / DailyVault முதலில்), பதிவிறக்க இடமான அதிகாரப்பூர்வ இணையதளம், GitHub களஞ்சியம், நன்றிகளைக் காட்டும். இணையம் இருக்கும்போது நாளுக்கு ஒருமுறை பொது வெளியீட்டு விவரங்களை வாசிக்கும்; புதிய பதிப்பு இருந்தால் அதிகாரப்பூர்வ இணையதளத்தைத் திறக்கும் அறிவிப்பு காட்டும். உலாவியில் பதிவிறக்குங்கள்; பிறகு Android நிறுவலை உறுதிப்படுத்தக் கேட்கும். செயல் APK-ஐத் தானாக பதிவிறக்கவோ நிறுவவோ செய்யாது. Android பாதுகாப்பு எச்சரிக்கையை மீற வேண்டாம்."),
            topic("Tips for better results", "சிறந்த முடிவுகளுக்கான குறிப்புகள்",
                "Get closer and out of wind; shield the microphone with your hand. Try 9 seconds for a faint call, then compare the guesses with the group line and a reference photo. Do not play sounds to attract animals near nests or protected wildlife, and stop if an animal is disturbed.",
                "நெருங்கிச் செல்லுங்கள், காற்றில்லாத இடத்தில் இருங்கள்; கையால் ஒலிவாங்கியைக் காற்றிலிருந்து மறைக்கவும். மெல்லிய ஒலிக்கு 9 விநாடி முயற்சிக்கவும்; பிறகு ஊகங்களை வகை வரி மற்றும் மாதிரிப் படத்துடன் ஒப்பிடவும். கூடுகள் அல்லது பாதுகாக்கப்பட்ட வனவிலங்குகள் அருகில் விலங்குகளை அழைக்க ஒலிகளை இயக்க வேண்டாம்; விலங்கு தொந்தரவுபடுத்தப்பட்டால் நிறுத்துங்கள்."),
        ),
    )
}
