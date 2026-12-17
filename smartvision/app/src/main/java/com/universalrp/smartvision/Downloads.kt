package com.universalrp.smartvision

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.work.*
import com.universalrp.smartvision.tts.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import java.io.File

internal fun packSpecs(id:String)=when(id){
    "ask"->askFiles
    "commands"->listOf(whisperPack)
    else->requireNotNull(SherpaVoiceCatalog.byId(id)).downloads
}
private fun installed(c:Context,id:String)=when(id){
    "ask"->packReady(c)
    "commands"->c.whisper().isDirectory
    else->SherpaVoiceManager.isInstalled(c,id)
}
private fun parts(c:Context,id:String)=packSpecs(id).map{File(c.noBackupFilesDir,it.sha256+".part")}
class PackWorker(ctx:Context,params:WorkerParameters):CoroutineWorker(ctx,params){
    override suspend fun doWork():Result {
        val pack=inputData.getString("pack")?:return Result.failure()
        if(installed(applicationContext,pack))return Result.success()
        var last=-1
        return try{
            fetchPack(applicationContext,pack,inputData.getBoolean("wifi",true)){p->
                if(p!=last){last=p;setProgressAsync(workDataOf("pct" to p))}
            }
            Result.success()
        }catch(e:CancellationException){throw e}catch(e:Exception){
            when{
                e.message=="storage"->Result.failure(workDataOf("reason" to "storage"))
                e.message=="wifi" || (e is java.io.IOException && runAttemptCount<5)->Result.retry()
                else->Result.failure()
            }
        }
    }
}
private fun start(c:Context,id:String,wifi:Boolean){
    val constraints=Constraints.Builder().setRequiredNetworkType(if(wifi)NetworkType.UNMETERED else NetworkType.CONNECTED).setRequiresStorageNotLow(true).build()
    val task=OneTimeWorkRequestBuilder<PackWorker>().setConstraints(constraints).setInputData(workDataOf("pack" to id,"wifi" to wifi)).build()
    WorkManager.getInstance(c).enqueueUniqueWork("pack-$id",ExistingWorkPolicy.KEEP,task)
}
@Composable internal fun Downloads(close:()->Unit){
    val c=LocalContext.current
    val prefs=remember{c.getSharedPreferences("vision",0)}
    var wifi by remember{mutableStateOf(prefs.getBoolean("wifiOnly",true))}
    Dialog(close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
            Column(Modifier.safeDrawingPadding().padding(horizontal=18.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(tr("Downloads","பதிவிறக்கம்"),Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                    TextButton(close){Text(tr("Done","முடி"))}
                }
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Text(tr("Optional • Works offline after installation","விருப்பம் • நிறுவியபின் இணையம் தேவையில்லை"),color=MaterialTheme.colorScheme.primary)
                    Text(tr("Only packs you start continue in the background. Android may defer or retry them. GitHub and Hugging Face receive download requests, never your photos or recordings.","நீங்கள் தொடங்கிய பதிவிறக்கங்கள் மட்டும் பின்னணியில் தொடரும். படங்கள், ஒலிகள் அனுப்பப்படாது."))
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(tr("Unmetered Wi-Fi only • new jobs","புதிய பதிவிறக்கங்களுக்கு Wi-Fi மட்டும்"),Modifier.weight(1f))
                        Switch(wifi,{wifi=it;prefs.edit().putBoolean("wifiOnly",it).apply()})
                    }
                    Text("${c.filesDir.usableSpace/1048576} MiB • "+tr("free","காலி இடம்"))
                    Text(tr("Offline voices","குரல்கள்"),style=MaterialTheme.typography.titleLarge)
                    PackCard(defaultVoice(true),"வள்ளுவர் • Tamil",tr("Read Tamil text and camera results aloud. Select in Voices after installation.","தமிழ் உரையையும் முடிவுகளையும் வாசிக்கும். நிறுவியபின் குரல்களில் தேர்வு செய்யவும்."),wifi)
                    PackCard(defaultVoice(false),"Amy • English",tr("Reads English books and Ask Camera answers. Select in Voices after installation.","ஆங்கிலப் புத்தகங்கள் மற்றும் பதில்களை வாசிக்கும். குரல்களில் தேர்வு செய்யவும்."),wifi)
                    Text(tr("AI models","மாதிரிகள்"),style=MaterialTheme.typography.titleLarge)
                    PackCard("commands","Whisper Tiny",tr("Turns spoken Tamil and English commands into text. Not needed for voice playback.","தமிழ், ஆங்கிலக் கட்டளைகளை உரையாக்கும். வாசிப்புக்கு தேவையில்லை."),wifi)
                    PackCard("ask","SmolVLM 500M • Q8",tr("Ask about a frozen photo in English. Slower than Fast Vision and can invent details. Not a text reader.","படத்தைப் பற்றி ஆங்கிலத்தில் கேளுங்கள். தாமதம், தவறு இருக்கலாம். இது உரை வாசிப்புக்கு அல்ல."),wifi)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
@Composable private fun PackCard(id:String,title:String,why:String,wifi:Boolean){
    val c=LocalContext.current;val wm=remember{WorkManager.getInstance(c)};val scope=rememberCoroutineScope()
    val work by remember(id){wm.getWorkInfosForUniqueWorkFlow("pack-$id")}.collectAsState(initial=emptyList())
    val active=work.firstOrNull{!it.state.isFinished}
    val total=remember(id){packSpecs(id).sumOf{it.bytes}}
    var tick by remember{mutableIntStateOf(0)}
    var confirm by remember{mutableStateOf("")}
    var clearing by remember{mutableStateOf(false)}
    val ready=remember(work,tick){installed(c,id)}
    val partial=remember(work,tick){parts(c,id).sumOf{it.length()}}
    val remaining=total*4
    val space=c.filesDir.usableSpace>remaining
    val pct=if(ready)100 else ((100*partial)/total).toInt().coerceIn(0,100)
    val state=when{
        !ready && active==null && !space->tr("Free ${remaining/1000000} MB before installation","${remaining/1000000} MB காலி இடம் தேவை")
        clearing->tr("Clearing…","நீக்குகிறது…")
        ready->tr("Installed","நிறுவப்பட்டது")
        active?.progress?.getInt("pct",0)==100->tr("Verifying and installing…","சரிபார்த்து நிறுவுகிறது…")
        active!=null && active.state==WorkInfo.State.RUNNING && active.progress.getInt("pct",-1)>=0->tr("Downloading","பதிவிறக்குகிறது")
        active!=null->tr("Queued • waiting for network or another pack","வரிசையில் • இணையத்துக்காக காத்திருக்கிறது")
        work.firstOrNull()?.state==WorkInfo.State.FAILED && tick==0->tr("Failed • check storage and network","தோல்வி • இடம், இணையம் சரிபார்க்கவும்")
        partial>0->tr("Paused","நிறுத்தப்பட்டது")
        else->tr("Not installed","நிறுவப்படவில்லை")
    }
    val download=tr("Download","பதிவிறக்கு");val remove=tr("Remove","நீக்கு");val clear=tr("Clear files","கோப்புகளை அழி")
    if(confirm.isNotBlank())AlertDialog({confirm=""},title={Text("${if(confirm=="start")download else confirm} • $title")},text={Text(if(confirm=="start")tr("Allow this background download? Reserve ${total*4/1000000} MB for setup. ","பின்னணி பதிவிறக்கம் அனுமதிக்கவா? ${total*4/1000000} MB தேவை. ")+(if(wifi)"Wi-Fi" else tr("Mobile data allowed","மொபைல் தரவு அனுமதி")) else tr("Delete these local files?","கோப்புகளை அழிக்கவா?"))},confirmButton={Button({
        val action=confirm;confirm=""
        if(action=="start"){tick=0;start(c,id,wifi)}else scope.launch{
            clearing=true
            withContext(Dispatchers.IO){transfer.withLock{
                parts(c,id).forEach{it.delete()}
                if(id=="ask")File(c.filesDir,".ask-install").deleteRecursively()
                if(id=="commands")File(c.filesDir,".commands").deleteRecursively()
                if(action==remove)when(id){
                    "ask"->c.askDir().deleteRecursively()
                    "commands"->c.whisper().deleteRecursively()
                    else->{SherpaVoiceManager.delete(c,id);c.getSharedPreferences("vision",0).edit().remove("voice${id==defaultVoice(true)}").apply()}
                }
            }}
            tick++;clearing=false
        }
    }){Text(if(confirm=="start")download else confirm)}},dismissButton={TextButton({confirm=""}){Text(tr("Cancel","ரத்து"))}})
    Card(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text(title,style=MaterialTheme.typography.titleMedium);Text(why)
            LinearProgressIndicator(progress={pct/100f},modifier=Modifier.fillMaxWidth())
            Text("$state • $pct% • ${if(ready)total/1000000 else partial/1000000}/${total/1000000} MB")
            Row(Modifier.horizontalScroll(rememberScrollState())){
                when{
                    active!=null->TextButton({wm.cancelUniqueWork("pack-$id")},enabled=active.progress.getInt("pct",0)<100){Text(tr("Pause","நிறுத்து"))}
                    ready->TextButton({confirm=remove},enabled=!clearing){Text(remove)}
                    else->{Button({confirm="start"},enabled=!clearing && space){Text(if(partial>0)tr("Resume","தொடர்") else download)};if(partial>0)TextButton({confirm=clear},enabled=!clearing){Text(clear)}}
                }
            }
        }
    }
}
