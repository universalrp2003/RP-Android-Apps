package com.universalrp.updates

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * The unified RP Ideas About section (owner standard, see AGENTS.md
 * "NON-IGNORABLE RELEASE RULE: Unified RP Ideas About Page"). Modeled on Oor Arivippu's
 * Settings & About screen and improved with theme-aware Material 3 surfaces, a tappable
 * contributor mailto, clickable link rows, and a live numbered sibling-app directory driven
 * by [SisterApps.all] so it can never go stale. Every interactive row is focusable for
 * Android TV / D-pad navigation, and every browser launch is guarded with [runCatching]
 * so browserless TVs fail silently instead of crashing.
 */
@Composable
fun RpIdeasAboutSection(
    appId: String,
    versionName: String,
    versionCode: Int? = null,
    offlineOnly: Boolean = false,
    privacyNote: String? = null,
    webGuideUrl: String? = null,
    onOpenGuide: (() -> Unit)? = null,
    tamil: Boolean = AppLanguageState.current == AppLanguage.TAMIL,
) {
    val context = LocalContext.current
    fun bi(ta: String, en: String): String = if (tamil) ta else en
    fun openLink(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // About: dynamic version (never a hardcoded literal) + free/open-source line.
            Text(bi("செயலி விவரம் (About)", "About"), style = MaterialTheme.typography.titleLarge)
            Text(
                (if (versionCode != null) "${bi("பதிப்பு", "Version")}: $versionName ($versionCode)"
                else "${bi("பதிப்பு", "Version")}: $versionName"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                bi(
                    "இலவசம், திறந்த மூலம் · விளம்பரங்கள் இல்லை · கண்காணிப்பு இல்லை.",
                    "Free and open-source · No ads · No tracking.",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            HorizontalDivider()

            // Contributors: project lead (tappable mailto) + AI assistance credit.
            Text(bi("பங்களிப்பாளர்கள்", "Contributors"), style = MaterialTheme.typography.titleMedium)
            Text(
                text = bi(
                    "திட்ட உருவாக்கம்: Ramesh prathap .R · universalrp2003@gmail.com",
                    "Project development: Ramesh prathap .R · universalrp2003@gmail.com",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:universalrp2003@gmail.com"))
                            )
                        }
                    }
                    .padding(vertical = 4.dp),
            )
            Text(
                bi(
                    "AI மென்பொருள் உதவிப் பங்களிப்பு: Arena.ai Agent Mode",
                    "AI software assistance: Arena.ai Agent Mode",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            HorizontalDivider()

            // Official Links: website, GitHub repository, this app's latest public
            // release (derived live from SisterApps), and the optional web guide.
            Text(bi("அதிகாரப்பூர்வ இணைப்புகள்", "Official Links"), style = MaterialTheme.typography.titleMedium)
            TextButton(
                onClick = { openLink(SisterApps.OFFICIAL_WEBSITE_URL) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(bi("RP-Android-Apps அதிகாரப்பூர்வ இணையதளம்", "RP-Android-Apps Official Website")) }
            TextButton(
                onClick = { openLink(SisterApps.GITHUB_REPO_URL) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(bi("RP-Android-Apps GitHub களஞ்சியம்", "RP-Android-Apps GitHub Repository")) }
            SisterApps.byId(appId)?.let { app ->
                TextButton(
                    onClick = { openLink(SisterApps.releaseUrl(app)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (tamil) "${app.tamilName} சமீபத்திய பொதுப் பதிப்பு"
                        else "Latest public ${app.name} release",
                    )
                }
            }
            if (webGuideUrl != null) {
                TextButton(
                    onClick = { openLink(webGuideUrl) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(bi("இணைய வழிகாட்டி & மறைக்கப்பட்ட படங்கள்", "Web guide & redacted screenshots")) }
            }
            HorizontalDivider()

            // Optional app-specific privacy note.
            if (!privacyNote.isNullOrBlank()) {
                Text(privacyNote, style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()
            }

            // Our RP Ideas apps: live numbered directory from SisterApps.all. Each pill
            // opens that app's verified public release page in the browser.
            val siblings = SisterApps.all.filter { it.id != appId }
            Text(
                "${bi("எமது RP Ideas செயலிகள்", "Our RP Ideas apps")} (${siblings.size})",
                style = MaterialTheme.typography.titleMedium,
            )
            siblings.forEachIndexed { index, app ->
                val primary = if (tamil && app.tamilName.isNotBlank()) app.tamilName else app.name
                val secondary = if (tamil) app.name else app.tamilName
                val displayName = if (secondary.isBlank() || secondary == primary || primary.contains(secondary)) {
                    primary
                } else {
                    "$primary · $secondary"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(role = Role.Button) { openLink(SisterApps.releaseUrl(app)) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(displayName, style = MaterialTheme.typography.bodyMedium)
                }
            }
            HorizontalDivider()

            // Guide & update disclosure: honest about whether the app ever looks online.
            if (onOpenGuide != null) {
                TextButton(onClick = onOpenGuide, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        bi("வழிகாட்டி — எப்படிப் பயன்படுத்துவது", "Guide — how to use this app"),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
            Text(
                if (offlineOnly) bi(
                    "இந்தச் செயலி 100% ஆஃப்லைனில் வேலை செய்யும். இது இணையச் சரிபார்ப்புகள் எதுவும் செய்யாது, தரவை எங்கும் அனுப்பாது. புதுப்பிப்புகளை அதிகாரப்பூர்வ இணையதளம் அல்லது தமிழன் நிரலில் இருந்து கைமுறையாக நிறுவவும்.",
                    "This app works 100% offline. It makes no internet checks and sends no data anywhere. Install updates manually from the official website or Tamilan Store.",
                ) else bi(
                    "இந்தச் செயலி பொதுப் பதிப்புத் தகவலுக்காக அதிகாரப்பூர்வ இணையதளத்தை நாளுக்கு ஒருமுறை சரிபார்க்கும். செயலித் தரவு அனுப்பப்படாது, ஆனால் இணையதளம்/GitHub உங்கள் IP முகவரி போன்ற வழக்கமான கோரிக்கைத் தகவலைப் பெறலாம். புதுப்பிப்புப் பக்கங்கள் உங்கள் உலாவியில் மட்டுமே திறக்கும், இந்தச் செயலி APK-களைத் தானே பதிவிறக்கவோ நிறுவவோ செய்யாது.",
                    "This app checks the official website once a day for public release metadata only. No app content is sent, but the website/GitHub may receive ordinary request metadata such as your IP address. Update pages open in your browser only, and this app never downloads or installs APKs itself. Android asks for your confirmation before any install.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = { openLink(SisterApps.OFFICIAL_WEBSITE_URL) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(bi("அதிகாரப்பூர்வ இணையதளத்தைத் திறக்கவும்", "Open official website")) }
            Text(
                bi(
                    "ஆண்ட்ராய்டு பாதுகாப்பு எச்சரிக்கையைத் தவிர்க்க வேண்டாம்.",
                    "Do not bypass an Android security warning.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Shared About screen with official website release links; update APKs stay in the
 * browser/Android flow. Renders the unified [RpIdeasAboutSection] standard so every
 * suite app's About page carries the same contributors, links, directory and disclosure.
 * [prefix] is retained for call-site compatibility; the standard section derives this
 * app's official release link from [SisterApps] instead of a caller-supplied prefix.
 */
@Composable
fun SuiteAbout(appId: String, prefix: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
    }
    val versionCode = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode }
            .getOrNull()?.toInt()
    }
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppLanguageToggle()
        Text(suiteText("இந்தச் செயலி", "About"), style = MaterialTheme.typography.headlineSmall)
        TextButton(onClick = onBack) { Text(suiteText("பின்செல்", "Back")) }
        // All three current suite callers (Expense Tracker, Elderly Launcher, Tamil
        // Podcast Player) declare INTERNET for the once-daily public release metadata
        // check, so the honest disclosure is the online variant.
        RpIdeasAboutSection(
            appId = appId,
            versionName = versionName.ifBlank { "?" },
            versionCode = versionCode,
            offlineOnly = false,
        )
    }
}

private fun suiteText(tamil: String, english: String): String =
    if (AppLanguageState.current == AppLanguage.TAMIL) tamil else english
