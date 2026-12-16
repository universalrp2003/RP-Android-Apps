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

internal fun defaultVoice(ta:Boolean)=if(ta) "ta_in_valluvar_medium" else "en_us_amy_low"
@Composable internal fun Voices(ta:Boolean,test:()->Unit,stop:()->Unit,close:()->Unit){
    val ctx=LocalContext.current;val prefs=ctx.getSharedPreferences("vision",0)
    var selected by remember { mutableStateOf(prefs.getString("voice$ta","system")) }
    var pending by remember { mutableStateOf("") };var message by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    fun choose(id:String){stop();selected=id;prefs.edit().putString("voice$ta",id).apply()}
    var wifi by remember{mutableStateOf(true)}
    var job by remember{mutableStateOf<kotlinx.coroutines.Job?>(null)}
    var percent by remember{mutableIntStateOf(0)}
    var consent by remember{mutableStateOf("")}
    if(consent.isNotBlank()){
        val target=consent
        AlertDialog({consent=""},title={Text(tr("Allow this download?","பதிவிறக்க அனுமதிக்கவா?"))},text={Text(tr("Connect to GitHub or Hugging Face for this pack only. Your IP is visible to the host. No images, text or audio sent. Internet permission stays declared.","இந்த மாதிரிக்கு மட்டும் இணைய இணைப்பு. படங்கள், உரை, ஒலி அனுப்பப்படாது. இணைய அனுமதி நீடிக்கும்."))},confirmButton={Button({consent="";percent=0;message="";job=scope.launch{try{fetchPack(ctx,target,wifi){percent=it};if(target!="commands")choose(target);message="✓ Ready"}catch(e:kotlinx.coroutines.CancellationException){message="Paused"}catch(_:Exception){message="Check Wi-Fi, storage or file integrity. Retry to resume."}finally{job=null}}}){Text(tr("Download once","ஒருமுறை பதிவிறக்கு"))}},dismissButton={TextButton({consent=""}){Text(tr("Cancel","ரத்து"))}})
    }
    val picker=rememberLauncherForActivityResult(OpenMultipleDocuments()){files->if(files.isNotEmpty()) scope.launch {
        message="Verifying…";val id=pending
        message=if(SherpaVoiceManager.install(ctx,id,files).isSuccess){choose(id);"Ready"}else "Wrong files or insufficient storage"
    }}
    AlertDialog(close,title={Text(tr("Offline voices","இணையமில்லா குரல்கள்"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
        Text(tr("No background downloads. Switch language to choose Tamil or English. Import includes all files, including Tamil espeak data.","தானாக பதிவிறக்கம் இல்லை. மொழியை மாற்றி குரல் தேர்வு செய்யவும்."))
        Row{Checkbox(wifi,{wifi=it},enabled=job==null);Text("Wi-Fi only") }
        if(job!=null){Text("$percent% • SHA-256");TextButton({job?.cancel()}){Text(tr("Pause","நிறுத்து"))}}
        if(!ctx.whisper().exists())TextButton({consent="commands"},enabled=job==null){Text("Whisper Tiny • 116 MB ↓")}else TextButton({ctx.whisper().deleteRecursively();message="Removed"}){Text(tr("Remove Whisper","Whisper நீக்கு"))}
        TextButton({ctx.cacheDir.listFiles()?.filter{it.name.endsWith(".part")}?.forEach{it.delete()};message="Cleared"},enabled=job==null){Text(tr("Clear partial files","பகுதி கோப்புகளை நீக்கு"))}
        TextButton({choose("system")}){ Text(if(selected=="system") "✓ Android" else "Android") }
        SherpaVoiceCatalog.voices.filter{(it.language==VoiceLanguage.TAMIL)==ta && it.id==defaultVoice(ta)}.forEach { p->
            val bundled=false
            val installed=SherpaVoiceManager.isInstalled(ctx,p.id)
            HorizontalDivider();Text(if(ta)p.titleTa else p.titleEn,style=MaterialTheme.typography.titleMedium)
            Text(p.licenseLabel+" • "+(p.downloads.sumOf{it.bytes}/1000000)+" MB")
            if(bundled||installed) TextButton({choose(p.id)}){Text(if(selected==p.id) "✓" else tr("Select","தேர்வு"))}
            else {
                Button({consent=p.id},enabled=job==null){Text(tr("Download / resume","பதிவிறக்கு"))}
                TextButton({pending=p.id;picker.launch(arrayOf("*/*"))}){Text(tr("Import files together","கோப்புகளை சேர்க்கவும்"))}
            }
        };Text(message)
    }},confirmButton={TextButton(test){Text(tr("Test voice","குரல் சோதனை"))}},dismissButton={TextButton({stop();close()}){Text(tr("Close","மூடு"))}})
}
