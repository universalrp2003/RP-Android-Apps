package com.universalrp.sitekanakku

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Bilingual project information, kept in Settings so the five main tabs stay unchanged. */
@Composable
fun AboutDialog(language: AppLanguage, onDismiss: () -> Unit) {
    val context = LocalContext.current

    fun text(key: String): String = L10n.get(language, key)

    fun openLink(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(context, text("aboutLinkError"), Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text("about")) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text("appName"), style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${text("version")} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(text("aboutCandidate"), style = MaterialTheme.typography.bodySmall)
                Text(text("aboutTagline"), style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()

                Text(text("aboutContributors"), style = MaterialTheme.typography.titleMedium)
                Text(text("aboutProjectDeveloper"), style = MaterialTheme.typography.bodyMedium)
                Text(text("aboutAiAssistance"), style = MaterialTheme.typography.bodyMedium)
                TextButton(
                    onClick = { openLink("mailto:universalrp2003@gmail.com") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(text("aboutContact")) }
                HorizontalDivider()

                Text(text("aboutPrivacyTitle"), style = MaterialTheme.typography.titleMedium)
                Text(text("aboutPrivacy"), style = MaterialTheme.typography.bodyMedium)
                Text(text("aboutBackup"), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text("aboutSecurityWarning"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider()

                Text(text("aboutLicenseTitle"), style = MaterialTheme.typography.titleMedium)
                Text(text("license"), style = MaterialTheme.typography.bodyMedium)
                Text(text("aboutFont"), style = MaterialTheme.typography.bodyMedium)
                TextButton(
                    onClick = { openLink("https://universalrp2003.github.io/RP-Android-Apps/site-ledger.html") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(text("aboutWebsite")) }
                TextButton(
                    onClick = { openLink("https://github.com/universalrp2003/RP-Android-Apps") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(text("aboutGithub")) }
                TextButton(
                    onClick = { openLink("https://github.com/universalrp2003/RP-Android-Apps/blob/main/LICENSE") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(text("aboutLicenseLink")) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text("close")) }
        },
    )
}
