package com.universalrp.rpastrology.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.R

private data class GuideTopic(
    val titleTa: String,
    val titleEn: String,
    val bodyTa: String,
    val bodyEn: String
)

/**
 * Built-in bilingual User Guide (owner 0.8.3): opened from the ?
 * button in the top app bar; language follows the த/E toggle.
 * Seven expandable accordion topics in simple, non-technical words.
 */
private val GUIDE_TOPICS = listOf(
    GuideTopic(
        titleTa = "ஜாதகம் உருவாக்குதல் & இடம் தேர்வு",
        titleEn = "Creating a Chart & Location",
        bodyTa = "முகப்புத் திரையில் உங்கள் பெயர், பிறந்த தேதி (dd/MM/yyyy), பிறந்த நேரம் மற்றும் பிறந்த இடத்தை உள்ளிடவும். தேதியை நீங்கள் தட்டச்சு செய்யும்போதே / தானாகச் சேரும் — எடுத்துக்காட்டு: 13081981 என்று தட்டச்சு செய்தால் 13/08/1981 எனக் காட்டும். 📅 பொத்தானை அழுத்தி காலண்டரிலும் தேர்ந்தெடுக்கலாம். இடம் தேடுபொருளில் 18,000+ நகரங்களைத் தேடலாம். சரியான பிறப்பிடத்திற்கு, Google Maps-இல் அந்த இடத்தை நீண்ட நேரம் அழுத்திப் பகிருங்கள் — ஆயத்தொலைவுகள் தானாக நிரப்பப்படும்.",
        bodyEn = "On the home screen, enter the name, birth date (dd/MM/yyyy), birth time and birth place. As you type the date, / is added automatically — typing 13081981 shows 13/08/1981. You can also pick the date from the calendar with the 📅 button. Search 18,000+ cities in the place box. For the exact birth spot, long-press that place in Google Maps and Share it here — coordinates fill in automatically."
    ),
    GuideTopic(
        titleTa = "3D நேரலை வானம் & திசைகாட்டி",
        titleEn = "Live 3D Sky & Compass",
        bodyTa = "3D வானம் உங்கள் இருப்பிடத்தின் மேலுள்ள உண்மையான வானத்தைக் காட்டும். Horizon, Dome, Top ஆகிய காட்சிகளில் மாறலாம். திசைகாட்டி திரையுடன் சீரமைக்கப்படும் — தொலைபேசியை லேசாகச் சாய்த்து வானத்தைத் திருப்பிப் பார்க்கவும். Time Machine மூலம் நேரத்தை வேகமாக ஓட்டலாம்: 1ம/வி (ஒரு நிமிடம் ஒரு வினாடியில்), 1நா/வி (ஒரு நாள் ஒரு வினாடியில்).",
        bodyEn = "The 3D sky shows the real sky above your location. Switch between Horizon, Dome and Top views. The compass aligns with the screen — tilt the phone gently to turn the sky. With Time Machine you can run time fast: 1m/s (one minute per second), 1d/s (one day per second)."
    ),
    GuideTopic(
        titleTa = "KP அறிஞர் (ஆஃப்லைன் கேள்வி-பதில்)",
        titleEn = "KP Brain (Offline Q&A)",
        bodyTa = "மிக முக்கியமான கேள்வியைத் தட்டவும் அல்லது சொந்தமாகத் தட்டச்சு செய்யவும் — எடுத்துக்காட்டு: \"எனக்கு வேலை கிடைக்குமா?\" முதலில் Clear Answer (தெளிவான பதில்) வண்ண அட்டையில் காட்டும். மேலும் விவரம் வேண்டுமானால் KP Proof (ஆதாரம்) பகுதியை விரித்துப் பார்க்கவும். எல்லாக் கணக்கீடும் உங்கள் தொலைபேசியிலேயே நடக்கும் — இணையம் தேவையில்லை.",
        bodyEn = "Tap one of the important questions or type your own — for example, \"Will I get a job?\" The Clear Answer appears first in the coloured card. Expand the KP Proof section only if you want the details behind it. Everything is calculated on your phone itself — no internet needed."
    ),
    GuideTopic(
        titleTa = "துல்லியமான பிறந்த நேரம் (BTR)",
        titleEn = "Birth Time Rectification",
        bodyTa = "உங்கள் பிறந்த நேரம் சரியாகத் தெரியாவிட்டால்: Auto-Predicted Past Events (கணிக்கப்பட்ட கடந்த நிகழ்வுகள்) பட்டியலில் ஒவ்வொன்றையும் ஆம் / தேதி மாற்று / இல்லை என உறுதிப்படுத்தவும். பிறகு 5–10 உண்மையான வாழ்க்கை நிகழ்வுகளை (திருமணம், வேலை, குழந்தை பிறப்பு போன்றவை) தேதியுடன் சேர்க்கவும். செயலி அந்த நிகழ்வுகளுடன் பொருந்தும் பிறந்த வினாடியைத் துல்லியமாகக் கண்டறியும்.",
        bodyEn = "If your birth time is not exact: in the Auto-Predicted Past Events list, confirm each one with Yes / Change Date / No. Then add 5–10 real life events (marriage, job, childbirth, etc.) with their dates. The app pinpoints the birth second that matches those events."
    ),
    GuideTopic(
        titleTa = "பஞ்சாங்கம், முகூர்த்தம் & மாதாந்திர நல்ல நாட்கள்",
        titleEn = "Panchangam, Muhurtham & Monthly Calendar",
        bodyTa = "பஞ்சாங்கத்தில் தினசரி திதி, நட்சத்திரம், யோகம், கரணம், ராகு காலம், எமகண்டம், குளிகை மற்றும் பிரம்ம முகூர்த்தம் காணலாம். மாதாந்திர நாட்காட்டியில் பச்சை (நல்ல நாள்), அம்பர் (கவனம்), சிவப்பு (தவிர்க்கவும்) என வண்ணங்களில் காட்டும்; சந்திராஷ்டமம் மற்றும் தாரா பலம் அடிப்படையில் வகைப்படுத்தப்படும். முகூர்த்தம் தேடல், முக்கிய நிகழ்வுகளுக்கு சிறந்த நேர ஜன்னல்களைக் கண்டறியும்.",
        bodyEn = "Panchangam shows the daily Tithi, Star, Yoga, Karanam, Rahu Kalam, Yamagandam, Guligai and Brahma Muhurtham. The monthly calendar marks days Green (good), Amber (caution) and Red (avoid), based on Chandrashtamam and Tara Balam. Muhurtham search finds the best time windows for important events."
    ),
    GuideTopic(
        titleTa = "KP திருமணப் பொருத்தம்",
        titleEn = "KP Marriage Matching",
        bodyTa = "மணமகன் மற்றும் மணமகளின் பிறந்த தேதி (dd/MM/yyyy), நேரம், இடம் ஆகியவற்றை உள்ளிடவும் — சேமித்த சுயவிவரத்திலிருந்தும் எடுக்கலாம். 7ஆம், 5ஆம், 11ஆம் வீடுகளின் CSL சரிபார்ப்பு, புனர்ப்பூ தோஷம் (சந்திரன்–சனி) மற்றும் தசா சந்தி எச்சரிக்கைகள் தெளிவாகக் காட்டப்படும்.",
        bodyEn = "Enter the groom's and bride's birth date (dd/MM/yyyy), time and place — or load them from saved profiles. The 7th, 5th and 11th house CSL checks, Punarpu Dosham (Moon–Saturn) and Dasha Sandhi warnings are shown clearly."
    ),
    GuideTopic(
        titleTa = "PDF, AI-க்கு பகிர் & JSON காப்பு",
        titleEn = "PDF Export, Share to AI & JSON Backup",
        bodyTa = "ஜாதகத்தை 27 பக்க PDF ஆகச் சேமிக்கலாம் அல்லது நேரடியாகப் பகிரலாம். \"AI-க்கு பகிர்\" மூலம் சரிபார்க்கப்பட்ட KP தகவல் தொகுப்பு எந்த AI அரட்டைக்கும் அனுப்பலாம். JSON காப்பு உங்கள் சேமித்த ஜாதகங்கள் அனைத்தையும் ஒரே கோப்பில் பாதுகாக்கும் — பின்னர் மீண்டும் இறக்குமதி செய்யலாம்.",
        bodyEn = "Save the chart as a 27-page PDF or share it directly. \"Share to AI\" sends the verified KP dossier to any AI chat. JSON backup keeps all your saved charts in one file — you can import it back later."
    )
)

