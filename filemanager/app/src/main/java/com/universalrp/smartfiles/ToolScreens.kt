package com.universalrp.smartfiles

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import com.universalrp.smartfiles.core.WifiServer
import com.universalrp.updates.AppLanguageState
import com.universalrp.updates.SisterApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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
                if ((problem == Fault.ENCRYPTED || problem == Fault.WRONG_PASSWORD) && type == ArchiveType.SEVEN_Z) {
                    OutlinedTextField(
                        value = typed, onValueChange = { typed = it }, singleLine = true, label = { Text(tr("கடவுச்சொல்", "Password")) },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("archivePassword"),
                    )
                    Button(onClick = { password = typed }, enabled = typed.isNotEmpty(), modifier = Modifier.testTag("archiveUnlock")) { Text(tr("திற", "Open")) }
                } else if (problem == Fault.ENCRYPTED) {
                    Note(tr("கடவுச்சொல்லால் பூட்டிய ZIP கோப்புகளை இந்தப் பதிப்பு திறக்காது.", "This version does not open ZIP files that are locked with a password."))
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
            val locked = all.any { it.encrypted } && type == ArchiveType.ZIP
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (locked) Text(tr("இதில் கடவுச்சொல்லால் பூட்டிய கோப்புகள் உள்ளன; அவற்றை இந்தப் பதிப்பு பிரித்தெடுக்காது.", "Some files in it are locked with a password; this version does not extract those."), style = MaterialTheme.typography.bodySmall)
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
    WifiServer.EventKind.SIGNED_IN -> tr("ஒரு கணினி இணைந்தது", "A computer signed in")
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
    Column(Modifier.fillMaxSize()) {
        Bar(tr("வைஃபை பரிமாற்றம்", "Wi-Fi transfer"), onBack = { ui.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (server == null) {
                Note(tr(
                    "அதே வைஃபையில் உள்ள கணினியின் உலாவியில் ஒரு முகவரியைத் திறந்து, கம்பி இல்லாமல் கோப்புகளை எடுக்கலாம், அனுப்பலாம். கணினியில் எதையும் நிறுவ வேண்டாம்.",
                    "Open an address in the browser of a computer on the same Wi-Fi and take or send files without a cable. Nothing has to be installed on the computer.",
                ))
                Text(tr("கணினிக்குத் தெரியும் கோப்புறை", "The folder the computer will see"), fontWeight = FontWeight.SemiBold)
                Text(folder, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("wifiFolder"))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    Pill(tr("பதிவிறக்கங்கள்", "Downloads"), folder == Media.downloads().path, "wifiDownloads") { folder = Media.downloads().path }
                    if (here != null) Pill(tr("திறந்துள்ள கோப்புறை", "The open folder"), folder == here, "wifiHere") { folder = here }
                    if (primary != null) Pill(tr("உள் சேமிப்பு முழுவதும்", "All internal storage"), folder == primary, "wifiAll") { folder = primary }
                }
                SettingRow(tr("கணினி போனுக்குக் கோப்பு அனுப்பலாம்", "The computer may send files to the phone"), tr("இருக்கும் கோப்பை ஒருபோதும் மாற்றி எழுதாது", "Never replaces a file that is there"), upload, "wifiUpload") { upload = it; Hub.store.wifiUpload = it }
                SettingRow(tr("கணினி பெயர் மாற்றலாம், நீக்கலாம்", "The computer may rename and delete"), tr("நீக்கியவை போனின் மறுசுழற்சித் தொட்டிக்குச் செல்லும்", "What it deletes goes to the phone's recycle bin"), change, "wifiChange") { change = it; Hub.store.wifiChange = it }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                    Text(tr(
                        "கவனிக்க: இந்த இணைப்பு மறையாக்கம் செய்யப்படாதது (HTTP). அதே வைஃபையில் உள்ள ஒருவர் போக்குவரத்தைப் பதிவு செய்தால், அனுப்பப்படும் கோப்புகளைப் படிக்க முடியும். உங்கள் வீட்டு வைஃபை அல்லது போனின் சொந்த ஹாட்ஸ்பாட் போன்ற நீங்கள் நம்பும் வலையில் மட்டும் பயன்படுத்துங்கள்; பொது வைஃபையில் வேண்டாம். முடிந்ததும் அணையுங்கள்.",
                        "Please note: this connection is not encrypted (HTTP). Someone on the same Wi-Fi who records the traffic can read the files that are sent. Use it only on a network you trust, such as your home Wi-Fi or the phone's own hotspot, not on public Wi-Fi. Switch it off when you have finished.",
                    ), modifier = Modifier.padding(12.dp).testTag("wifiWarning"), style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = {
                    failed = !Hub.startWifi(File(folder), Build.MODEL ?: "Android")
                }, modifier = Modifier.fillMaxWidth().testTag("wifiStart")) { Text(tr("பரிமாற்றத்தை இயக்கு", "Switch the transfer on")) }
                if (failed) Text(tr("போன் எந்த வைஃபை வலையிலும் இல்லை. வைஃபையை இணைக்கவும், அல்லது போனின் ஹாட்ஸ்பாட்டை இயக்கி கணினியை அதில் இணைக்கவும்.", "The phone is on no Wi-Fi network. Connect to Wi-Fi, or switch on the phone's hotspot and connect the computer to it."), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("wifiFailed"))
            } else {
                Text(tr("கணினியின் உலாவியில் இந்த முகவரியைத் திறக்கவும்:", "Open this address in the computer's browser:"))
                Text(server.url, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("wifiUrl"))
                Text(tr("அது கேட்கும்போது இந்தக் குறியீட்டை உள்ளிடவும்:", "When it asks, enter this code:"))
                Text(server.code.chunked(3).joinToString(" "), fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.testTag("wifiCode"))
                if (server.locked) Text(tr("பல தவறான குறியீடுகள் வந்ததால் பூட்டப்பட்டது. தொடர \"புதிய குறியீடு\" அழுத்தவும்.", "Locked after too many wrong codes. Press \"New code\" to go on."), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("wifiLocked"))
                Note(tr("பகிரப்படும் கோப்புறை: ", "Shared folder: ") + (Hub.wifiFolder?.path ?: ""))
                Note(tr("இணைந்துள்ள கணினிகள்: ${server.signedIn}. யாரும் பயன்படுத்தாமல் 30 நிமிடம் ஆனால் தானாக அணையும்.", "Computers signed in: ${server.signedIn}. It switches itself off after 30 minutes without use."))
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

@Composable
fun SettingsScreen() {
    BackToPrevious()
    val context = LocalContext.current
    var days by remember { mutableStateOf(Hub.store.binDays) }
    Column(Modifier.fillMaxSize()) {
        Bar(tr("அமைப்புகள்", "Settings"), onBack = { ui.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(tr("மொழி", "Language"), fontWeight = FontWeight.SemiBold)
            Row {
                Pill("தமிழ்", isTamil, "langTamil") { if (!isTamil) AppLanguageState.toggle(context) }
                Pill("English", !isTamil, "langEnglish") { if (isTamil) AppLanguageState.toggle(context) }
            }
            Gap()
            SettingRow(tr("மறைந்த கோப்புகளைக் காட்டு", "Show hidden files"), tr("புள்ளியில் தொடங்கும் பெயர்கள்", "Names that begin with a dot"), ui.showHidden, "settingHidden") {
                ui.showHidden = it
                Hub.store.showHidden = it
            }
            Gap()
            Text(tr("மறுசுழற்சித் தொட்டியில் வைத்திருக்கும் காலம்", "How long the recycle bin keeps things"), fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                for (option in listOf(7, 15, 30, 0)) {
                    Pill(if (option == 0) tr("நானே காலி செய்யும் வரை", "Until I empty it") else tr("$option நாள்", "$option days"), days == option, "settingBin:$option") {
                        days = option
                        Hub.store.binDays = option
                    }
                }
            }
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
            TextButton(onClick = { ui.push(Screen.Guide) }, modifier = Modifier.testTag("openGuide")) { Text(tr("பயன்பாட்டு வழிகாட்டி", "How to use")) }

            Text(tr("இந்தச் செயலி கேட்கும் அனுமதிகள்", "The permissions this app asks for"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(tr(
                "• அனைத்துக் கோப்புகளுக்கும் அணுகல்: கோப்புறைகளைக் காட்டவும், நகலெடுக்க, நகர்த்த, நீக்கவும். கோப்புகள் போனை விட்டு வெளியேறாது.\n• இணையம் (வலை அணுகல்): வைஃபை பரிமாற்றப் பக்கத்தை உங்கள் உள்ளூர் வலையில் வழங்கவும், நாளுக்கு ஒரு முறை புதிய பதிப்பு உள்ளதா என அதிகாரப்பூர்வ இணையதளத்தில் பார்க்கவும் மட்டும்.\n• அறிவிப்புகள், பின்னணிச் சேவை: நீண்ட நகலெடுப்பு நடக்கும்போதும் வைஃபை பரிமாற்றம் இயங்கும்போதும் அதைக் காட்ட.\n• செயலிகளை நிறுவும் அனுமதி கேட்கப்படவில்லை; இந்தச் செயலி APK கோப்புகளை நிறுவாது.",
                "• All files access: to show folders and to copy, move and delete. The files do not leave the phone.\n• Internet (network access): only to serve the Wi-Fi transfer page on your local network, and to look once a day on the official website for a newer version.\n• Notifications and a background service: to show a long copy, or the Wi-Fi transfer, while it runs.\n• The permission to install apps is not asked for; this app does not install APK files.",
            ), modifier = Modifier.testTag("aboutPermissions"))
            Text(tr(
                "புதிய பதிப்பு இருந்தால், செயலி உங்களை அதிகாரப்பூர்வ இணையதளத்திற்கு அனுப்பும்; தானாக எதையும் பதிவிறக்காது, நிறுவாது.",
                "When there is a newer version the app sends you to the official website; it downloads and installs nothing itself.",
            ))

            Text(tr("இணைப்புகள்", "Links"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            for ((label, url) in SisterApps.projectLinks()) {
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
                Text("XZ for Java\nLasse Collin, Igor Pavlov and others. BSD Zero Clause License.")
                Text("AndroidX, Jetpack Compose, Kotlin\nThe Android Open Source Project and JetBrains. Apache License 2.0.")
                Text(tr("உரிமங்களின் முழு உரை ஒவ்வொரு நூலகத்தின் மூலக் களஞ்சியத்திலும் உள்ளது.", "The full text of each licence is in the source repository of its library."))
            }
        },
        confirmButton = { TextButton(onClick = { licences = false }) { Text(tr("மூடு", "Close")) } },
    )
}
