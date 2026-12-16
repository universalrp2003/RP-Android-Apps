package com.universalrp.smartvision

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import com.universalrp.smartvision.tts.*
import kotlinx.coroutines.launch

internal fun defaultVoice(ta:Boolean)=if(ta) "ta_in_valluvar_medium" else "en_us_lessac_medium"
@Composable internal fun Voices(ta:Boolean,test:()->Unit,stop:()->Unit,close:()->Unit){
    val ctx=LocalContext.current;val prefs=ctx.getSharedPreferences("vision",0)
    var selected by remember { mutableStateOf(prefs.getString("voice$ta",if(ctx.packageName.endsWith(".lite")) "system" else defaultVoice(ta))) }
    var pending by remember { mutableStateOf("") };var message by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    fun choose(id:String){stop();selected=id;prefs.edit().putString("voice$ta",id).apply()}
    val picker=rememberLauncherForActivityResult(OpenMultipleDocuments()){files->if(files.isNotEmpty()) scope.launch {
        message="Verifying…";val id=pending
        message=if(SherpaVoiceManager.install(ctx,id,files).isSuccess){choose(id);"Ready"}else "Wrong files or insufficient storage"
    }}
    AlertDialog(close,title={Text(tr("Offline voices","இணையமில்லா குரல்கள்"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
        Text(tr("Switch app language to change voice language. Bundled voices unpack once. Import optional files from your device.","மொழியை மாற்றி குரலைத் தேர்ந்தெடுக்கவும். கூடுதல் கோப்புகளை சாதனத்திலிருந்து சேர்க்கலாம்."))
        TextButton({choose("system")}){ Text(if(selected=="system") "✓ Android" else "Android") }
        SherpaVoiceCatalog.voices.filter{(it.language==VoiceLanguage.TAMIL)==ta}.forEach { p->
            val bundled=!ctx.packageName.endsWith(".lite") && p.id==defaultVoice(ta)
            val installed=SherpaVoiceManager.isInstalled(ctx,p.id)
            HorizontalDivider();Text(if(ta)p.titleTa else p.titleEn,style=MaterialTheme.typography.titleMedium)
            Text(p.licenseLabel+" • "+(p.downloads.sumOf{it.bytes}/1000000)+" MB")
            if(bundled||installed) TextButton({choose(p.id)}){Text(if(selected==p.id) "✓" else tr("Select","தேர்வு"))}
            else {
                p.downloads.filterNot{!ctx.packageName.endsWith(".lite") && it.fileName.endsWith(".zip")}.forEach { f->TextButton({runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(f.url))) }}){Text("Browser ↗ "+f.url.substringBefore('?').substringAfterLast('/'))} }
                TextButton({pending=p.id;picker.launch(arrayOf("*/*"))}){Text(tr("Import files together","கோப்புகளை சேர்க்கவும்"))}
            }
        };Text(message)
    }},confirmButton={TextButton(test){Text(tr("Test voice","குரல் சோதனை"))}},dismissButton={TextButton({stop();close()}){Text(tr("Close","மூடு"))}})
}
