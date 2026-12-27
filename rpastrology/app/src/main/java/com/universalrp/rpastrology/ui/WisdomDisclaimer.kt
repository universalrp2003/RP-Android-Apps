package com.universalrp.rpastrology.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/**
 * Wisdom disclaimer (owner 0.8.5): shown on first launch and
 * whenever a new date of birth is calculated. Respectful,
 * bilingual, one acknowledgement button. Texts follow the app
 * language flag directly.
 */
@Composable
fun WisdomDisclaimerDialog(tamil: Boolean, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (tamil) "ஞானக் குறிப்பு" else "A Wisdom Note")
        },
        text = {
            Text(
                if (tamil) {
                    "இயற்கையின் ஆழமான இரகசியங்களை இந்த உலகில் யாராலும் 100% துல்லியமாக கணிக்க முடியாது. ஜோதிடம் வாழ்க்கைப் பாதையைக் காட்டும் ஒரு வழிகாட்டி விளக்கு மட்டுமே — இறுதி தீர்ப்பு அல்ல. இந்தக் கணிப்புகளை அறிவுடனும் விழிப்புணர்வுடனும் உங்கள் சுயமுயற்சியுடன் இணைத்துப் பயன்படுத்துங்கள்."
                } else {
                    "Nature's deepest secrets belong to the universe alone — no human or system can predict life with 100% certainty. Astrology is a guiding lamp, not an absolute decree. Use these insights with wisdom, awareness, and your own free will."
                }
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (tamil) "புரிந்துகொண்டேன்" else "I Understand")
            }
        }
    )
}
