package com.universalrp.smartfiles

import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.smartfiles.core.ArchiveEntryInfo
import com.universalrp.smartfiles.core.ArchiveType
import com.universalrp.smartfiles.core.Archives
import com.universalrp.smartfiles.core.Fault
import com.universalrp.smartfiles.core.FaultException
import com.universalrp.smartfiles.core.Item
import com.universalrp.smartfiles.core.Names
import com.universalrp.smartfiles.core.WifiInvite
import com.universalrp.smartfiles.core.WifiServer
import com.universalrp.updates.AppLanguageState
import com.universalrp.updates.SisterApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Looks inside an archive without unpacking it, and unpacks all of it or only what is ticked. */
@Composable
fun ArchiveScreen(file: File) {
    val type = remember(file) { Archives.typeOf(file.name) }
    var entries by remember(file) { mutableStateOf<List<ArchiveEntryInfo>?>(null) }
    var fault by remember(file) { mutableStateOf<Fault?>(null) }
    var password by remember(file) { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var inner by remember(file) { mutableStateOf("") }
    var picked by remember(file) { mutableStateOf(setOf<String>()) }
    LaunchedEffect(file, password) {
        fault = null
        val result: Pair<List<ArchiveEntryInfo>?, Fault?> = withContext(Dispatchers.IO) {
            try { Pair(Archives.list(file, password?.toCharArray()), null) } catch (e: FaultException) { Pair(null, e.fault) } catch (e: Exception) { Pair(null, Fault.DAMAGED) }
        }
        entries = result.first
        fault = result.second
    }
    fun back() {
        when {
            picked.isNotEmpty() -> picked = emptySet()
            inner.isNotEmpty() -> inner = inner.substringBeforeLast('/', "")
            else -> ui.pop()
        }
    }
    BackHandler { back() }
    val all = entries
    // The archive lists every file with its whole path; this shows one folder of it at a time.
    val rows = remember(all, inner) {
        val prefix = if (inner.isEmpty()) "" else "$inner/"
        val map = LinkedHashMap<String, Item>()
        for (e in all.orEmpty()) {
            if (!e.path.startsWith(prefix) || e.path.length == prefix.length) continue
            val rest = e.path.substring(prefix.length)
            val name = rest.substringBefore('/')
            val direct = !rest.contains('/')
            val full = prefix + name
            if (direct) map[full] = Item(full, name, e.isDir, e.size, e.modified)
            else if (!map.containsKey(full)) map[full] = Item(full, name, true, 0, 0)
        }
        sortItems(map.values.toList(), SortKey.NAME, false)
    }
    Column(Modifier.fillMaxSize()) {
        Bar(file.name, onBack = { back() })
        Text(
            (if (inner.isEmpty()) tr("சுருக்கக் கோப்பின் உள்ளே", "Inside the archive") else inner.replace("/", " › ")) +
                (if (all != null) "  ·  " + tr("${all.count { !it.isDir }} கோப்புகள், ${Names.size(all.sumOf { it.size })}", "${all.count { !it.isDir }} files, ${Names.size(all.sumOf { it.size })}") else ""),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp).testTag("archiveInfo"),
        )
        HorizontalDivider()
        val problem = fault
        when {
            problem != null -> Column(Modifier.weight(1f).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(faultText(problem), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("archiveFault"))
                if ((problem == Fault.ENCRYPTED || problem == Fault.WRONG_PASSWORD) && type in listOf(ArchiveType.SEVEN_Z, ArchiveType.ZIP)) {
                    OutlinedTextField(
                        value = typed, onValueChange = { typed = it }, singleLine = true, label = { Text(tr("கடவுச்சொல்", "Password")) },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("archivePassword"),
                    )
                    Button(onClick = { password = typed }, enabled = typed.isNotEmpty(), modifier = Modifier.testTag("archiveUnlock")) { Text(tr("திற", "Open")) }
                }
            }
            all == null -> Text(tr("படிக்கிறது…", "Reading…"), modifier = Modifier.weight(1f).padding(24.dp))
            rows.isEmpty() -> Text(tr("காலி", "Empty"), modifier = Modifier.weight(1f).padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn(Modifier.weight(1f).testTag("archiveList")) {
                items(rows, key = { it.ref }) { item ->
                    val on = item.ref in picked
                    FileRow(
                        item, if (item.isDir) "" else Names.size(item.size) + (if (item.modified > 0) " · " + dateText(item.modified) else ""),
                        selected = on, selecting = picked.isNotEmpty(),
                        onClick = {
                            when {
                                picked.isNotEmpty() -> picked = if (on) picked - item.ref else picked + item.ref
                                item.isDir -> inner = item.ref
                                else -> picked = picked + item.ref
                            }
                        },
                        onLong = { picked = if (on) picked - item.ref else picked + item.ref },
                    )
                }
            }
        }
        if (all != null && problem == null) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("\"${Archives.stem(file.name)}\" என்ற புதிய கோப்புறையில், இந்தக் கோப்பின் அருகிலேயே வைக்கப்படும்.", "Goes into a new folder \"${Archives.stem(file.name)}\" next to this file."), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        val parent = file.parentFile
                        if (parent == null) ui.message = faultText(Fault.CANNOT_WRITE) else {
                            Hub.extract(file, parent, if (picked.isEmpty()) null else picked, password?.toCharArray())
                            picked = emptySet()
                            ui.pop()
                            ui.push(Screen.Tasks)
                        }
                    }, modifier = Modifier.testTag("extract")) {
                        Text(if (picked.isEmpty()) tr("அனைத்தையும் பிரித்தெடு", "Extract everything") else tr("தேர்ந்தவற்றைப் பிரித்தெடு (${picked.size})", "Extract what is ticked (${picked.size})"))
                    }
                }
            }
        }
    }
}

