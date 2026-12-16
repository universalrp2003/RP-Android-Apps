package com.universalrp.smartfiles

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.universalrp.smartfiles.core.Choice
import com.universalrp.smartfiles.core.DayNight
import com.universalrp.smartfiles.core.Fault
import com.universalrp.smartfiles.core.Job
import com.universalrp.smartfiles.core.JobKind
import com.universalrp.smartfiles.core.JobState
import com.universalrp.smartfiles.core.Names
import com.universalrp.updates.AppLanguageState
import com.universalrp.updates.DailyWebsiteUpdateNotice
import com.universalrp.updates.GuideScreen
import kotlinx.coroutines.delay
import java.util.Calendar

class MainActivity : LockedActivity() {
    /** Tasks whose end has been told to the person already. */
    private val told = HashSet<Long>()

    private val listener: () -> Unit = {
        ui.tick++
        if (ui.generation != Hub.generation) ui.generation = Hub.generation
        tellFinished()
    }

    private val clock = Handler(Looper.getMainLooper())
    /** Looks at the time once a minute while the app is on the screen, for the day and night colours. */
    private val minute = object : Runnable {
        override fun run() {
            readTime()
            clock.postDelayed(this, 60_000)
        }
    }

    private fun readTime() {
        ui.night = DayNight.isNight(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
        ui.phoneDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    /** The clock and battery signs at the top are drawn dark on the white page and light on the dark one. */
    private fun colourBars(dark: Boolean) {
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        window.setBackgroundDrawable(ColorDrawable(if (dark) 0xFF0E1113.toInt() else Color.WHITE))
    }

    /**
     * A task that ends while the app is on the screen says so in the line at the bottom: "done"
     * with what was done, or what went wrong. Nothing ends silently.
     */
    private fun tellFinished() {
        for (job in Hub.engine.jobs) {
            if (!job.finished || !told.add(job.id)) continue
            if (job.state == JobState.CANCELLED || ui.screen == Screen.Tasks) continue
            val failure = job.failure
            val copying = job.kind == JobKind.COPY || job.kind == JobKind.MOVE
            when {
                job.state == JobState.FAILED && job.kind == JobKind.EXTRACT && (failure?.fault == Fault.ENCRYPTED || failure?.fault == Fault.WRONG_PASSWORD) ->
                    ui.failed(tr("இது கடவுச்சொல்லால் பூட்டப்பட்டுள்ளது. கோப்பைத் தொட்டுத் திறந்து கடவுச்சொல்லை உள்ளிடவும்.", "This archive is locked with a password. Tap the file to open it and enter the password."))
                job.state == JobState.FAILED ->
                    ui.failed(tr("பணி தோல்வியடைந்தது: ", "The task failed: ") + faultText(failure?.fault ?: Fault.OTHER) + tr(". விவரம் \"பணிகள்\" பக்கத்தில்.", ". Details are on the Tasks page."))
                job.problemCount > 0 ->
                    ui.failed(tr("பணி ${job.problemCount} சிக்கல்களுடன் முடிந்தது. விவரம் \"பணிகள்\" பக்கத்தில்.", "The task ended with ${job.problemCount} problems. Details are on the Tasks page."))
                // Every name was already there and every one was skipped: nothing was done, and "done" would be untrue.
                copying && job.skipped > 0 && job.doneFiles <= job.skipped ->
                    ui.message = tr("எதுவும் மாற்றப்படவில்லை: ${job.skipped} தவிர்க்கப்பட்டன", "Nothing was changed: ${job.skipped} skipped")
                // Owner's request, 15 December 2026: every action that ends says so, not only the ones that fail.
                else -> ui.done(doneText(job.kind, job.itemCount, job.skipped, job.result?.substringAfterLast('/'), job.destination?.let { folderTitle(it) }))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Hub.init(this)
        ui.load(Hub.store)
        readTime()
        colourBars(ui.dark)
        super.onCreate(savedInstanceState)
        AppLanguageState.initialize(this)
        ui.access = Device.hasAccess(this)
        ui.picker = Picker.settle(this)
        // What ended before this screen was opened is old news.
        for (job in Hub.engine.jobs) if (job.finished) told.add(job.id)
        Hub.listen(listener)
        setContent {
            val dark = ui.dark
            LaunchedEffect(dark) { colourBars(dark) }
            SmartTheme { Guard { Root() } }
        }
    }

    override fun onStart() {
        super.onStart()
        Hub.uiVisible = true
        ui.shown = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // The person may have come back from Android's permission page, or put in a memory card.
        ui.access = Device.hasAccess(this)
        Hub.refreshVolumes()
        if (!locked) consumePin()
        if (ui.access) Hub.purgeBinIfDue()
        ui.resumes++
        ui.generation = Hub.generation
        clock.removeCallbacks(minute)
        minute.run()
    }

    override fun onPause() {
        clock.removeCallbacks(minute)
        super.onPause()
    }

    override fun onStop() {
        Hub.uiVisible = false
        // The built-in audio player stops here: it has no part that runs in the background.
        ui.shown = false
        super.onStop()
    }

    override fun onDestroy() {
        Hub.unlisten(listener)
        super.onDestroy()
    }
}

@Composable
private fun Root() {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            if (!ui.access) {
                AccessScreen()
            } else {
                AskForNotifications()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (val screen = ui.screen) {
                        Screen.Home -> HomeScreen()
                        Screen.Vault -> VaultScreen()
                        is Screen.Analysis -> AnalysisScreen(screen.root, screen.mode)
                        Screen.Browse -> BrowseScreen()
                        is Screen.Kind -> KindScreen(screen.category)
                        Screen.Search -> SearchScreen()
                        Screen.Bin -> BinScreen()
                        Screen.Tasks -> TasksScreen()
                        Screen.Wifi -> WifiScreen()
                        is Screen.Archive -> ArchiveScreen(screen.file)
                        Screen.Settings -> SettingsScreen()
                        Screen.About -> AboutScreen()
                        is Screen.Picture -> PictureScreen(screen.file)
                        is Screen.Sound -> SoundScreen(screen.file)
                        is Screen.Video -> VideoScreen(screen.file)
                        is Screen.Document -> DocumentScreen(screen.file)
                        is Screen.Words -> WordsScreen(screen.file)
                        Screen.Guide -> GuideScreen(SmartGuide.content, isTamil, onBack = { ui.pop() })
                    }
                }
                if (ui.screen != Screen.Tasks) TaskStrip()
                MessageLine()
                ConflictDialog()
                ui.shortcutApk?.let { file -> ApkDialog(file) { ui.shortcutApk = null } }
                DailyWebsiteUpdateNotice("filemanager", isTamil)
            }
        }
    }
}

/** Shown until Android lets the app see the files. Says plainly what is asked and why. */
@Composable
private fun AccessScreen() {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        ui.access = granted
        refused = !granted
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("ஸ்மார்ட் கோப்பு மேலாளர்", "Smart File Manager"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { AppLanguageState.toggle(context) }, modifier = Modifier.testTag("language")) { Text(tr("English", "தமிழ்")) }
        }
        Text(tr("உங்கள் கோப்புகளைக் காட்ட அனுமதி தேவை", "Permission is needed to show your files"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(tr(
            "கோப்புறைகளைக் காட்ட, நகலெடுக்க, நகர்த்த, நீக்க, இந்தச் செயலிக்கு \"அனைத்துக் கோப்புகளுக்கும் அணுகல்\" என்ற ஆண்ட்ராய்டு அனுமதி தேவை. இது பெரிய அனுமதி; ஆகவே தெளிவாகச் சொல்கிறோம்:",
            "To show folders and to copy, move and delete files, this app needs Android's \"All files access\" permission. It is a big permission, so here is exactly what it is used for:",
        ))
        Text(tr(
            "• கோப்புகள் இந்த போனிலேயே இருக்கும். செயலி அவற்றில் எதையும் இணையத்திற்கு அனுப்பாது.\n• விளம்பரம் இல்லை, கணக்கு இல்லை, கண்காணிப்பு இல்லை.\n• நீங்கள் \"வைஃபை பரிமாற்றம்\" என்பதை இயக்கினால் மட்டும், நீங்கள் தேர்ந்த கோப்புறை உங்கள் வைஃபையில் உள்ள கணினிக்குத் தெரியும்.\n• நீக்கியவை முதலில் மறுசுழற்சித் தொட்டிக்குச் செல்லும்; \"நிரந்தரமாக நீக்கு\" என்று நீங்கள் தேர்ந்தால் மட்டும் அப்படிச் செல்லாது.",
            "• Your files stay on this phone. The app sends none of them to the internet.\n• No ads, no account, no tracking.\n• Only when you switch on \"Wi-Fi transfer\" does the folder you choose become visible to a computer on your Wi-Fi.\n• What you delete goes to the recycle bin first, unless you choose \"Delete for good\".",
        ))
        Button(
            onClick = {
                if (Build.VERSION.SDK_INT >= 30) {
                    val opened = Device.accessIntents(context).any { intent ->
                        try { context.startActivity(intent); true } catch (e: Exception) { false }
                    }
                    if (!opened) refused = true
                } else {
                    legacy.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("grant"),
        ) { Text(tr("அனுமதிப் பக்கத்தைத் திற", "Open the permission page")) }
        if (Build.VERSION.SDK_INT >= 30) Text(
            tr("திறக்கும் பக்கத்தில் \"அனைத்துக் கோப்புகளையும் நிர்வகிக்க அனுமதி\" என்பதை இயக்கி, பின் திரும்பி வாருங்கள்.", "On the page that opens, switch on \"Allow access to manage all files\", then come back."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (refused) Text(
            tr("அனுமதி கிடைக்கவில்லை. போனின் அமைப்புகள் → செயலிகள் → Smart File Manager → அனுமதிகள் என்பதில் இயக்கலாம்.", "Permission was not given. You can switch it on in the phone's Settings → Apps → Smart File Manager → Permissions."),
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** Android 13 and later hide the progress notice unless the person allows notifications. Asked once. */
@Composable
private fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (!Hub.store.notificationsAsked && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            Hub.store.notificationsAsked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

fun jobPercent(job: Job): Float = when {
    job.totalBytes > 0 -> (job.doneBytes.toFloat() / job.totalBytes).coerceIn(0f, 1f)
    job.totalFiles > 0 -> (job.doneFiles.toFloat() / job.totalFiles).coerceIn(0f, 1f)
    else -> 0f
}

/** One line above the bottom edge while work is going on; a tap opens the list of tasks. */
@Composable
private fun TaskStrip() {
    ui.tick
    val job = Hub.engine.jobs.firstOrNull { !it.finished } ?: return
    val waiting = Hub.engine.jobs.count { !it.finished } - 1
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth().clickable { ui.push(Screen.Tasks) }.testTag("taskStrip")) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            val state = if (job.state == JobState.PAUSED) tr("இடைநிறுத்தம்", "Paused") else JobService.kindName(job.kind)
            Text(
                state + ": " + job.currentName.ifEmpty { job.title } + (if (waiting > 0) "  (+$waiting)" else ""),
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { jobPercent(job) }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * The line at the bottom of the screen. "Done" is green with a tick and stays six seconds; a
 * failure has the colour of an error; a plain word is grey and stays four. A tap removes it.
 */
@Composable
private fun MessageLine() {
    val message = ui.message ?: return
    val tone = ui.tone
    LaunchedEffect(message, tone) {
        delay(if (tone == Tone.INFO) 4000 else 6000)
        if (ui.message == message) ui.message = null
    }
    val back = when (tone) {
        Tone.DONE -> DoneGreen
        Tone.FAILED -> MaterialTheme.colorScheme.error
        Tone.INFO -> MaterialTheme.colorScheme.inverseSurface
    }
    val front = when (tone) {
        Tone.DONE -> OnDoneGreen
        Tone.FAILED -> MaterialTheme.colorScheme.onError
        Tone.INFO -> MaterialTheme.colorScheme.inverseOnSurface
    }
    Surface(color = back, modifier = Modifier.fillMaxWidth().clickable { ui.message = null }.semantics { liveRegion = LiveRegionMode.Polite }.testTag("message")) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (tone == Tone.DONE) {
                Icon(painterResource(R.drawable.ic_done), contentDescription = null, tint = front, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                if (tone == Tone.DONE) Text(tr("முடிந்தது", "Done"), color = front, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("messageDone"))
                if (tone == Tone.FAILED) Text(tr("நடக்கவில்லை", "This did not work"), color = front, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("messageFailed"))
                Text(message, color = front, modifier = Modifier.testTag("messageText"))
            }
        }
    }
}

/** "A file with this name is already there": the task waits here for the person's choice. */
@Composable
private fun ConflictDialog() {
    ui.tick
    val job = Hub.engine.jobs.firstOrNull { it.question != null } ?: return
    val question = job.question ?: return
    var all by remember(job.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { },
        title = { Text(tr("இதே பெயரில் ஏற்கனவே உள்ளது", "This name is already there")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(question.incoming.name, fontWeight = FontWeight.SemiBold)
                Text(tr("அங்கே உள்ளது: ", "Already there: ") + Names.size(question.existing.size) + " · " + dateText(question.existing.modified))
                Text(tr("வருவது: ", "Coming: ") + Names.size(question.incoming.size) + " · " + dateText(question.incoming.modified))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { all = !all }.testTag("forAll")) {
                    Checkbox(checked = all, onCheckedChange = { all = it })
                    Text(tr("மீதமுள்ள எல்லாவற்றுக்கும் இதையே செய்", "Do the same for all that follow"))
                }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth()) {
                TextButton(onClick = { job.answer(Choice.KEEP_BOTH, all) }, modifier = Modifier.testTag("keepBoth")) { Text(tr("இரண்டையும் வைத்திரு", "Keep both")) }
                TextButton(onClick = { job.answer(Choice.SKIP, all) }, modifier = Modifier.testTag("skip")) { Text(tr("தவிர்", "Skip")) }
                TextButton(onClick = { job.answer(Choice.OVERWRITE, all) }, modifier = Modifier.testTag("replace")) { Text(tr("மாற்றி எழுது", "Replace"), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { job.cancel() }, modifier = Modifier.testTag("stopTask")) { Text(tr("பணியை நிறுத்து", "Stop the task")) }
            }
        },
    )
}

/** Opens a website in the person's browser. The app itself downloads nothing. */
fun openLink(context: android.content.Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    true
} catch (e: Exception) { false }

@Composable
fun BackToPrevious() {
    BackHandler(enabled = ui.stack.size > 1) { ui.pop() }
}
