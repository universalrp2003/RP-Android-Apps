package com.universalrp.announcer

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.unit.dp

class MainActivity:ComponentActivity(){
    private var unlocked by mutableStateOf(false)
    override fun onStop(){Learn.clear();unlocked=false;super.onStop()}
    private fun authenticate(){
        if(android.os.Build.VERSION.SDK_INT>=28)runCatching{
            android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Unlock Review").setNegativeButton("Cancel",mainExecutor){_,_->}.build()
                .authenticate(android.os.CancellationSignal(),mainExecutor,object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                    override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult){unlocked=true}
                })
        }
    }
    private fun openBatterySettings(){
        val tries=listOf(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent("android.settings.BATTERY_SAVING_SETTINGS"),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(android.net.Uri.parse("package:$packageName"))
        )
        for(intent in tries){if(runCatching{startActivity(intent)}.isSuccess)return}
    }
    private fun openAppDetails(){
        runCatching{startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(android.net.Uri.parse("package:$packageName")))}
    }
    private val backup=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null)state.value=runCatching{checkNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{it.write(exportRules())};"Settings exported"}.getOrDefault("Export failed")
    }
    private val restore=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)runCatching{
            val bytes=checkNotNull(contentResolver.openInputStream(uri)).use{input->
                val data=java.io.ByteArrayOutputStream();val buf=ByteArray(8192)
                while(true){val n=input.read(buf);if(n<0)break;require(data.size()+n<=2000000);data.write(buf,0,n)};data.toByteArray()
            }
            restoreRules(bytes.decodeToString());state.value="Restored • review settings before turning speech on";recreate()
        }.onFailure{state.value="Invalid or unreadable backup"}
    }
    private var granted by mutableStateOf(false)
    private val listenerComponent get()=android.content.ComponentName(this,Listener::class.java)
    private fun reconnect(){
        granted=if(android.os.Build.VERSION.SDK_INT>=27)
            getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(listenerComponent)
        else Settings.Secure.getString(contentResolver,"enabled_notification_listeners").orEmpty().split(':').contains(listenerComponent.flattenToString())
        if(!granted || connected.value)return
        runCatching{android.service.notification.NotificationListenerService.requestRebind(listenerComponent)}
            .onSuccess{state.value="Reconnect requested • Android controls connection"}
            .onFailure{state.value="Check notification access in Settings"}
    }
    private val retry=android.os.Handler(android.os.Looper.getMainLooper())
    override fun onResume(){
        super.onResume();reconnect()
        for(delay in listOf(3000L,12000L,30000L))retry.postDelayed({if(!connected.value && granted)reconnect()},delay)
    }
    override fun onPause(){retry.removeCallbacksAndMessages(null);super.onPause()}
    private lateinit var speaker:Speaker
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState);enableEdgeToEdge();ensureRecovery();if(android.os.Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);speaker=Speaker(this)
        setContent{MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xff74efcc),background=Color(0xff0c171a))){Dashboard()}}
    }
    @Composable private fun About(tamil:Boolean){
        fun text(en:String,ta:String)=if(tamil)ta else en
        Text("RP Smart Announcer • "+runCatching{packageManager.getPackageInfo(packageName,0).versionName}.getOrNull().orEmpty(),style=MaterialTheme.typography.titleLarge)
        Text(text("Created by","உருவாக்கியவர்")+" • Rameshprathap R – RP Ideas")
        Text(text("Grant notification access, choose apps in Apps and start announcements. Set screen rules, quiet hours, family reading modes and Tapo camera aliases. Stop clears pending speech but does not revoke Android access. Review is optional. Sensitive filters can miss private text.","அறிவிப்பு அணுகலை வழங்கி, செயலிகளைத் தேர்ந்து வாசிப்பைத் தொடங்கவும். திரை, அமைதி நேரம், குடும்பம் மற்றும் கேமரா விதிகளை அமைக்கலாம். நிறுத்தினாலும் Android அனுமதி நீங்காது. தனிப்பட்ட தகவல்கள் வாசிக்கப்படலாம்."))
        Text("GPL-3.0 • Android 8+")
        GuideButton(tamil,1,true)
        val repo="https://github.com/universalrp2003/RP-Android-Apps"
        listOf(text("Our applications","எங்கள் செயலிகள்") to "https://universalrp2003.github.io/RP-Android-Apps/",
            text("Source code","மூல நிரல்") to "$repo/tree/main/announcer",
            text("Report an issue","பிழையைத் தெரிவிக்க") to "$repo/issues").forEach{ (title,url)->
            OutlinedButton({runCatching{startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)))}.onFailure{android.widget.Toast.makeText(this@MainActivity,url,android.widget.Toast.LENGTH_LONG).show()}}){Text(title)}
        }
    }
    override fun onDestroy(){speaker.close();super.onDestroy()}
    @Composable private fun toggle(key:String,title:String,initial:Boolean=false){
        var checked by remember(key){mutableStateOf(prefs.getBoolean(key,initial))}
        DisposableEffect(key){val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{p,k->if(k==key)checked=p.getBoolean(key,initial)};prefs.registerOnSharedPreferenceChangeListener(listener);onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}}
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Text(title,Modifier.weight(1f));Switch(checked,{checked=it;prefs.edit().putBoolean(key,it).apply()})
        }
    }
    @Composable private fun input(key:String,title:String){
        var value by remember(key){mutableStateOf(prefs.getString(key,"").orEmpty())}
        OutlinedTextField(value,{value=it.take(120);prefs.edit().putString(key,value.trim()).apply()},Modifier.fillMaxWidth(),label={Text(title)},singleLine=true)
    }
    @Composable private fun choices(key:String,title:String,options:List<String>,initial:Int){
        var selected by remember(key){mutableIntStateOf(prefs.getInt(key,initial))}
        Text(title)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            options.forEachIndexed{i,label->FilterChip(selected==i,{
                selected=i;prefs.edit().putInt(key,i).apply()
            },{Text(label)})}
        }
    }
    @Composable private fun routing(pkg:String=""){
        val tamil=prefs.getBoolean("ta",true)
        val options=if(tamil)listOf("திரை அணைந்தால்","எப்போதும்","கம்பி ஹெட்போன்","Bluetooth","திரை இயங்கினால்","முகப்பு அமைப்பு") else listOf("Screen off","Always","Wired headset","Bluetooth audio","Screen on","Use Home")
        if(pkg.isEmpty()){
            choices("profile",if(tamil)"எப்போது வாசிக்க வேண்டும்" else "When to announce",options.dropLast(1),if(prefs.getBoolean("offOnly",true))0 else 1)
            Text(if(tamil)"ஒலி சாதன இணைப்பை மட்டும் சரிபார்க்கும். ஒலி வழியை Android தீர்மானிக்கும்." else "Audio profiles check connection only. Android chooses the output; speaker playback is possible.")
        }else{
            Scenes(tamil,pkg)
            choices("profile:$pkg",if(tamil)"நேரம்" else "When to announce",options,5)
            choices("priority:$pkg",if(tamil)"முன்னுரிமை" else "Priority • urgent interrupts lower priority",if(tamil)listOf("குறைவு","வழக்கம்","உயர்","அவசரம்") else listOf("Low","Normal","High","Urgent"),if(pkg==TAPO)2 else 1)
        }
    }
    @Composable private fun Dashboard(){
        var ta by remember{mutableStateOf(prefs.getBoolean("ta",true))}
        fun tr(en:String,tm:String)=if(ta)tm else en
        val online by connected.collectAsState()
        val status by state.collectAsState()
        var slot by remember{mutableIntStateOf(0)}
        var mute by remember{mutableLongStateOf(prefs.getLong("mute",0))}
        DisposableEffect(Unit) {
            val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { p,k -> if(k=="mute") mute=p.getLong("mute",0) }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose {prefs.unregisterOnSharedPreferenceChangeListener(listener)}
        }
        var vol by remember{mutableFloatStateOf(prefs.getFloat("volume",1f))}
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text("அறிவிப்பான்",style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.primary)
            Text("RP Smart Announcer • "+runCatching{packageManager.getPackageInfo(packageName,0).versionName}.getOrNull().orEmpty())
            Row{TextButton({ta=!ta;prefs.edit().putBoolean("ta",ta).apply()}){Text(tr("தமிழ்","English"))};Text(if(online)"● Listener connected" else "○ Listener disconnected",Modifier.padding(10.dp))}
            if(!online){
                if(granted)OutlinedButton({reconnect()}){Text(tr("Access granted • Retry connection","அணுகல் உள்ளது • மீண்டும் இணை"))}
                else Text(tr("Access not granted • see Home → Notification access","அணுகல் இல்லை • முகப்பு → அறிவிப்பு அணுகல்"))
            }
            var page by remember{mutableIntStateOf(0)}
            ScrollableTabRow(page,edgePadding=0.dp){listOf(tr("Home","முகப்பு"),tr("Apps","செயலிகள்"),tr("Cameras","கேமராக்கள்"),tr("Review","பதிவு"),tr("About","பற்றி")).forEachIndexed{i,t->Tab(page==i,{page=i},text={Text(t)})}}
            if(page==0 || page==4) GuideButton(ta)
            if(page==0)Text(status,color=MaterialTheme.colorScheme.primary)
            if(page==0){
            Text(tr("Android grants broad notification access. Only enabled apps are processed. Speech goes to Android TTS and can be overheard. Sensitive filters are imperfect. Keep private apps off. Optional local spoken history in Review. Keep Tapo alerts enabled.","Android அனைத்து அறிவிப்புகளுக்கும் அணுகல் தரும். தேர்ந்தெடுத்த செயலிகள் மட்டும் Android குரல் மூலம் வாசிக்கப்படும். தனிப்பட்ட தகவல்களை மற்றவர்கள் கேட்கலாம். ரகசிய செயலிகளைத் தேர்ந்தெடுக்க வேண்டாம். வாசித்த பதிவுகள் விருப்பத்தேர்வு."))
            OutlinedButton({runCatching{startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}.onFailure{state.value="Open Notification access in Settings"}}){Text(tr("Notification access","அறிவிப்பு அணுகல்"))}
            Scenes(ta)
            Health(ta)
            MonitorControls(ta)
            GuideButton(ta,4)
            toggle("on",tr("Speak selected apps","தேர்ந்தெடுத்த அறிவிப்புகளை வாசி"))
            if(granted && !online)Text("If retry fails, open Notification access and switch Announcer off and on. On HyperOS allow background autostart and unrestricted battery use.")
            GuideButton(ta,3)
            var keepAliveOpen by remember{mutableStateOf(false)}
            TextButton({keepAliveOpen=!keepAliveOpen}){Text(tr("Keep listener running (Battery / Autostart)","பின்னணி கேட்பவரை இயக்கத்தில் வை (பேட்டரி / ஆட்டோஸ்டார்ட்)"))}
            if(keepAliveOpen){
                Text(tr("Some phones (Xiaomi/HyperOS, Realme, Oppo, Vivo) kill background listeners. In App info allow Autostart/background run and set Battery to Unrestricted / No restrictions, then reopen Notification access and switch Announcer off and on.",
                        "சில கைபேசிகள் (Xiaomi/HyperOS, Realme, Oppo, Vivo) பின்னணி கேட்பவரை நிறுத்திவிடும். செயலி விவரத்தில் ஆட்டோஸ்டார்ட்/பின்னணி இயக்கத்தை அனுமதித்து பேட்டரியை 'கட்டுப்பாடு இல்லை' என வைக்கவும். பின் அறிவிப்பு அணுகலை மீண்டும் திறந்து Announcer-ஐ ஆஃப்/ஆன் செய்யவும்."))
                Row{
                    OutlinedButton({openBatterySettings()}){Text(tr("Battery settings","பேட்டரி அமைப்புகள்"))}
                    OutlinedButton({openAppDetails()}){Text(tr("App info (Autostart)","செயலி விவரம் (ஆட்டோஸ்டார்ட்)"))}
                }
            }
            routing()
            toggle("summary","Quiet hours count with next eligible non-camera alert")
            toggle("privateRoute",tr("Require headset route • includes previews","ஹெட்செட் வழி தேவை • முன்னோட்டங்களும் சேரும்"))
            Text(if(android.os.Build.VERSION.SDK_INT>=33)
                tr("Android 13+: the exact media route is checked before playback. Bluetooth speakers can appear as headsets. Android can reroute speech.",
                   "Android 13+: சரியான ஊடக வழி வாசிப்பதற்கு முன் சரிபார்க்கப்படும். புளூடூத் ஸ்பீக்கர்கள் ஹெட்செட்டாகத் தெரியலாம். Android வழியை மாற்றலாம்.")
                else tr("Android 12 and below: connected wired/USB/Bluetooth output devices are checked before playback.",
                        "Android 12 மற்றும் கீழ்: இணைக்கப்பட்ட வயர்/USB/புளூடூத் வெளியீட்டுச் சாதனங்கள் வாசிப்பதற்கு முன் சரிபார்க்கப்படும்."))
            Text("Settings only • plaintext includes names and phrases. Restore replaces rules and pauses speech. Use trusted files only.")
            Row{TextButton({backup.launch("Announcer.json")}){Text("Export")};TextButton({restore.launch(arrayOf("application/json","text/plain"))}){Text("Restore")}}
            choices("stopWhen",tr("During speech","வாசிக்கும்போது"),listOf(tr("Continue","தொடர்"),tr("Stop on wake","திரை ஒளிர்ந்தால் நிறுத்து"),tr("Stop on unlock","பூட்டைத் திறந்தால் நிறுத்து")),0)
            Text(tr("For locked messages: Apps → Configure → Normal reading with screen off. Quiet hours still apply.","பூட்டிய திரையில் வாசிக்க: செயலிகள் → அமைப்புகள். அமைதி நேரம் பொருந்தும்."))
            toggle("speech",tr("Tamil voice (off: English)","தமிழ் குரல் (இல்லையெனில் ஆங்கிலம்)"),true)
            GuideButton(ta,5)
            toggle("night",tr("Quiet hours","அமைதி நேரம்"))
            listOf("start" to 22,"end" to 6).forEach{(k,default)->
                var hour by remember{mutableIntStateOf(prefs.getInt(k,default))}
                Text("$k • ${(hour+11)%12+1} ${if(hour<12)"AM" else "PM"}")
                Slider(hour.toFloat(),{hour=it.toInt();prefs.edit().putInt(k,hour).apply()},valueRange=0f..23f,steps=22)
            }
            Row{Button({speaker.stop();mute=if(mute>System.currentTimeMillis())0L else System.currentTimeMillis()+900000;prefs.edit().putLong("mute",mute).apply()}){Text(if(mute>System.currentTimeMillis())tr("Resume","தொடர்") else tr("Mute 15 min","15 நிமிடம் நிறுத்து"))};TextButton({speaker.stop();prefs.edit().putLong("stop",System.nanoTime()).apply()}){Text(tr("Stop","நிறுத்து"))}}
            Text("${tr("Volume","ஒலி")} • ${(vol*100).toInt()}%")
            Slider(vol,{vol=it;prefs.edit().putFloat("volume",it).apply()})
            }else if(page==4){About(ta)}else if(page==1){
                var query by remember{mutableStateOf("")}
                var revision by remember{mutableIntStateOf(0)}
                val apps by produceState(initialValue=emptyList<Pair<String,String>>()){
                    value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
                        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        packageManager.queryIntentActivities(intent,0).map{it.activityInfo.packageName to it.loadLabel(packageManager).toString()}
                            .filter{it.first!=packageName && it.first!=TAPO}.distinctBy{it.first}.sortedBy{it.second.lowercase()}
                    }
                }
                var help by remember{mutableStateOf(false)}
                TextButton({help=true}){Text(tr("Reading modes • Help","வாசிப்பு உதவி"))}
                if(help)AlertDialog(onDismissRequest={help=false},title={Text(tr("Reading modes","வாசிப்பு முறைகள்"))},text={Text(tr("App: name only. Title: sender or title. Smart: first sentence or media label. Smart Full: available message with recognised link and media summaries. Full: available text. Privacy filters and length limits apply. Configure cameras in Tapo.","App: செயலி மட்டும். Title: தலைப்பு. Smart: முதல் வாக்கியம் அல்லது ஊடக வகை. Smart Full: செய்தி முழுவதும், இணைப்புகள் சுருக்கமாக. Full: கிடைக்கும் உரை. பாதுகாப்பு வடிகட்டிகள் பொருந்தும்."))},confirmButton={TextButton({help=false}){Text("OK")}})
                OutlinedTextField(query,{query=it},label={Text(tr("Search apps","தேடு"))})
                TextButton({val edit=prefs.edit();prefs.all.keys.filter{it.startsWith("allow:")}.forEach{edit.remove(it)};edit.apply();revision++}){Text("Disable all including Tapo")}
                apps.sortedByDescending{prefs.getBoolean("allow:${it.first}",false)}.filter{it.second.contains(query,true)||it.first.contains(query,true)}.forEach{(pkg,label)->key(pkg,revision){
                    var allowed by remember{mutableStateOf(prefs.getBoolean("allow:$pkg",false))}
                    Row{val icon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null,pkg){value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){runCatching{packageManager.getApplicationIcon(pkg).toBitmap(84,84).asImageBitmap()}.getOrNull()}};icon?.let{Image(it,null,Modifier.size(38.dp).padding(4.dp))};Column(Modifier.weight(1f)){Text(label);Text(pkg,style=MaterialTheme.typography.bodySmall)};Switch(allowed,{allowed=it;prefs.edit().putString("label:$pkg",label).putBoolean("allow:$pkg",it).apply()})}
                    var editing by remember{mutableStateOf(false)}
                    if(allowed && prefs.getBoolean("cameraOnly:$pkg",false)) Text(tr("Camera rules active • only timing and priority apply here","கேமரா விதிகள் இயங்குகின்றன • நேரமும் முன்னுரிமையும் மட்டும் இங்கு பொருந்தும்"))
                    if(allowed)TextButton({editing=true}){Text(tr("Configure","அமைப்புகள்"))}
                    if(allowed && editing)androidx.compose.ui.window.Dialog(onDismissRequest={editing=false}){
                        Surface(shape=MaterialTheme.shapes.large){Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(label,style=MaterialTheme.typography.titleLarge)
                        if(pkg=="com.whatsapp" || pkg=="com.whatsapp.w4b") toggle("bundle:$pkg",tr("Group direct messages • 4 seconds (Smart / Full)","தனிச் செய்திகளைத் தொகுக்க • 4 வினாடி"))
                        GuideButton(ta,2)
                        routing(pkg)
                        toggle("hide:$pkg",tr("Omit app name with sender","செயலி பெயரைத் தவிர்"))
                        var mode by remember{mutableIntStateOf(prefs.getInt("mode:$pkg",0))}
                        Row(Modifier.horizontalScroll(rememberScrollState())){listOf("App","Title","Smart","Full","Smart Full").forEachIndexed{i,title->FilterChip(mode==i,{mode=i;prefs.edit().putInt("mode:$pkg",i).apply()},{Text(title)})}}
                        input("pronounce:$pkg","Tamil app name • வாட்ஸ்அப் / ஜிமெயில் / அமேசான்")
                        if(mode>0){
                            GuideButton(ta,7)
                            toggle("family:$pkg","Family • unknown: app only, unknown groups: silent")
                            Text("Exact notification title or group. Full uses app mode; urgent raises priority. Choose Full above for full messages.")
                            Text(tr("Private messages may be heard by others, even while locked.","பூட்டிய நிலையிலும் பிறர் தனிப்பட்ட செய்திகளைக் கேட்கலாம்."))
                            toggle("normalOff:$pkg",tr("Normal reading with screen off, even locked","திரை அணைந்தால் பூட்டியிருந்தாலும் வழக்கம்போல் வாசி"))
                            toggle("locked:$pkg",tr("Other locked situations: app name only (off: skip)","மற்ற பூட்டு நிலைகளில் செயலி பெயர் மட்டும்"))
                            if(pkg in listOf("com.whatsapp","com.whatsapp.w4b","org.telegram.messenger"))toggle("groups:$pkg","Skip recognised group chats (Android 9+)")
                            input("sender:$pkg","Exact sender title")
                            input("alias:$pkg","Pronounce sender as")
                            input("word:$pkg","Optional keyword");input("phrase:$pkg","Speak instead when matched")
                            for((key,hint) in listOf("people:$pkg" to "Mom=urgent / Dad=full / Family=short / Work=silent", "names:$pkg" to "Sender = alias", "rules:$pkg" to "Keyword = phrase")){
                                var lines by remember(key){mutableStateOf(prefs.getString(key,"").orEmpty())}
                                OutlinedTextField(lines,{lines=it.take(8000);prefs.edit().putString(key,lines).apply()},label={Text("$hint • one per line")},minLines=2)
                            }
                        }
                        Button({editing=false}){Text(tr("Done","முடிந்தது"))}
                        }}
                    }
                    HorizontalDivider()
                }}
            }else if(page==3 && prefs.getBoolean("bio",false) && !unlocked){
                Button({authenticate()}){Text("Unlock Review")}
                TextButton({Review.clear(this@MainActivity);prefs.edit().putBoolean("bio",false).apply();recreate()}){Text("Erase all history and remove lock")}
            }else if(page==3){
                GuideButton(ta,10)
                if(android.os.Build.VERSION.SDK_INT>=28)toggle("bio","Require biometrics on return • enroll first")
                choices("expiry","Expire spoken history",listOf("Count only","1 day","7 days","30 days"),0)
                toggle("diagnostics",tr("Session diagnostics • no message text","நிகழ்வு விவரங்கள் • செய்தி உரையின்றி"))
                val log by diagnostics.collectAsState()
                if(log.isNotEmpty()){
                    var show by remember{mutableStateOf(false)}
                    Row{TextButton({show=!show}){Text("Diagnostics (${log.size})")};TextButton({diagnostics.value=emptyList()}){Text(tr("Clear","அழி"))}}
                    if(show)log.forEach{Text(it,style=MaterialTheme.typography.bodySmall)}
                }
                val revision by Review.revision.collectAsState()
                var enabled by remember{mutableStateOf(prefs.getBoolean("review",false))}
                Text(tr("Save completed announcements on this phone. May include private text. Turning off deletes history, not saved rules.","வாசித்த கடைசி அறிவிப்புகள் இந்தச் சாதனத்தில் சேமிக்கப்படும். தனிப்பட்ட தகவல்கள் இருக்கலாம். அணைத்தால் பதிவுகள் அழியும்; விதிகள் அழியாது."))
                Switch(enabled,{enabled=it;prefs.edit().putBoolean("review",it).apply();if(!it)Review.clear(this@MainActivity)})
                val rows=remember(revision){Review.rows(this@MainActivity)}
                if(enabled){
                    var search by remember{mutableStateOf("")}
                    var limit by remember{mutableIntStateOf(prefs.getInt("limit",30))}
                    Row{listOf(30,100,500).forEach{n->FilterChip(n==limit,{limit=n;prefs.edit().putInt("limit",n).apply();Review.write(this@MainActivity,Review.rows(this@MainActivity))},{Text("$n")})}}
                    OutlinedTextField(search,{search=it},label={Text(tr("Search app or text","செயலி அல்லது உரை"))})
                    TextButton({Review.clear(this@MainActivity)}){Text("Clear all • ${rows.size}/$limit")}
                    val filtered=rows.filter{it.getString("text").contains(search,true)||it.getString("app").contains(search,true)||prefs.getString("label:"+it.getString("app"),"").orEmpty().contains(search,true)}
                    var visible by remember(search){mutableIntStateOf(20)}
                    if(filtered.size>visible)TextButton({visible+=20}){Text("Show 20 more")}
                    filtered.take(visible).forEach{item->key(item.getString("id")){
                        val pkg=item.getString("app")
                        val spoken=item.getString("text")
                        val tamil=item.getBoolean("ta")
                        Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
                            Text("${if(pkg==TAPO)"Tapo" else prefs.getString("label:$pkg",pkg)} • ${java.text.SimpleDateFormat("dd MMM, h:mm a",java.util.Locale.US).format(java.util.Date(item.getLong("time")))}")
                            Text(spoken,color=MaterialTheme.colorScheme.primary)
                            Row{
                                TextButton({state.value=speaker.speak(spoken,tamil)}){Text("Replay")}
                                TextButton({Review.write(this@MainActivity,Review.rows(this@MainActivity).filterNot{it.getString("id")==item.getString("id")})}){Text("Delete")}
                            }
                            Row{listOf("Correct","Incorrect").forEach{result->FilterChip(item.optString("feedback")==result,{Review.mark(this@MainActivity,item.getString("id"),result)},{Text(result)})}}
                            if(pkg!=TAPO && !prefs.getBoolean("cameraOnly:$pkg",false)){
                                var teach by remember{mutableStateOf(false)}
                                TextButton({teach=!teach}){Text("Teach • keyword rule")}
                                if(teach){
                                    var word by remember{mutableStateOf("")};var phrase by remember{mutableStateOf("")}
                                    Text("Adds a priority rule for Smart, Smart Full and Full. Edit in Apps → Configure. First match wins.")
                                    OutlinedTextField(word,{word=it.take(120)},label={Text("Keyword")})
                                    OutlinedTextField(phrase,{phrase=it.take(120)},label={Text("Preferred announcement")})
                                    TextButton({state.value=speaker.speak(phrase,tamil)},enabled=phrase.isNotBlank()){Text("Preview correction")}
                                    Button({val old=prefs.getString("rules:$pkg","").orEmpty();prefs.edit().putString("rules:$pkg","${word.trim()}=${phrase.trim()}\n$old".trimEnd()).apply();teach=false;state.value="Rule saved"},enabled=word.isNotBlank() && phrase.isNotBlank() && '=' !in word && '\n' !in word && '\n' !in phrase){Text("Save rule")}
                                }
                            }else Text("Edit custom phrases in Cameras")
                        }}
                    }}
                }
            }else{
            var other by remember { mutableStateOf(false) }
            Row {
                FilterChip(!other, { other=false }, { Text("Tapo") })
                FilterChip(other, { other=true }, { Text(tr("Other apps","மற்ற செயலிகள்")) })
            }
            if (other) OtherCameras(ta) else {
            GuideButton(ta,8)
            toggle("allow:$TAPO",tr("Enable Tapo","Tapo அறிவிப்புகள்"))
            toggle("tapoHealth",tr("Camera health alerts • supported English status text", "கேமரா நிலை • ஆதரிக்கப்படும் ஆங்கில அறிவிப்புகள்"))
            routing(TAPO)
            var count by remember{mutableIntStateOf(prefs.getInt("count",3))}
            val candidate by found.collectAsState()
            var deleting by remember{mutableStateOf(false)}
            TextButton({
                val next=count
                prefs.edit().putInt("count",next+1).putString("name$next",candidate).apply()
                count=next+1; slot=next; found.value=""
            }){Text("+ Camera $candidate")}
            Row(Modifier.horizontalScroll(rememberScrollState())){
                repeat(count){i->FilterChip(slot==i,{slot=i},{Text(prefs.getString("alias$i","").orEmpty().ifBlank{tr("Camera","கேமரா")+" ${i+1}"})})}
            }
            if(count>0)key(slot,count){
                TextButton({deleting=true}){Text(tr("Delete camera","கேமராவை நீக்கு")+" ${slot+1}")}
                if(deleting)AlertDialog(onDismissRequest={deleting=false},title={Text(tr("Remove from Announcer only?","அறிவிப்பானிலிருந்து மட்டும் நீக்கவா?")+" ${slot+1}")},
                    dismissButton={TextButton({deleting=false}){Text(tr("Cancel","ரத்து"))}},
                    confirmButton={TextButton({
                        val saved=prefs.all
                        val edit=prefs.edit()
                        for(i in slot until count){
                            cameraKeys(i).zip(cameraKeys(i+1)).forEach{(target,source)->
                                when(val v=if(i+1<count)saved[source] else null){
                                    is String->edit.putString(target,v)
                                    is Int->edit.putInt(target,v)
                                    is Boolean->edit.putBoolean(target,v)
                                    else->edit.remove(target)
                                }
                            }
                        }
                        edit.putInt("count",count-1).apply()
                        deleting=false;slot=0;count--
                    }){Text(tr("Delete","நீக்கு"))}})
                input("name$slot",tr("Exact Tapo camera name","Tapo கேமரா பெயர்"))
                input("alias$slot",tr("Spoken name (optional)","வாசிக்கும் பெயர் (விருப்பம்)"))
                toggle("enabled$slot",tr("Monitor this camera","இந்த கேமரா அறிவிப்புகள்"),true)
                var delay by remember{mutableIntStateOf(prefs.getInt("delay$slot",30))}
                Text(tr("Repeat delay","இடைவெளி")+" • $delay s")
                Slider(delay.toFloat(),{delay=it.toInt();prefs.edit().putInt("delay$slot",delay).apply()},valueRange=5f..180f,steps=34)
                GuideButton(ta,9)
                Event.entries.forEach{e->Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
                    toggle("$slot$e",tr(e.en,e.ta),e==Event.PERSON)
                    toggle("nightPass$slot$e",tr("Allow during quiet hours","அமைதி நேரத்திலும் அனுமதி"))
                    var edit by remember{mutableStateOf(false)}
                    Row{TextButton({state.value=speaker.say(slot,e)}){Text(tr("Test","சோதனை"))};TextButton({edit=!edit}){Text(tr("Custom phrase","மாற்று வாக்கியம்"))}}
                    if(edit){input("custom$slot${e}true","தமிழ் வாக்கியம்");input("custom$slot${e}false","English phrase")}
                }}}
            }
            }
            }
            Text("Rameshprathap R – RP Ideas")
        }}
    }

    @Composable private fun OtherCameras(ta: Boolean) {
        fun tr(en:String, tamil:String) = if (ta) tamil else en
        GuideButton(ta,12)
        Text(tr("Enable your camera app in Apps first. Select it below.", "முதலில் செயலிகள் பகுதியில் கேமரா செயலியை இயக்கி இங்கே தேர்ந்தெடுக்கவும்."))
        var selected by remember { mutableStateOf("") }
        prefs.all.filter { it.key.startsWith("allow:") && it.value == true }.keys.sorted().forEach { key ->
            val pkg = key.removePrefix("allow:")
            if (pkg != TAPO && isCamera(pkg)) FilterChip(selected == pkg, { selected = pkg }, {
                Text("${prefs.getString("label:$pkg", pkg)} • $pkg")
            })
        }
        var find by remember { mutableStateOf("") }
        OutlinedTextField(find,{find=it},label={Text(tr("Find enabled camera app by name","இயக்கப்பட்ட கேமரா செயலியைத் தேடு"))})
        if(find.isNotBlank()) prefs.all.filter { it.key.startsWith("allow:") && it.value==true }.keys.forEach { k ->
            val pkg=k.removePrefix("allow:")
            val name=prefs.getString("label:$pkg",pkg).orEmpty()
            if(!isCamera(pkg) && name.contains(find.trim(),true)) {
                OutlinedButton({selected=pkg;find=""}){Text("$name • $pkg")}
            }
        }
        if (selected.isEmpty()) return
        key(selected) {
            val pkg = selected
            Text(prefs.getString("label:$pkg",pkg).orEmpty(),style=MaterialTheme.typography.titleLarge)
            var active by remember {mutableStateOf(isCamera(pkg))}
            Text(tr("Camera mode replaces normal reading. Turn on to learn; turn off to restore normal reading.","கேமரா முறை வழக்கமான வாசிப்பை மாற்றும். கற்க இயக்கவும். அணைத்தால் வழக்கமான வாசிப்பு திரும்பும்."))
            Switch(active,{active=it;prefs.edit().putBoolean("cameraOnly:$pkg",it).apply()})
            val ruleKey = "cameraRules:$pkg"
            var rules by remember { mutableStateOf(prefs.getString(ruleKey, "").orEmpty()) }
            var title by remember { mutableStateOf("") }
            var body by remember { mutableStateOf("") }
            if(active) {
                Text(tr("Start announcements, then trigger the camera. Only use trusted camera apps.","வாசிப்பை இயக்கி கேமரா அறிவிப்பை வரச் செய்யவும். நம்பகமான கேமரா செயலிகள் மட்டும்."))
                LearnPanel(pkg,ta,{line ->
                    val updated="$line\n$rules".trimEnd()
                    if(updated.length>8000) false else {
                        rules=updated;prefs.edit().putString(ruleKey,rules).apply();true
                    }
                },{state.value=speaker.speak(it,prefs.getBoolean("speech",true))})
            }
            Text(tr("One exact rule per line: title | message | spoken phrase. First match wins.","வரிக்கு ஒரு விதி: தலைப்பு | செய்தி | வாசகம். முதல் பொருத்தம் மட்டும்."))
            Text(tr("Gate | Person detected | Someone at the gate", "Gate | Person detected | வாசலில் ஒருவர்"))
            OutlinedTextField(rules, {
                rules = it.take(8000)
                prefs.edit().putString(ruleKey, rules).apply()
            }, Modifier.fillMaxWidth(), minLines=3, label={Text(tr("Camera rules", "கேமரா விதிகள்"))})
            Text(tr("When enabled, replaces ordinary reading and family rules. Unmatched alerts are silent. Keep original alerts on.", "இயக்கினால் வழக்கமான வாசிப்பு, குடும்ப விதிகளுக்குப் பதில் இவை பொருந்தும். பொருந்தாதவை வாசிக்கப்படாது. அசல் அறிவிப்புகளை இயக்கி வைக்கவும்."))
            Text(Signal.entries.joinToString(" • "){"@${it.name}: ${if(ta)it.ta else it.en}"})
            toggle("cameraLocked:$pkg",tr("Speak while locked with screen off", "பூட்டித் திரை அணைந்தாலும் வாசி"))
            routing(pkg)
            OutlinedTextField(title,{title=it},label={Text(tr("Test title", "சோதனைத் தலைப்பு"))})
            OutlinedTextField(body,{body=it},label={Text(tr("Test message", "சோதனைச் செய்தி"))})
            val result = cameraPhrase(rules,title,body)
            Text(result ?: tr("No exact match", "பொருத்தம் இல்லை"))
            Button({ result?.let { state.value=speaker.speak(it,prefs.getBoolean("speech",true)) } }, enabled=result!=null) {
                Text(tr("Preview phrase", "மாதிரி வாசிப்பு"))
            }
        }
    }

    @Composable private fun Health(ta:Boolean) {
        fun tr(en:String,tm:String)=if(ta)tm else en
        var result by remember {mutableStateOf("")}
        OutlinedButton({
            reconnect()
            val audio=getSystemService(android.media.AudioManager::class.java)
            val power=getSystemService(android.os.PowerManager::class.java)
            val nm=getSystemService(android.app.NotificationManager::class.java)
            val enabled=prefs.all.filter {it.key.startsWith("allow:") && it.value==true}.keys.map{it.removePrefix("allow:")}
            fun check(name:String,ok:Boolean)="${if(ok) "✓" else "—"} $name"
            val night=prefs.getBoolean("night",false) && quiet(java.time.LocalTime.now().hour,prefs.getInt("start",22),prefs.getInt("end",6))
            result=listOf(check(tr("Access","அணுகல்"),granted),check(tr("Connected","இணைப்பு"),connected.value),
                check(tr("Started","இயக்கம்"),prefs.getBoolean("on",false)),speaker.voiceStatus(),
                check(tr("Media volume","ஊடக ஒலி"),audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)>0 && prefs.getFloat("volume",1f)>0),
                check(tr("Notification permission","அறிவிப்பு அனுமதி"),nm.areNotificationsEnabled()),
                check(tr("Battery exemption","மின்சாரக் கட்டுப்பாடு விலக்கு"),power.isIgnoringBatteryOptimizations(packageName)),
                check(tr("DND off","DND அணைந்துள்ளது"),nm.currentInterruptionFilter==android.app.NotificationManager.INTERRUPTION_FILTER_ALL),
                check(tr("Outside quiet hours","அமைதி நேரமல்ல"),!night),check(tr("Not muted","தற்காலிக அமைதி இல்லை"),prefs.getLong("mute",0)<=System.currentTimeMillis()),
                "${tr("Enabled apps","செயலிகள்")}: ${enabled.size}","${tr("Screen off profile","திரை அணைந்தால்")}: ${enabled.count{profile(it)==0}}",
                tr("— means unavailable or off. Check Apps → Configure for lock rules.","— இல்லை அல்லது அணைந்துள்ளது. பூட்டு விதிகளுக்கு செயலிகள் → அமைப்புகள் பார்க்கவும்.")).joinToString("\n")
        }){Text(tr("Check everything","அனைத்தையும் சோதிக்கவும்"))}
        if(result.isNotBlank()) {
            Text(result)
            listOf("TTS" to "com.android.settings.TTS_SETTINGS",tr("Sound","ஒலி") to Settings.ACTION_SOUND_SETTINGS,
                tr("Battery","மின்கலம்") to Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
                tr("App settings","செயலி அமைப்புகள்") to Settings.ACTION_APPLICATION_DETAILS_SETTINGS).forEach { (name,action)->
                TextButton({runCatching {startActivity(Intent(action).apply {if(action==Settings.ACTION_APPLICATION_DETAILS_SETTINGS)data=android.net.Uri.parse("package:$packageName")})}.onFailure{state.value="Open Android Settings"}}){Text(name)}
            }
            TextButton({result=""}){Text(tr("Close","மூடு"))}
        }
    }
}
