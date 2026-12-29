package com.universalrp.smartgallery

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private const val SITE = "https://universalrp2003.github.io/RP-Android-Apps/"
private const val REPO = "https://github.com/universalrp2003/RP-Android-Apps"

@Composable internal fun derivedVersionName(): String {
    val context = LocalContext.current
    return remember(context.packageName) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
}

@Composable internal fun PrivacyStatement() {
    Text(tr("Free and open source · GPLv3\nNo internet permission · No ads · No tracking",
        "இலவச திறந்த மூலச் செயலி · GPLv3\nஇணைய அனுமதி இல்லை · விளம்பரம் இல்லை · கண்காணிப்பு இல்லை"),
        style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(12.dp))
    Text(tr("Your photos, videos and text recognition stay on this device. No account, analytics or uploads. Sharing sends files to the app you choose. Website links open in your browser. While vault media is unlocked, screenshots and Recent Apps previews are blocked.",
        "படங்கள், காணொளிகள் மற்றும் உரை அறிதல் சாதனத்திலேயே இருக்கும். கணக்கு, பகுப்பாய்வு, பதிவேற்றம் இல்லை. பகிர்வில் தேர்ந்த செயலிக்குக் கோப்பு செல்லும். இணைப்புகள் உலாவியில் திறக்கும். வால்ட் ஊடகம் திறந்திருக்கும்போது திரைப்படங்களும் (screenshot) சமீபத்திய செயலிகள் முன்னோட்டமும் தடுக்கப்படும்."))
}

@Composable private fun Link(label:String, url:String) {
    val context=LocalContext.current
    TextButton({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }.onFailure {
        Toast.makeText(context,"No browser available",Toast.LENGTH_SHORT).show()
    } }) { Text(label) }
}

@Composable internal fun MainActivity.GuideLinks(welcome: Boolean = false) {
    var page by remember { mutableIntStateOf(-1) }
    val labels=listOf(tr("Guide & all features","வழிகாட்டி மற்றும் வசதிகள்"),tr("About Smart Gallery","செயலியைப் பற்றி"),tr("Our applications","எங்கள் செயலிகள்"))
    val features = tr("Complete Smart Gallery feature list", "ஸ்மார்ட் கேலரி முழு வசதிப் பட்டியல்")
    if (welcome) TextButton({page=0}) { Text(features) }
    else Column { labels.forEachIndexed { i,label -> TextButton({page=i}) { Text(label) } } }
    if(page>=0) AlertDialog({page=-1},title={Text(labels[page])},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            when(page) {
                0 -> {
                    val lines=remember { assets.open("features.txt").bufferedReader().use {it.readLines()} }
                    for(pair in lines) {
                        val heading=pair.substringBefore('|').length < 52
                        Text(if(Tamil.current) pair.substringAfter('|') else pair.substringBefore('|'),
                            style=if(heading) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                            color=if(heading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
                1 -> {
                    Text("Rameshprathap R – RP Ideas\nSmart Gallery ${derivedVersionName()} · Android 8+")
                    TextButton({page=0}) { Text(features) }
                    PrivacyStatement()
                    Text(tr("Only grant access to the media you want to browse. GPS, biometrics, picture-in-picture and wallpaper features depend on permission and device support. Scheduled bin cleanup runs locally.","விரும்பிய கோப்புகளுக்கு மட்டும் அனுமதி வழங்கவும். GPS, உயிர்முறை பூட்டு, சிறு சாளரம் மற்றும் பின்னணிக்கு சாதன ஆதரவு தேவை."))
                    Link(tr("Official website","அதிகாரப்பூர்வ தளம்"),SITE+"#app-smart-gallery")
                    Link(tr("Check for updates in browser","புதுப்பிப்புகள்"),SITE+"#app-smart-gallery")
                    Link(tr("Source code","மூலக் குறியீடு"),"$REPO/tree/main/smartgallery")
                    Link(tr("Repository","களஞ்சியம்"),REPO)
                    Link("GPLv3", "$REPO/blob/main/LICENSE")
                    Link(tr("Report an issue","பிழை தெரிவி"),"$REPO/issues")
                    Text("AndroidX · Media3 · Coil · Tesseract.js · Tesseract OCR · tessdata_fast")
                    TextButton({ page=2 }) { Text(labels[2]) }
                }
                else -> {
                    Link(tr("All apps on the website","அனைத்து செயலிகள்"),SITE)
                    val lines=remember { assets.open("apps.txt").bufferedReader().use {it.readLines()} }
                    for(line in lines) {
                        val parts=line.split('|'); Link(if(Tamil.current) parts[1].ifBlank {parts[0]} else parts[0],parts[2])
                    }
                }
            }
        }
    },confirmButton={TextButton({page=-1}){Text(tr("Close","மூடு"))}})
}
