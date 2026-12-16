package com.universalrp.smartgallery

import android.content.*
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.*

internal fun MainActivity.shortcut(shot: Shot) {
    val ok = runCatching {
        val service = getSystemService(ShortcutManager::class.java)
        val shortcut = ShortcutInfo.Builder(this,"album-${shot.folder}")
            .setShortLabel(shot.album.ifBlank { "Album" }).setIcon(Icon.createWithResource(this,R.drawable.gallery_icon))
            .setIntent(Intent(this,MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("album",shot.folder)).build()
        service.isRequestPinShortcutSupported && service.requestPinShortcut(shortcut,null)
    }.getOrDefault(false)
    if (!ok) Toast.makeText(this,"Launcher shortcut unavailable",Toast.LENGTH_LONG).show()
}

internal val lightAccents = listOf(0xff00796b,0xff5645a8,0xff135995,0xff9a3152,0xff884907).map { Color(it) }
internal val darkAccents = listOf(0xffb8bcff,0xff73e8d6,0xff8acbff,0xffffa7bf,0xffffc284).map { Color(it) }
private val flags = setOf("ta","black","awake","resume","fade","loop","continuous","cleanShare","hideRecent")
private val numbers = mapOf("mode" to 0..3,"columns" to 2..6,"interval" to 2..10,"dayColor" to 0..4,"nightColor" to 0..4,"sort" to 0..4)
private val sets = setOf("stars","hidden","pins")
internal fun Context.backup(): String {
    val obj = JSONObject().put("galleryVersion",1)
    val data = getSharedPreferences("gallery",0).all
    for (key in flags + numbers.keys + sets + "zoom") {
        val value = data[key] ?: continue
        obj.put(key,if(value is Set<*>) JSONArray(value) else value)
    }
    for (key in listOf("tags","covers")) obj.put(key,JSONObject(getSharedPreferences(key,0).all))
    return obj.toString()
}
internal fun Context.restorePrefs(raw: String) {
    val obj = JSONObject(raw); require(obj.getInt("galleryVersion")==1)
    val edit = getSharedPreferences("gallery",0).edit()
    for (key in flags) if(obj.has(key)) edit.putBoolean(key,obj.getBoolean(key))
    for ((key,range) in numbers) if(obj.has(key)) edit.putInt(key,obj.getInt(key).coerceIn(range))
    if(obj.has("zoom")) edit.putFloat("zoom",obj.getDouble("zoom").toFloat().coerceIn(1.5f,5f))
    for (key in sets) obj.optJSONArray(key)?.let { a -> edit.putStringSet(key,(0 until a.length()).map { a.getString(it) }.toSet()) }
    val extras = listOf("tags","covers").map { store ->
        val changes = getSharedPreferences(store,0).edit().clear()
        val entries = obj.getJSONObject(store)
        entries.keys().forEach { key -> changes.putString(key,entries.getString(key).take(500)) }; changes
    }
    extras.forEach { it.apply() }; edit.apply()
}

@Composable internal fun MainActivity.MoreSettings(colors: (Boolean,Int)->Unit) {
    val prefs = remember { getSharedPreferences("gallery",0) }
    val scope = rememberCoroutineScope()
    fun message(ok:Boolean) = Toast.makeText(this, if(ok) "Done" else "Unable to process backup",Toast.LENGTH_LONG).show()
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri -> if(uri != null) scope.launch {
        message(withContext(Dispatchers.IO) { runCatching { checkNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(backup()) } }.isSuccess })
    } }
    val load = rememberLauncherForActivityResult(OpenDocument()) { uri -> if(uri != null) scope.launch {
        val ok = withContext(Dispatchers.IO) { runCatching {
            val bytes = checkNotNull(contentResolver.openInputStream(uri)).use { input ->
                val output = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
                while (true) { val n=input.read(buffer); if(n<0) break; require(output.size()+n<=8388608); output.write(buffer,0,n) }; output.toByteArray()
            }; restorePrefs(bytes.toString(Charsets.UTF_8))
        }.isSuccess }; message(ok); if(ok) recreate()
    } }
    for (night in listOf(false,true)) {
        Text(if(night) tr("Dark accent","இரவு நிறம்") else tr("Light accent","பகல் நிறம்"))
        Row { (if(night) darkAccents else lightAccents).forEachIndexed { i,c ->
            Box(Modifier.size(46.dp).padding(5.dp).background(c,androidx.compose.foundation.shape.CircleShape).clickable { colors(night,i) })
        } }
    }
    for ((key,label) in listOf("cleanShare" to tr("Private photo sharing by default","தனிப்பட்ட பகிர்வு"),"hideRecent" to tr("Hide recent-app preview (Android 13+)","சமீபத்திய காட்சியை மறை"))) {
        if(key=="hideRecent" && Build.VERSION.SDK_INT<33) continue
        var on by remember { mutableStateOf(prefs.getBoolean(key,false)) }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(label,Modifier.weight(1f)); Switch(on,{
                on=it; prefs.edit().putBoolean(key,it).apply()
                if(key=="hideRecent" && Build.VERSION.SDK_INT>=33) setRecentsScreenshotEnabled(!it)
            })
        }
    }
    var delay by remember { mutableIntStateOf(prefs.getInt("lockDelay",0)) }
    Text(tr("Biometric lock after leaving","பூட்டு நேரம்"))
    Row(Modifier.horizontalScroll(rememberScrollState())) { listOf(0,15,30,60,300).forEach { seconds ->
        FilterChip(delay==seconds,{
            fun applyDelay() { delay=seconds; prefs.edit().putInt("lockDelay",seconds).apply() }
            if(prefs.getBoolean("lock",false)) authenticate { if(it) applyDelay() } else applyDelay()
        },{Text(if(seconds==0) tr("Immediately","உடனே") else "$seconds s")})
    } }
    Text(tr("Plain JSON: preferences, tags, covers and favourite references. Restore replaces these on this device. No media, vault or lock credentials.","அமைப்புகள், குறிச்சொற்கள், விருப்பங்கள் மட்டும். படங்கள் சேர்க்கப்படாது."))
    Row {
        TextButton({ save.launch("SmartGallery.json") }) { Text(tr("Backup","காப்பு")) }
        TextButton({ load.launch(arrayOf("application/json","text/plain")) }) { Text(tr("Restore settings","மீட்டமை")) }
    }
}

