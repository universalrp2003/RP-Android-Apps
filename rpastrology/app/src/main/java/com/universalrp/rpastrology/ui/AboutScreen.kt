package com.universalrp.rpastrology.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.BuildConfig

/**
 * About page (owner 0.8.5): project credits + official links +
 * the RP Android app family. Every URL is copied verbatim from
 * the shared sister-app directory (`SisterApps` in :shared) used
 * by all other RP About screens — nothing is invented here.
 * Links only open on a user tap, via safeStartActivity.
 */
@Composable
fun AboutScreen(tamil: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) {
            Text(if (tamil) "← பின்செல்" else "← Back")
        }
        Text(
            if (tamil) "எங்களைப் பற்றி" else "About",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        // Installed version (owner 0.8.8) — BuildConfig.VERSION_NAME.
        Text(
            if (tamil) "பதிப்பு ${BuildConfig.VERSION_NAME}" else "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (tamil) "திட்ட உருவாக்கம் & நன்றி" else "Project Development & Thanks",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    if (tamil) {
                        "திட்ட உருவாக்கம்: ரமேஷ்பிரதாப் .R (universalrp2003@gmail.com)"
                    } else {
                        "Project development: Ramesh prathap .R (universalrp2003@gmail.com)"
                    }
                )
                Text(
                    if (tamil) {
                        "ஜோதிடக் கட்டமைப்பு & தர உறுதிப்பாடு: Google Gemini"
                    } else {
                        "Astrology architecture & QA: Google Gemini"
                    }
                )
                Text(
                    if (tamil) {
                        "மென்பொருள் உதவி: Arena.ai Agent Mode"
                    } else {
                        "Software assistance: Arena.ai Agent Mode"
                    }
                )
                AboutLink(
                    if (tamil) "RP-Android-Apps அதிகாரப்பூர்வ இணையதளம்" else "RP-Android-Apps Official Website",
                    AboutLinks.OFFICIAL_WEBSITE_URL
                ) { url -> safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                AboutLink(
                    if (tamil) "RP-Android-Apps GitHub களஞ்சியம்" else "RP-Android-Apps GitHub Repository",
                    AboutLinks.GITHUB_REPO_URL
                ) { url -> safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                // Manual update check (owner 0.8.8): opens the official
                // website in the browser on tap only — the app itself
                // holds no internet permission and checks nothing.
                TextButton(onClick = {
                    safeStartActivity(
                        context,
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse(AboutLinks.OFFICIAL_WEBSITE_URL + "#app-rpastrology")
                        )
                    )
                }) {
                    Text(
                        if (tamil) "புதுப்பிப்பு சரிபார் (இணையதளம்)"
                        else "Check for Updates (Website)"
                    )
                }
            }
        }
        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (tamil) "எங்களின் RP ஆண்ட்ராய்டு செயலிகள்" else "Our RP Android Apps",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                // The full verified family directory (owner 0.8.5):
                // the ten named apps plus every other app kept in
                // the shared directory (DailyVault, TV Guard,
                // System App Disabler, Weekly Money, Daily
                // Collection, Animal Sounds, Smart File Manager,
                // Tamilan Store).
                AboutLinks.releaseLinks.forEach { (label, url) ->
                    TextButton(onClick = {
                        safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }) {
                        Text(label)
                    }
                }
            }
        }
        Text(
            if (tamil) {
                "இந்தச் செயலி 100% ஆஃப்லைனில் இயங்குகிறது. இணையதள இணைப்புகள் உங்கள் தட்டலில் மட்டுமே திறக்கப்படும்."
            } else {
                "This app works 100% offline. Website links open only when you tap them."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AboutLink(label: String, url: String, onOpen: (String) -> Unit) {
    val text = buildAnnotatedString {
        withStyle(
            SpanStyle(
                color = Color(0xFF1A6FD4),
                textDecoration = TextDecoration.Underline
            )
        ) { append(label) }
        addStringAnnotation("URL", url, 0, label.length)
    }
    ClickableText(text = text, onClick = { offset ->
        text.getStringAnnotations("URL", offset, offset).firstOrNull()?.let {
            onOpen(it.item)
        }
    })
}
