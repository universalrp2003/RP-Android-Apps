package com.rpideas.secretmessage.wifitest

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * How a chat request should be presented *before* the app's own chat screen is open.
 *
 * The owner's complaint was exact and correct: "the call purpose is not fulfilled" if answering
 * means finding your way into a chat menu first. A phone call is answered from the lock screen, so
 * an incoming chat request now shows its own full-screen surface with Answer and Decline, and the
 * chat only opens behind it once the person answers.
 *
 * This object is the testable half: it decides what the surface should say and whether the phone
 * may show it over the lock screen. It holds no Android objects, so it runs in a plain JVM test.
 */
internal object IncomingCallSurface {
    /** Full-screen presentation needs the phone unlocked, or Android to let us show over the keyguard. */
    fun canShowOverLock(context: Context): Boolean {
        val keyguard = context.getSystemService(KeyguardManager::class.java) ?: return true
        if (!keyguard.isKeyguardLocked) return true
        // Android 10+ can show an activity over the lock screen when the activity opts in with
        // setShowWhenLocked, which WifiTestActivity does for this action. Below that, do not try.
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }

    /**
     * Whether tapping the notification should open the full-screen surface rather than the chat.
     * It does unless the app is already showing a different connection, where a silent takeover
     * would end a live chat or call.
     */
    fun shouldTakeOver(connected: Boolean, pendingIsThisRing: Boolean): Boolean = !connected || pendingIsThisRing

    /**
     * Who is calling, in the least revealing way that is still useful. The owner chose "name only
     * after unlocking" for the notification; on the full-screen surface, which is what a person
     * sees after unlocking (or over the keyguard on Android 10+), a saved label is shown, and a
     * device number otherwise.
     */
    fun callerLabel(savedLabel: String?, deviceId: String, discreet: Boolean): String = when {
        discreet -> tr("A remembered phone")
        !savedLabel.isNullOrBlank() -> savedLabel
        else -> tr("Phone {0}", PeerPins.formatDeviceId(deviceId))
    }

    /** The line under the name: what will happen if they answer. */
    fun subtitle(expiresInMillis: Long): String =
        if (expiresInMillis <= 0) tr("This request has expired.")
        else tr("Wants to chat. Expires in {0}", mmss(expiresInMillis))

    fun mmss(millis: Long): String {
        val total = (millis.coerceAtLeast(0) / 1000).toInt()
        return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60)
    }

    /** The intent that opens the full-screen surface for [ringId], from a notification. */
    fun intent(context: Context, ringId: String): Intent =
        Intent(context, WifiTestActivity::class.java)
            .setAction(RingNotifier.ACTION_ANSWER)
            .putExtra(RingNotifier.EXTRA_RING_ID, ringId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}

/**
 * The full-screen incoming surface. Deliberately only two actions: a phone call you cannot answer
 * in one tap is not a phone call. Everything else (end, mute, camera) belongs to the call that
 * opens after answering.
 */
@Composable
internal fun IncomingCallScreen(
    ring: IncomingRing,
    savedLabel: String?,
    discreet: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
) {
    var remaining by remember(ring.id) { mutableLongStateOf(remainingMillis(ring)) }
    LaunchedEffect(ring.id) {
        while (remaining > 0) {
            delay(1_000L)
            remaining = remainingMillis(ring)
        }
    }
    val name = IncomingCallSurface.callerLabel(savedLabel, ring.invite.contact.deviceId, discreet)

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                tr("Incoming chat request"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Call, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                IncomingCallSurface.subtitle(remaining),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!discreet) {
                Spacer(Modifier.height(4.dp))
                Text(
                    tr("You will be asked to confirm the safety code in the chat."),
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Button(
                    onClick = onDecline,
                    modifier = Modifier.weight(1f).height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(tr("Decline"), fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onAnswer,
                    modifier = Modifier.weight(1f).height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(tr("Answer"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun remainingMillis(ring: IncomingRing): Long =
    (Rings.ANSWER_WINDOW_MILLIS - (android.os.SystemClock.elapsedRealtime() - ring.receivedAtElapsed))
        .coerceAtLeast(0L)