private fun eventText(event: WifiServer.Event): String = when (event.kind) {
    WifiServer.EventKind.SIGNED_IN -> tr("ஒரு கணினி இணைந்தது", "A computer signed in") + if (event.encrypted) " (https)" else ""
    WifiServer.EventKind.WRONG_CODE -> tr("தவறான குறியீடு உள்ளிடப்பட்டது", "A wrong code was entered")
    WifiServer.EventKind.LOCKED -> tr("பல தவறான குறியீடுகள்: பூட்டப்பட்டது", "Too many wrong codes: locked")
    WifiServer.EventKind.DOWNLOAD -> tr("கணினி பெற்றது: ", "The computer took: ") + event.name
    WifiServer.EventKind.UPLOAD -> tr("கணினி அனுப்பியது: ", "The computer sent: ") + event.name
    WifiServer.EventKind.NEW_FOLDER -> tr("புதிய கோப்புறை: ", "New folder: ") + event.name
    WifiServer.EventKind.RENAME -> tr("பெயர் மாற்றம்: ", "Renamed to: ") + event.name
    WifiServer.EventKind.DELETE -> tr("தொட்டிக்கு நகர்த்தப்பட்டது: ", "Moved to the bin: ") + event.name
} + "  (" + event.peer + ")"

/** The page for a computer on the same Wi-Fi: what it is, what it risks, and the switch. */
@Composable
fun WifiScreen() {
    BackToPrevious()
    ui.tick
    val server = Hub.wifi
    val here = ui.current?.path?.takeIf { File(it).isDirectory }
    val primary = Hub.volumes.firstOrNull { it.primary }?.root?.path
    var folder by remember { mutableStateOf(Hub.wifiFolder?.path ?: Media.downloads().path) }
    var upload by remember { mutableStateOf(Hub.store.wifiUpload) }
    var change by remember { mutableStateOf(Hub.store.wifiChange) }
    var failed by remember { mutableStateOf(false) }
    var noSender by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // While the address is on show the screen stays on: a phone that goes to sleep may stop answering.
    val window = LocalActivity.current?.window
    DisposableEffect(server != null) {
        if (server != null) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    Column(Modifier.fillMaxSize()) {
        Bar(tr("வைஃபை பரிமாற்றம்", "Wi-Fi transfer"), onBack = { ui.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (server == null) {
                Note(tr(
                    "அதே வைஃபையில் (அல்லது இந்தப் போனின் ஹாட்ஸ்பாட்டில்) உள்ள கணினி, டிவி அல்லது வேறொரு போனின் உலாவியில் ஒரு முகவரியைத் திறந்து, கம்பி இல்லாமல் கோப்புகளை எடுக்கலாம், அனுப்பலாம். அங்கே எதையும் நிறுவ வேண்டாம்.",
                    "Open an address in the browser of a computer, a TV or another phone on the same Wi-Fi (or on this phone's hotspot) and take or send files without a cable. Nothing has to be installed there.",
                ))
                Text(tr("கணினிக்குத் தெரியும் கோப்புறை", "The folder the computer will see"), fontWeight = FontWeight.SemiBold)
                Text(folder, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("wifiFolder"))
                Wrap {
                    Pill(tr("பதிவிறக்கங்கள்", "Downloads"), folder == Media.downloads().path, "wifiDownloads") { folder = Media.downloads().path }
                    if (here != null) Pill(tr("திறந்துள்ள கோப்புறை", "The open folder"), folder == here, "wifiHere") { folder = here }
                    if (primary != null) Pill(tr("உள் சேமிப்பு முழுவதும்", "All internal storage"), folder == primary, "wifiAll") { folder = primary }
                }
                SettingRow(tr("கணினி போனுக்குக் கோப்பு அனுப்பலாம்", "The computer may send files to the phone"), tr("இருக்கும் கோப்பை ஒருபோதும் மாற்றி எழுதாது", "Never replaces a file that is there"), upload, "wifiUpload") { upload = it; Hub.store.wifiUpload = it }
                SettingRow(tr("கணினி பெயர் மாற்றலாம், நீக்கலாம்", "The computer may rename and delete"), tr("நீக்கியவை போனின் மறுசுழற்சித் தொட்டிக்குச் செல்லும்", "What it deletes goes to the phone's recycle bin"), change, "wifiChange") { change = it; Hub.store.wifiChange = it }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                    Text(tr(
                        "கவனிக்க: காட்டப்படும் முகவரி மறையாக்கம் செய்யப்படாதது (HTTP). அதே வைஃபையில் உள்ள ஒருவர் போக்குவரத்தைப் பதிவு செய்தால், அனுப்பப்படும் கோப்புகளைப் படிக்க முடியும். தானாகவே https பயன்படுத்தும் உலாவிக்குப் போன் தன் சொந்தச் சான்றிதழுடன் பதில் தரும்; அது ஒட்டுக்கேட்பவரைத் தடுக்கும், ஆனால் அது உண்மையில் இந்தப் போன்தான் என்று உலாவியால் சரிபார்க்க முடியாது; அதனால் முதலில் எச்சரிக்கும். எப்படியிருந்தாலும், உங்கள் வீட்டு வைஃபை அல்லது போனின் சொந்த ஹாட்ஸ்பாட் போன்ற நீங்கள் நம்பும் வலையில் மட்டும் பயன்படுத்துங்கள்; பொது வைஃபையில் வேண்டாம். முடிந்ததும் அணையுங்கள்.",
                        "Please note: the address shown is not encrypted (HTTP). Someone on the same Wi-Fi who records the traffic can read the files that are sent. A browser that uses https by itself is answered with the phone's own certificate; that keeps a listener out, but the browser cannot check that it is really this phone, so it warns first. Either way, use it only on a network you trust, such as your home Wi-Fi or the phone's own hotspot, not on public Wi-Fi. Switch it off when you have finished.",
                    ), modifier = Modifier.padding(12.dp).testTag("wifiWarning"), style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = {
                    failed = !Hub.startWifi(File(folder), Build.MODEL ?: "Android")
                }, modifier = Modifier.fillMaxWidth().testTag("wifiStart")) { Text(tr("பரிமாற்றத்தை இயக்கு", "Switch the transfer on")) }
                if (failed) Text(tr("போன் எந்த வைஃபை வலையிலும் இல்லை. வைஃபையை இணைக்கவும், அல்லது போனின் ஹாட்ஸ்பாட்டை இயக்கி கணினியை அதில் இணைக்கவும்.", "The phone is on no Wi-Fi network. Connect to Wi-Fi, or switch on the phone's hotspot and connect the computer to it."), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("wifiFailed"))
                // Owner's question, 15 December 2026: "If no wifi how to transfer files other way?"
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("wifiOtherWays")) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("வைஃபை ரவுட்டர் இல்லையா? வேறு வழிகள்", "No Wi-Fi router? Other ways"), fontWeight = FontWeight.SemiBold)
                        Text(tr(
                            "1. இந்தப் போனின் ஹாட்ஸ்பாட் (ரவுட்டரும் இணையமும் தேவையில்லை): ஹாட்ஸ்பாட்டை இயக்கி, மற்ற கருவியை வைஃபையில் இணைப்பது போல அதில் இணைக்கவும்; பிறகு இங்கே \"பரிமாற்றத்தை இயக்கு\" அழுத்தவும். இந்தப் பக்கம் காட்டும் முகவரியை மற்ற கருவியின் உலாவியில் தட்டச்சு செய்யவும். செய்தியில் வரும் இணைப்பு, அந்தக் கருவிக்கு இணையம் இருந்தால் மட்டுமே (இந்தப் போனின் மொபைல் டேட்டா இயக்கத்தில் இருந்தால்) வேலை செய்யும்.",
                            "1. This phone's hotspot (no router and no internet needed): switch the hotspot on, join the other device to it the way it joins a Wi-Fi, then press \"Switch the transfer on\" here. Type the address this page shows into the browser of the other device. The link in the message works only when that device has internet (when this phone's mobile data is on).",
                        ), style = MaterialTheme.typography.bodyMedium)
                        Text(tr(
                            "2. மற்ற போனின் ஹாட்ஸ்பாட்டும் அதே போல் வேலை செய்யும்: இந்தப் போனை அதில் இணைத்து, பரிமாற்றத்தை இயக்கவும்.",
                            "2. The other phone's hotspot works the same way: join this phone to it and switch the transfer on.",
                        ), style = MaterialTheme.typography.bodyMedium)
                        Text(tr(
                            "3. பொதுவான வலை எதுவும் இல்லை, அல்லது மற்றவர் தொலைவில் உள்ளார்: கோப்புறையில் கோப்புகளைத் தேர்ந்தெடுத்து \"பகிர்\" அழுத்தவும். அருகில் உள்ள கருவிக்கு Bluetooth அல்லது Quick Share; தொலைவில் உள்ளவருக்கு WhatsApp, மின்னஞ்சல் அல்லது Drive. இணையம் வழியாக அனுப்பும்போது கோப்புகள் நீங்கள் தேர்ந்த அந்தச் சேவை வழியாகச் செல்லும்; இந்தச் செயலிக்குச் சொந்த சர்வர் இல்லை, அது தானாக எதையும் எங்கும் அனுப்பாது.",
                            "3. No network in common, or the other person is far away: tick the files in a folder and press \"Share\". Bluetooth or Quick Share for a device beside you; WhatsApp, e-mail or Drive for someone far away. Over the internet the files pass through the service you choose; this app has no server of its own and sends nothing anywhere by itself.",
                        ), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = {
                            if (!Opening.hotspotSettings(context)) ui.message = tr("இந்தக் கருவியில் ஹாட்ஸ்பாட் அமைப்புப் பக்கம் இல்லை", "This device has no page for the hotspot")
                        }, modifier = Modifier.testTag("wifiHotspot")) { Text(tr("ஹாட்ஸ்பாட் அமைப்புகளைத் திற", "Open the hotspot settings")) }
                    }
                }
            } else {
                Text(tr("கணினி, டிவி அல்லது மற்ற போனின் உலாவியில் இந்த முகவரியைத் திறக்கவும்:", "Open this address in the browser of the computer, TV or other phone:"))
                Text(server.url, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("wifiUrl"))
                Text(tr("அது கேட்கும்போது இந்தக் குறியீட்டை உள்ளிடவும்:", "When it asks, enter this code:"))
                Text(server.code.chunked(3).joinToString(" "), fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.testTag("wifiCode"))
                // The address by message (owner's request, 15 December 2026): the other person presses it instead of typing it.
                // 0.7: the message carries a link of the official website that goes on to this address, because
                // WhatsApp made a link of the number only and left the port out (owner's test of 0.6).
                Wrap {
                    OutlinedButton(onClick = { noSender = !Opening.shareText(context, WifiInvite.text(SisterApps.OFFICIAL_WEBSITE_URL, server.url, null, isTamil)) }, modifier = Modifier.padding(end = 10.dp).testTag("wifiShare")) { Text(tr("முகவரியைப் பகிர்", "Share the address")) }
                    OutlinedButton(onClick = { noSender = !Opening.shareText(context, WifiInvite.text(SisterApps.OFFICIAL_WEBSITE_URL, server.url, server.code, isTamil)) }, modifier = Modifier.testTag("wifiShareCode")) { Text(tr("முகவரியும் குறியீடும்", "Address and code")) }
                }
                Note(tr(
                    "முகவரியை SMS, WhatsApp அல்லது வேறு செயலி வழியாக அனுப்பலாம்; பெறுபவர் செய்தியின் முதல் வரியில் உள்ள இணைப்பை அழுத்தினால் போதும். அந்த இணைப்பு அதிகாரப்பூர்வ இணையதளத்தின் ஒரு பக்கம்; அது உலாவியை இந்த முகவரிக்குக் கொண்டு செல்லும், அதற்கு அந்தக் கருவியில் இணையம் தேவை. பரிமாற்றம் இயங்கும் வரை, முகவரியும் குறியீடும் உள்ளவர் பகிரப்பட்ட கோப்புறையைப் பார்க்கலாம்; குறியீட்டை அதைப் பார்க்கலாம் என்பவருக்கு மட்டும் அனுப்புங்கள்.",
                    "Send the address by SMS, WhatsApp or any other app; the other person only has to press the link in the first line of the message. That link is a page of the official website that takes the browser on to this address, so that device needs internet for it. While the transfer is on, whoever has the address and the code can see the shared folder, so send the code only to someone who may.",
                ))
                if (noSender) Text(tr("செய்தி அனுப்பக்கூடிய செயலி எதுவும் இந்தச் சாதனத்தில் இல்லை.", "No app on this device can send a message."), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("wifiNoSender"))
                if (server.locked) Text(tr("பல தவறான குறியீடுகள் வந்ததால் பூட்டப்பட்டது. தொடர \"புதிய குறியீடு\" அழுத்தவும்.", "Locked after too many wrong codes. Press \"New code\" to go on."), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("wifiLocked"))
                // Where a failed try stopped: did the other device reach the phone at all?
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (server.contacts == 0) tr("இதுவரை வேறு எந்தக் கருவியும் இந்தக் கருவியை அடையவில்லை.", "No other device has reached this one yet.")
                            else tr("கடைசியாக இங்கே வந்தடைந்த கருவி: ${server.lastPeer} (${timeText(server.lastContact)})", "Last device that reached this one: ${server.lastPeer} (${timeText(server.lastContact)})"),
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("wifiContact"),
                        )
                        if (server.httpsWaiting && server.encryptedOffered) Text(tr(
                            "அங்குள்ள உலாவி மறையாக்கப்பட்ட வடிவைப் (https) பயன்படுத்துகிறது; சான்றிதழ் பற்றிய எச்சரிக்கையில் நின்றுள்ளது. அந்த எச்சரிக்கை எதிர்பார்த்ததே: சான்றிதழ் இந்தப் போனின் சொந்தமானது; வெளியே யாரும் அதை உறுதிப்படுத்தவில்லை. அந்தக் கருவியில் \"Advanced\" (அல்லது \"Details\") தேர்ந்து, பின் \"Continue\" அல்லது \"Proceed\" தேர்ந்தால் பக்கம் திறக்கும். அல்லது முகவரியை மேலே காட்டியபடி, http என்று தொடங்கி (s இல்லாமல்), தட்டச்சு செய்யவும்.",
                            "The browser there is using the encrypted form (https) and has stopped at a warning about the certificate. That warning is expected: the certificate is this phone's own, and nobody outside has confirmed it. On that device choose \"Advanced\" (or \"Details\") and then \"Continue\" or \"Proceed\"; the page then opens. Or type the address as shown above, beginning with http, without an s.",
                        ), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("wifiHttpsWaiting"))
                        else if (server.httpsWaiting) Text(tr(
                            "ஒரு உலாவி மறையாக்கப்பட்ட வடிவில் (https) முயன்றது; இந்தப் போனால் அதற்குப் பதில் தர முடியவில்லை. முகவரியை மேலே காட்டியபடியே தட்டச்சு செய்யவும்: அது http என்று தொடங்கும், s இல்லாமல்.",
                            "A browser tried the encrypted form (https), which this phone could not answer. Type the address exactly as shown above: it begins with http, without an s.",
                        ), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("wifiHttpsWaiting"))
                        else if (server.contacts > 0 && server.lastEncrypted) Text(tr(
                            "அந்தக் கருவி மறையாக்கப்பட்ட வடிவைப் (https) பயன்படுத்துகிறது.",
                            "That device is using the encrypted form (https).",
                        ), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("wifiHttpsUsed"))
                        if (server.httpsTried && server.encryptedOffered) {
                            Text(tr(
                                "போனின் சான்றிதழ் (SHA-256); உலாவி காட்டுவதுடன் ஒப்பிட விரும்பினால்:",
                                "The phone's certificate (SHA-256), if you want to compare it with what the browser shows:",
                            ), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(server.fingerprint, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("wifiPrint"))
                        }
                        if (server.refused > 0) Text(tr(
                            "${server.lastRefused} இலிருந்து வந்த இணைப்பு மறுக்கப்பட்டது: அது இந்த உள்ளூர் வலையில் இல்லை.",
                            "A connection from ${server.lastRefused} was refused: it is not on this local network.",
                        ), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        if (server.contacts == 0) Text(tr(
                            "மற்ற கருவியில் பக்கம் திறக்கவில்லை என்றால்:\n• இரண்டும் ஒரே வைஃபையில் இருக்க வேண்டும்.\n• முகவரியை அப்படியே, எல்லா எண்களும் புள்ளிகளும் சேர்த்து, தட்டச்சு செய்யவும். உலாவி தானாகவே அதை https ஆக மாற்றினால், முதலில் சான்றிதழ் பற்றிய எச்சரிக்கை வரும்: \"Advanced\" தேர்ந்து, பின் \"Continue\" தேர்ந்தெடுக்கவும்.\n• இந்தப் பக்கத்தை இங்கே திறந்தே வைத்திருங்கள்; அதுவரை திரை அணையாது.\n• சில ரவுட்டர்கள் கருவிகளை ஒன்றுக்கொன்று பிரித்து வைக்கும் (\"AP isolation\", விருந்தினர் வைஃபை).\n• தன் சொந்த சேவையகம் வழியாகப் பக்கங்களை ஏற்றும் உலாவி (எ.கா. Puffin) வீட்டு முகவரியைத் திறக்காது; வேறு உலாவியைப் பயன்படுத்தவும்.",
                            "If the page does not open on the other device:\n• Both must be on the same Wi-Fi.\n• Type the address exactly, every number and dot. If the browser turns it into https by itself, it shows a warning about the certificate first: choose \"Advanced\" and then \"Continue\".\n• Keep this page open here; the screen stays on while it is.\n• Some routers keep devices apart (\"AP isolation\", guest Wi-Fi).\n• A browser that loads pages through its own servers (for example Puffin) cannot open a home address; use another browser.",
                        ), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Note(tr("பகிரப்படும் கோப்புறை: ", "Shared folder: ") + (Hub.wifiFolder?.path ?: ""))
                Note(tr("இணைந்துள்ள கருவிகள்: ${server.signedIn}. யாரும் பயன்படுத்தாமல் 30 நிமிடம் ஆனால் தானாக அணையும்.", "Devices signed in: ${server.signedIn}. It switches itself off after 30 minutes without use."))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { Hub.stopWifi() }, modifier = Modifier.testTag("wifiStop")) { Text(tr("அணை", "Switch off")) }
                    OutlinedButton(onClick = { server.renewCode(); ui.tick++ }, modifier = Modifier.testTag("wifiNewCode")) { Text(tr("புதிய குறியீடு", "New code")) }
                }
                Note(tr("\"புதிய குறியீடு\" இணைந்துள்ள எல்லாக் கணினிகளையும் வெளியேற்றும்.", "\"New code\" signs every computer out."))
                val events = Hub.wifiEvents.toList().takeLast(15).asReversed()
                if (events.isNotEmpty()) {
                    Text(tr("நடந்தவை", "What happened"), fontWeight = FontWeight.SemiBold)
                    for (event in events) Text(dateText(event.at) + "  " + eventText(event), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

fun themeName(choice: ThemeChoice): String = when (choice) {
    ThemeChoice.DAY_NIGHT -> tr("பகல் வெள்ளை, இரவு இருள்", "Day white, night dark")
    ThemeChoice.PHONE -> tr("போனைப் பின்பற்று", "Follow the phone")
    ThemeChoice.LIGHT -> tr("எப்போதும் வெள்ளை", "Always white")
    ThemeChoice.DARK -> tr("எப்போதும் இருள்", "Always dark")
}

fun timeText(time: Long): String = if (time <= 0) "" else DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(time))

@Composable
fun SettingsScreen() {
    BackToPrevious()
    val context = LocalContext.current
    var days by remember { mutableStateOf(Hub.store.binDays) }
    Column(Modifier.fillMaxSize()) {
        Bar(tr("அமைப்புகள்", "Settings"), onBack = { ui.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            (context as? LockedActivity)?.LockSetting()
            Text(tr("மொழி", "Language"), fontWeight = FontWeight.SemiBold)
            Wrap {
                Pill("தமிழ்", isTamil, "langTamil") { if (!isTamil) AppLanguageState.toggle(context) }
                Pill("English", !isTamil, "langEnglish") { if (isTamil) AppLanguageState.toggle(context) }
            }
            Gap()
            Text(tr("நிறம்", "Colours"), fontWeight = FontWeight.SemiBold)
            Wrap {
                for (choice in ThemeChoice.values()) {
                    Pill(themeName(choice), ui.theme == choice, "theme:" + choice.name) {
                        ui.theme = choice
                        Hub.store.theme = choice
                    }
                }
            }
            Note(when (ui.theme) {
                ThemeChoice.DAY_NIGHT -> tr("பகலில் வெள்ளைப் பின்னணி; மாலை 7 மணி முதல் காலை 6 மணி வரை தானாக இருண்ட பின்னணி.", "A white page by day; dark by itself from 7 in the evening to 6 in the morning.")
                ThemeChoice.PHONE -> tr("போனின் சொந்த இருள் முறை அமைப்பைப் பின்பற்றும்.", "Follows the phone's own dark mode setting.")
                ThemeChoice.LIGHT -> tr("எப்போதும் வெள்ளைப் பின்னணி.", "Always a white page.")
                ThemeChoice.DARK -> tr("எப்போதும் இருண்ட பின்னணி.", "Always a dark page.")
            }, "themeNote")
            Gap()
            SettingRow(tr("மறைந்த கோப்புகளைக் காட்டு", "Show hidden files"), tr("புள்ளியில் தொடங்கும் பெயர்கள்", "Names that begin with a dot"), ui.showHidden, "settingHidden") {
                ui.showHidden = it
                Hub.store.showHidden = it
            }
            Gap()
            var builtIn by remember { mutableStateOf(Hub.store.builtInViewers) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(tr("உள்ளமைந்த கோப்புப் பார்வை", "Built-in viewers"), Modifier.weight(1f))
                androidx.compose.material3.Switch(builtIn, {
                    Hub.store.builtInViewers = it
                    builtIn = it
                }, Modifier.testTag("builtInViewers"))
            }
            Note(tr("அணைத்தால் PDF, ஆவணங்கள், படங்கள், ஒலி, வீடியோ ஆகியவை மற்ற செயலிகளில் திறக்கும்.",
                "Turn off to open PDFs, documents, text, images, audio and video in installed apps."))
            val usage = remember(ui.resumes) { usageAllowed(context) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(tr("பயன்பாட்டு அணுகல்", "Usage Access"), Modifier.weight(1f))
                androidx.compose.material3.Switch(usage, {
                    val action = android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS
                    val direct = android.content.Intent(action, android.net.Uri.parse("package:${context.packageName}"))
                    if (runCatching { context.startActivity(direct) }.isFailure &&
                        runCatching { context.startActivity(android.content.Intent(action)) }.isFailure) {
                        ui.failed(tr("அமைப்புகள் கிடைக்கவில்லை", "Settings unavailable"))
                    }
                }, Modifier.testTag("usageAccess"))
            }
            Note(tr("முதல் 10 செயலிகளின் தரவு அளவைப் பார்க்க Android அமைப்புகளில் அனுமதியை மாற்றவும்.",
                "Change this in Android Settings to include app data and cache in Top 10. Optional."))
            Gap()
            Text(tr("மறுசுழற்சித் தொட்டியில் வைத்திருக்கும் காலம்", "How long the recycle bin keeps things"), fontWeight = FontWeight.SemiBold)
            Wrap {
                for (option in listOf(7, 15, 30, 0)) {
                    Pill(if (option == 0) tr("நானே காலி செய்யும் வரை", "Until I empty it") else tr("$option நாள்", "$option days"), days == option, "settingBin:$option") {
                        days = option
                        Hub.store.binDays = option
                    }
                }
            }
            Gap()
            Text(tr("மற்ற செயலிகளுக்குக் கோப்புத் தேர்வு", "Choosing files for other apps"), fontWeight = FontWeight.SemiBold)
            Note(if (ui.picker) tr(
                "இந்தச் சாதனத்தில் \"ஆவணத்தைத் திற\" என்பதற்குப் பதில் சொல்லும் வேறு செயலி இல்லை. அதனால், இசை இயக்கி போன்ற ஒரு செயலி கோப்புகளைக் கேட்கும்போது இந்தச் செயலியின் தேர்வுப் பக்கம் திறக்கும். நீங்கள் தேர்ந்தெடுக்கும் கோப்புகளை மட்டும் அந்தச் செயலி படிக்க முடியும்.",
                "No other app on this device answers \"open a document\". So when an app such as a music player asks for files, this app's chooser opens. That app can read only the files you choose.",
            ) else tr(
                "இந்தச் சாதனத்தில் \"ஆவணத்தைத் திற\" என்பதற்கு ஆண்ட்ராய்டின் சொந்தக் கோப்புச் செயலி பதில் சொல்கிறது; இந்தச் செயலி அதில் தலையிடாது. ஒரு செயலி \"கோப்பை இணை\" எனக் கேட்கும்போது மட்டும் இதைத் தேர்வுகளில் காணலாம்.",
                "On this device Android's own Files app answers \"open a document\", and this app stays out of it. It appears as a choice only when an app asks to attach a file.",
            ), "pickerNote")
            Gap()
            HorizontalDivider()
            TextButton(onClick = { ui.push(Screen.Guide) }, modifier = Modifier.testTag("settingsGuide")) { Text(tr("பயன்பாட்டு வழிகாட்டி", "How to use")) }
            TextButton(onClick = { ui.push(Screen.About) }, modifier = Modifier.testTag("settingsAbout")) { Text(tr("இந்தச் செயலி பற்றி", "About")) }
        }
    }
}

@Composable
fun AboutScreen() {
    BackToPrevious()
    val context = LocalContext.current
    val version = remember {
        try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (e: Exception) { "" }
    }
    var licences by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Bar(tr("இந்தச் செயலி பற்றி", "About"), onBack = { ui.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("ஸ்மார்ட் கோப்பு மேலாளர்", "Smart File Manager"), style = MaterialTheme.typography.headlineSmall)
            Text(tr("பதிப்பு $version", "Version $version"), modifier = Modifier.testTag("aboutVersion"))
            Text(tr("RP Ideas · Ramesh prathap .R · universalrp2003@gmail.com", "RP Ideas · Ramesh prathap .R · universalrp2003@gmail.com"))
            Text(tr("மென்பொருள் உதவி: Arena.ai Agent Mode.", "Software assistance: Arena.ai Agent Mode."))
            Text(tr("இலவசம், திறந்த மூலம். விளம்பரம் இல்லை, கணக்கு இல்லை, கண்காணிப்பு இல்லை.", "Free and open source. No ads, no account, no tracking."))
            Text(tr(
                "பயோமெட்ரிக் பூட்டு இயக்கியிருந்தால், இச்செயலியின் திரைகள் திரைப்படங்களிலிருந்தும் சமீபத்திய செயலிகள் முன்னோட்டத்திலிருந்தும் பாதுகாக்கப்படும். காப்பகத்தைப் பிரித்தெடுக்கும்போது சேமிப்பு நிரம்புவதற்கு முன் பாதுகாப்பாக நிறுத்தப்படும்.",
                "When the biometric lock is on, this app's screens are protected from screenshots and Recent Apps previews. Archive extraction also stops safely before storage fills up.",
            ))
            TextButton(onClick = { ui.push(Screen.Guide) }, modifier = Modifier.testTag("openGuide")) { Text(tr("பயன்பாட்டு வழிகாட்டி", "How to use")) }

            Text(tr("இந்தச் செயலி கேட்கும் அனுமதிகள்", "The permissions this app asks for"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(tr(
                "• அனைத்துக் கோப்புகளுக்கும் அணுகல்: கோப்புறைகளைக் காட்டவும், நகலெடுக்க, நகர்த்த, நீக்கவும். கோப்புகள் போனை விட்டு வெளியேறாது.\n• இணையம் (வலை அணுகல்): வைஃபை பரிமாற்றப் பக்கத்தை உங்கள் உள்ளூர் வலையில் வழங்கவும், செயலி இணையதளத்தில் வெளியிடப்பட்ட பின், நாளுக்கு ஒரு முறை புதிய பதிப்பு உள்ளதா என அதிகாரப்பூர்வ இணையதளத்தில் பார்க்கவும் மட்டும்.\n• அறிவிப்புகள், பின்னணிச் சேவை: நீண்ட நகலெடுப்பு நடக்கும்போதும் வைஃபை பரிமாற்றம் இயங்கும்போதும் அதைக் காட்ட.\n• போனை விழித்திருக்க வைத்தல்: திரை அணைந்தாலும் நீண்ட நகலெடுப்பும் வைஃபை பரிமாற்றமும் நிற்காமல் இருக்க. அத்தகைய வேலை நடக்கும்போது மட்டுமே இது பயன்படும்.\n• செயலிகளை நிறுவக் கேட்கும் அனுமதி கேட்கப்படவில்லை. ஆண்ட்ராய்டின் நிறுவியை இந்தச் செயலியால் திறக்க முடியாது; செயலிக் கோப்பை (APK) வேறொரு செயலியிடம் கொடுக்க மட்டும் முடியும்.",
                "• All files access: to show folders and to copy, move and delete. The files do not leave the phone.\n• Internet (network access): only to serve the Wi-Fi transfer page on your local network, and, once the app has been published on the website, to look there once a day for a newer version.\n• Notifications and a background service: to show a long copy, or the Wi-Fi transfer, while it runs.\n• Keeping the phone awake: so that a long copy and the Wi-Fi transfer do not stop when the screen goes off. It is used only while such work runs.\n• The permission to ask for the installation of apps is not requested. This app cannot open Android's installer; it can hand an app file (APK) to another app.",
            ), modifier = Modifier.testTag("aboutPermissions"))
            Text(tr(
                "புதிய பதிப்பு இருந்தால், செயலி உங்களை அதிகாரப்பூர்வ இணையதளத்திற்கு அனுப்பும்; தானாக எதையும் பதிவிறக்காது, நிறுவாது.",
                "When there is a newer version the app sends you to the official website; it downloads and installs nothing itself.",
            ))

            Text(tr("இணைப்புகள்", "Links"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            // The owner's choice for this app (15 December 2026): the store, the website and the
            // source; not the DailyVault download and not the old mirror.
            for ((label, url) in SisterApps.projectLinks().filter { "DailyVault" !in it.first && "Legacy Mirror" !in it.first }) {
                TextButton(onClick = { if (!openLink(context, url)) ui.message = tr("உலாவியைத் திறக்க முடியவில்லை", "Could not open the browser") }) { Text(label) }
            }
            TextButton(onClick = { licences = true }, modifier = Modifier.testTag("openLicences")) { Text(tr("திறந்த மூல உரிமங்கள்", "Open-source licences")) }
        }
    }
    if (licences) AlertDialog(
        onDismissRequest = { licences = false },
        title = { Text(tr("திறந்த மூல உரிமங்கள்", "Open-source licences")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Apache Commons Compress, Commons IO, Commons Codec, Commons Lang\nCopyright The Apache Software Foundation. Apache License 2.0.\nThis product includes software developed at The Apache Software Foundation (https://www.apache.org/).")
                Text("Zip4j and PdfBox-Android — Apache License 2.0. Bouncy Castle — MIT licence.")
                Text("XZ for Java\nLasse Collin, Igor Pavlov and others. BSD Zero Clause License.")
                Text("AndroidX, Jetpack Compose, Kotlin\nThe Android Open Source Project and JetBrains. Apache License 2.0.")
                Text(tr("உரிமங்களின் முழு உரை ஒவ்வொரு நூலகத்தின் மூலக் களஞ்சியத்திலும் உள்ளது.", "The full text of each licence is in the source repository of its library."))
            }
        },
        confirmButton = { TextButton(onClick = { licences = false }) { Text(tr("மூடு", "Close")) } },
    )
}