@Composable internal fun SortMenu(sort:Int, choose:(Int)->Unit) {
    var show by remember { mutableStateOf(false) }
    Box {
        TextButton({show=true}) { Text(tr("Sort","வரிசை")) }
        DropdownMenu(show,{show=false}) {
            listOf(tr("Date taken","தேதி"),tr("Modified","மாற்றம்"),tr("Name","பெயர்"),tr("Size","அளவு"),tr("Resolution","தீர்மானம்")).forEachIndexed { i,s ->
                DropdownMenuItem({Text(if(i==sort) "✓ $s" else s)},{choose(i);show=false})
            }
        }
    }
}

@Composable internal fun FolderTree(items:List<Shot>, enter:(String)->Unit) {
    var prefix by remember { mutableStateOf("") }
    val folders = remember(items,prefix) { items.filter { it.path?.startsWith(prefix)==true }.groupBy { it.path!!.removePrefix(prefix).substringBefore('/') } }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        if(prefix.isNotEmpty()) TextButton({prefix=prefix.trimEnd('/').substringBeforeLast('/',"").let { if(it.isEmpty()) "" else "$it/" }}) {Text("↑ $prefix")}
        for((name,shots) in folders.toSortedMap()) {
            if(name.isEmpty()) shots.distinctBy { it.folder }.forEach { shot -> Button({enter(shot.folder)}) { Text("${shot.album} · ${shots.count { it.folder==shot.folder }}") } }
            else OutlinedButton({prefix+="$name/"},Modifier.fillMaxWidth()){ Text("$name /   ${shots.size}") }
        }
        if(folders.isEmpty()) Text(tr("Folder paths not available","பாதை இல்லை"))
    }
}
