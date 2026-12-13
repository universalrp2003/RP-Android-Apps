package com.universalrp.smsguard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.smsguard.engine.AnnouncementLogCodec
import com.universalrp.smsguard.engine.AnnouncementOutcome
import com.universalrp.smsguard.engine.AnnouncementRecord
import com.universalrp.smsguard.service.AnnouncementDiagnostics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Plain wording for what happened to an announcement. No Android types, so it is unit-tested. */
object AnnouncementLabels {
    fun title(tamil: Boolean): String =
        if (tamil) "சமீபத்திய குரல் அறிவிப்புகள்" else "Recent voice announcements"

    fun empty(tamil: Boolean): String =
        if (tamil) {
            "இன்னும் பதிவு இல்லை. அடுத்த செய்தி வந்ததும் அது வாசிக்கப்பட்டதா, இல்லையெனில் ஏன் என்பது இங்கே தெரியும்."
        } else {
            "Nothing recorded yet. After the next message, this shows whether it was read aloud and, if not, why."
        }

    fun footnote(tamil: Boolean): String =
        if (tamil) {
            "நேரமும் முடிவும் மட்டும் இந்தப் போனில் சேமிக்கப்படும்; செய்தியின் உள்ளடக்கம் சேமிக்கப்படாது."
        } else {
            "Only the time and the result are kept, on this phone. Message text is never kept here."
        }

    fun describe(record: AnnouncementRecord, tamil: Boolean): String {
        val base = when (record.outcome) {
            AnnouncementOutcome.SPOKEN ->
                if (AnnouncementLogCodec.wasLate(record)) {
                    val seconds = record.waitMs / 1000L
                    if (tamil) "தாமதமாக வாசிக்கப்பட்டது — செய்தி வந்து $seconds வினாடி கழித்து"
                    else "Read aloud late — $seconds s after the message arrived"
                } else {
                    if (tamil) "வாசிக்கப்பட்டது" else "Read aloud"
                }
            AnnouncementOutcome.STOPPED_SCREEN ->
                if (tamil) "நிறுத்தப்பட்டது — திரை இயக்கப்பட்டது" else "Stopped — the screen was turned on"
            AnnouncementOutcome.STOPPED_BY_OWNER ->
                if (tamil) "நிறுத்து பொத்தானால் நிறுத்தப்பட்டது" else "Stopped with the Stop button"
            AnnouncementOutcome.REPLACED ->
                if (tamil) "புதிய அறிவிப்பு இதன் இடத்தைப் பிடித்தது" else "Replaced by a newer announcement"
            AnnouncementOutcome.SKIPPED_CALL ->
                if (tamil) "வாசிக்கப்படவில்லை — அழைப்பு நடந்துகொண்டிருந்தது" else "Not read — a phone call was in progress"
            AnnouncementOutcome.SKIPPED_APP_VOLUME_ZERO ->
                if (tamil) "வாசிக்கப்படவில்லை — இங்குள்ள குரல் ஒலியளவு பூஜ்ஜியம்" else "Not read — the voice volume here is set to 0"
            AnnouncementOutcome.SKIPPED_PRIVATE ->
                if (tamil) "வாசிக்கப்படவில்லை — பாதுகாப்பாக வாசிக்க எதுவும் இல்லை" else "Not read — nothing safe to say aloud"
            AnnouncementOutcome.NO_VOICE ->
                if (tamil) "வாசிக்கப்படவில்லை — இந்த மொழிக்குப் போனில் குரல் இல்லை" else "Not read — no on-device voice for this language"
            AnnouncementOutcome.FAILED ->
                if (tamil) "வாசிக்கப்படவில்லை — குரல் இயந்திரம் தொடங்கவில்லை" else "Not read — the voice engine did not start"
        }
        val muted = record.outcome == AnnouncementOutcome.SPOKEN && record.mediaVolumeZero
        return if (!muted) {
            base
        } else if (tamil) {
            "$base · போனின் மீடியா ஒலியளவு பூஜ்ஜியம், அதனால் கேட்டிருக்காது"
        } else {
            "$base · the phone's media volume was 0, so it could not be heard"
        }
    }

    /** True when the line reports a message that was not heard, or was heard late. */
    fun isProblem(record: AnnouncementRecord): Boolean = when (record.outcome) {
        AnnouncementOutcome.SPOKEN -> AnnouncementLogCodec.wasLate(record) || record.mediaVolumeZero
        AnnouncementOutcome.STOPPED_BY_OWNER, AnnouncementOutcome.REPLACED -> false
        else -> true
    }
}

@Composable
fun RecentAnnouncementsCard(tamil: Boolean, palette: GuardPalette) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { AnnouncementDiagnostics.ensureLoaded(context) }
    val recent by AnnouncementDiagnostics.recent.collectAsState()
    val timeFormat = SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            AnnouncementLabels.title(tamil),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = palette.textPrimary,
        )
        if (recent.isEmpty()) {
            Text(AnnouncementLabels.empty(tamil), fontSize = 12.sp, color = palette.textMuted)
        } else {
            recent.takeLast(5).reversed().forEach { record ->
                Text(
                    "${timeFormat.format(Date(record.atEpochMs))} · ${AnnouncementLabels.describe(record, tamil)}",
                    fontSize = 12.sp,
                    color = if (AnnouncementLabels.isProblem(record)) palette.warnAmber else palette.textMuted,
                )
            }
        }
        Text(AnnouncementLabels.footnote(tamil), fontSize = 11.sp, color = palette.textMuted)
    }
}