@Composable
private fun GuideTopicCard(topic: GuideTopic, tamil: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .animateContentSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (tamil) topic.titleTa else topic.titleEn,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Text(if (expanded) "▾" else "▸", fontWeight = FontWeight.Bold)
            }
            if (expanded) {
                Text(
                    if (tamil) topic.bodyTa else topic.bodyEn,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
fun UserGuideScreen(tamil: Boolean, onBack: () -> Unit, onAbout: (() -> Unit)? = null) {
    var expandedIndex by remember { mutableStateOf(-1) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TextButton(onClick = onBack) { Text("← " + stringResource(R.string.back)) }
        // "?" (owner 0.8.5): the guide also links to the About page,
        // so credits are one tap from here.
        if (onAbout != null) {
            TextButton(onClick = onAbout) {
                Text(if (tamil) "? எங்களைப் பற்றி" else "? About")
            }
        }
        Text(
            if (tamil) "வழிகாட்டி" else "User Guide",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            if (tamil) "ஒவ்வொரு தலைப்பையும் தட்டி விவரங்களைப் பார்க்கவும்."
            else "Tap any topic to expand the details.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        GUIDE_TOPICS.forEachIndexed { idx, topic ->
            GuideTopicCard(
                topic = topic,
                tamil = tamil,
                expanded = expandedIndex == idx,
                onToggle = { expandedIndex = if (expandedIndex == idx) -1 else idx }
            )
        }
    }
}
