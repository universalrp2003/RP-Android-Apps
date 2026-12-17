package com.universalrp.smartvision

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.*
import java.util.concurrent.Executors

private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
private val model by lazy { CactusEngine() }
private val tamil = compositionLocalOf { false }
@Composable fun tr(en:String, ta:String) = if(tamil.current) ta else en
private val words = "basket:கூடை,plastic basket:பிளாஸ்டிக் கூடை,desk:மேசை,monitor:திரை,glasses:கண்ணாடி,shoe:காலணி,slipper:செருப்பு,sandal:செருப்பு,framed picture:சட்டமிட்ட படம்,picture frame:படச்சட்டம்,trophy:கோப்பை,toy:பொம்மை,document:ஆவணம்,photo:புகைப்படம்,traffic light:போக்குவரத்து விளக்கு,dining table:உணவு மேசை,potted plant:தொட்டிச் செடி,vase:பூச்சாடி,keyboard:விசைப்பலகை,mouse:சுட்டி,remote:தொலை இயக்கி,bench:இருக்கை,handbag:கைப்பை,suitcase:பயணப்பெட்டி,train station:ரயில் நிலையம்,elephant:யானை,horse:குதிரை,sheep:செம்மறியாடு,orange:ஆரஞ்சு,carrot:கேரட்,spoon:கரண்டி,refrigerator:குளிர்சாதனப் பெட்டி,sink:தொட்டி,wooden cabinet:மர அலமாரி,wooden floor:மரத்தரை,tiled floor:ஓட்டுத் தரை,carpet:தரைவிரிப்பு,leg:கால்,foot:பாதம்,hand:கை,face:முகம்,cellphone:கைபேசி,backpack:முதுகுப்பை,umbrella:குடை,banana:வாழைப்பழம்,apple:ஆப்பிள்,bowl:கிண்ணம்,truck:சரக்கு வண்டி,motorcycle:இருசக்கர வாகனம்,light fixture:விளக்கு,light:விளக்கு,air conditioner:குளிர்சாதனம்,fan:மின்விசிறி,sofa:சோபா,couch:சோபா,paper:காகிதம்,fabric:துணி,floral pattern:மலர் வடிவம்,blanket:போர்வை,rug:விரிப்பு,plant:செடி,floor:தரை,painting:ஓவியம்,blinds:திரைச்சீலை,curtain:திரைச்சீலை,wardrobe:அலமாரி,cabinet:அலமாரி,pillow:தலையணை,mirror:கண்ணாடி,television:தொலைக்காட்சி,tv:தொலைக்காட்சி,remote control:தொலை இயக்கி,clothes:ஆடைகள்,shelf:தட்டு,mattress:மெத்தை,ceiling:மேற்கூரை,dog:நாய்,cat:பூனை,cow:மாடு,bird:பறவை,car:கார்,person:மனிதர்,man:ஆண்,woman:பெண்,child:குழந்தை,chair:நாற்காலி,table:மேசை,bottle:பாட்டில்,water bottle:தண்ணீர் பாட்டில்,book:புத்தகம்,phone:கைபேசி,cell phone:கைபேசி,mobile phone:கைபேசி,tree:மரம்,flower:பூ,door:கதவு,window:சாளரம்,cup:கோப்பை,bag:பை,bed:படுக்கை,computer:கணினி,laptop:மடிக்கணினி,bus:பேருந்து,bicycle:மிதிவண்டி,train:ரயில்,road:சாலை,house:வீடு,wall:சுவர்,screen:திரை,sky:வானம்,clock:கடிகாரம்".split(',').associate { it.substringBefore(':') to it.substringAfter(':') }
internal fun name(s:String,ta:Boolean)=if(ta) words[s.lowercase()] ?: s else s
private fun Bitmap.limit(edge:Int):Bitmap {
    val k=minOf(1f,edge.toFloat()/maxOf(width,height))
    return Bitmap.createScaledBitmap(this,(width*k).toInt().coerceAtLeast(1),(height*k).toInt().coerceAtLeast(1),true)
}
private fun analyse(image:Bitmap):MirageJson.MirageResult {
    val b=image.limit(640); val pixels=IntArray(b.width*b.height)
    b.getPixels(pixels,0,b.width,0,0,b.width,b.height)
    val bytes=ByteArray(pixels.size*3){ (pixels[it/3] ushr (16-it%3*8)).toByte() }
    val options="""{"sections":["scene","objects","text"],"fields":["bbox","score","mask"],"mask_format":"polygons","conf":0.3,"max_objects":20,"max_tokens":256}"""
    return MirageJson.parse(model.describe(bytes,b.width,b.height,options,"en") ?: error("Inference failed"))
}
class MainActivity:androidx.fragment.app.FragmentActivity(){
    private val local by lazy { Speech(applicationContext) }
    private var mic:Job?=null
    private var previous=""
    private fun stopSpeech(){local.stop();voice?.stop()}
    private var light by mutableStateOf(false)
    private var black by mutableStateOf(false)
    private var large by mutableStateOf(false)
    private var accent by mutableIntStateOf(0)
    private var locked by mutableStateOf(false)
    private fun unlock(enable:Boolean=false){
        val prompt=androidx.biometric.BiometricPrompt(this,object:androidx.biometric.BiometricPrompt.AuthenticationCallback(){
            override fun onAuthenticationSucceeded(result:androidx.biometric.BiometricPrompt.AuthenticationResult){
                if(enable) prefs.edit().putBoolean("lock",true).apply()
                locked=false
            }
            override fun onAuthenticationError(code:Int,msg:CharSequence){Toast.makeText(this@MainActivity,msg,android.widget.Toast.LENGTH_SHORT).show()}
        })
        prompt.authenticate(androidx.biometric.BiometricPrompt.PromptInfo.Builder().setTitle("RP Smart Vision AI").setNegativeButtonText("Cancel").build())
    }
    private var voice:TextToSpeech?=null
    private var available by mutableStateOf(false)
    private val prefs by lazy { getSharedPreferences("vision",0) }
    override fun onCreate(savedInstanceState:android.os.Bundle?){
        super.onCreate(savedInstanceState)
        voice=TextToSpeech(this){ available=it==TextToSpeech.SUCCESS }
        black=prefs.getBoolean("black",false);large=prefs.getBoolean("large",false);accent=prefs.getInt("accent",0);light=prefs.getBoolean("light",false);locked=prefs.getBoolean("lock",false)
        setContent {
            var ta by remember { mutableStateOf(prefs.getBoolean("ta",false)) }
            val density=androidx.compose.ui.platform.LocalDensity.current
            val tone=if(light) listOf(0xff006954,0xff004ca1,0xff863f00) else listOf(0xff68ecc2,0xff94caff,0xffffba74)
            MaterialTheme(colorScheme=if(light) lightColorScheme(primary=Color(tone[accent])) else darkColorScheme(primary=Color(tone[accent]),onPrimary=Color(0xff003829),background=if(black) Color.Black else Color(0xff07171b),surface=Color(0xff10272c))){
                CompositionLocalProvider(tamil provides ta, androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density,if(large) maxOf(1.25f,density.fontScale) else density.fontScale)){ Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
                    if(locked) { LaunchedEffect(Unit){unlock()}; Box(contentAlignment=Alignment.Center){Button({unlock()}){Text("Unlock / திற")}} }
                    else Vision(ta){ ta=!ta; prefs.edit().putBoolean("ta",ta).apply() }
                } }
            }
        }
    }
    override fun onStop(){stopSpeech();mic?.cancel();mic=null;locked=prefs.getBoolean("lock",false);super.onStop()}
    override fun onDestroy(){local.close();voice?.shutdown();super.onDestroy()}
    private fun say(text:String,ta:Boolean,rate:Float){
        stopSpeech();previous=text
        val id=prefs.getString("voice$ta","system")?.takeIf{it==defaultVoice(ta)&&com.universalrp.smartvision.tts.SherpaVoiceManager.isInstalled(this,it)}?:"system"
        if(id!="system"){local.speak(id,text,rate);return}
        val t=voice ?: return
        val v=if(available) t.voices?.filter { !it.isNetworkConnectionRequired && it.locale.language==(if(ta) "ta" else "en") && "notInstalled" !in it.features.orEmpty() }?.maxByOrNull { it.quality } else null
        if(v==null || t.setVoice(v)!=TextToSpeech.SUCCESS){
            Toast.makeText(this,if(ta) "சாதனத்தில் தமிழ் குரல் தேவை" else "Install an offline English voice in Android speech settings",Toast.LENGTH_LONG).show();return
        }
        t.setPitch(prefs.getFloat("pitch",1f));t.setSpeechRate(rate);t.speak(text.take(3900),TextToSpeech.QUEUE_FLUSH,null,"vision")
    }
    private fun photo(uri:Uri):Bitmap {
        if(android.os.Build.VERSION.SDK_INT>=28) try {
            return android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(contentResolver,uri)){ decoder,info,_->
                decoder.allocator=android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(sampling(maxOf(info.size.width,info.size.height)))
            }.copy(Bitmap.Config.ARGB_8888,false)
        } catch(_:Exception) { /* Some providers expose streams only. */ }

        fun input()=requireNotNull(contentResolver.openInputStream(uri))
        val opts=BitmapFactory.Options().apply {inSampleSize=1;inJustDecodeBounds=true}
        input().use { BitmapFactory.decodeStream(it,null,opts) }
        opts.inSampleSize=sampling(maxOf(opts.outWidth,opts.outHeight))
        opts.inJustDecodeBounds=false
        val b=requireNotNull(input().use { BitmapFactory.decodeStream(it,null,opts) })
        val exif=runCatching { input().use { ExifInterface(it) } }.getOrNull() ?: return b
        val m=Matrix().apply { if(exif.isFlipped) postScale(-1f,1f);postRotate(exif.rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(b,0,0,b.width,b.height,m,true)
    }
    @Composable private fun Vision(ta:Boolean,language:()->Unit){
        val detector=remember { Detection(applicationContext) }
        val needsSpeechPack=!whisper().exists()
        var collection by remember{mutableStateOf(false)}
        var pitch by remember{mutableFloatStateOf(prefs.getFloat("pitch",1f))}
        var point by remember{mutableStateOf(androidx.compose.ui.geometry.Offset(.5f,.5f))}
        var region by remember{mutableStateOf<Bitmap?>(null)}
        var selectedArea by remember{mutableStateOf(false)}
        var heard by remember{mutableStateOf("")}
        var capturing by remember{mutableStateOf(false)}
        val shot=remember{androidx.camera.core.ImageCapture.Builder().build()}
        val memory=remember{Memory(this)}
        var tool by remember{mutableStateOf<Tool?>(null)}
        var simple by remember{mutableStateOf(prefs.getBoolean("simple",false))}
        var askBusy by remember{mutableStateOf(false)}
        var downloads by remember{mutableStateOf(false)}
        var models by remember{mutableStateOf(false)}
        var hint by remember{mutableStateOf("")}
        val pages=remember{mutableStateListOf<String>()}
        var lastPage by remember{mutableStateOf("")}
        var resumeReader by remember{mutableStateOf(false)}
        var expanded by remember{mutableStateOf(false)}
        var mode by remember { mutableIntStateOf(prefs.getInt("engine",2)) }
        var focus by remember { mutableStateOf(false) }
        var scanCode by remember {mutableStateOf(false)}
        var page by remember {mutableStateOf(false)}
        var code by remember {mutableStateOf("")}
        var label by remember {mutableStateOf("")}
        var personal by remember {mutableStateOf("")}
        var timing by remember {mutableStateOf("")}
        var teach by remember {mutableStateOf(false)}
        var eco by remember {mutableStateOf(prefs.getBoolean("eco",true))}
        var voices by remember { mutableStateOf(false) }
        var studio by remember { mutableStateOf(false) }
        var photos by remember { mutableStateOf<List<Pair<Uri,String>>?>(null) }
        var threshold by remember { mutableFloatStateOf(prefs.getFloat("conf4",.50f)) }
        var zoom by remember { mutableFloatStateOf(0f) }
        var interval by remember { mutableFloatStateOf(prefs.getFloat("gap",7f)) }
        var concise by remember { mutableStateOf(true) }
        var history by remember { mutableStateOf(false) }
        var ready by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf("") }
        var live by remember { mutableStateOf(false) }
        var front by remember { mutableStateOf(false) }
        var torch by remember { mutableStateOf(false) }
        var camera by remember { mutableStateOf<Camera?>(null) }
        var still by remember { mutableStateOf<Bitmap?>(null) }
        var frame by remember { mutableStateOf<Bitmap?>(null) }
        var result by remember { mutableStateOf(MirageJson.empty()) }
        var query by remember { mutableStateOf("") }
        var auto by remember { mutableStateOf(false) }
        var slow by remember { mutableStateOf(true) }
        var rate by remember(ta) { mutableFloatStateOf(prefs.getFloat("speed$ta",1f)) }
        var masks by remember { mutableStateOf(false) }
        var ocr by remember { mutableStateOf(false) }
        var guide by remember { mutableStateOf(!prefs.getBoolean("seen5",false)) }
        val preview=remember {PreviewView(this).apply { implementationMode=PreviewView.ImplementationMode.COMPATIBLE }}
        val scope=rememberCoroutineScope()
        val clip=LocalClipboardManager.current
        fun load(uri:Uri){ scope.launch {
            live=false;error="";result=MirageJson.empty();frame=null;still=null
            try{still=withContext(Dispatchers.IO){photo(uri)}}catch(_:Exception){error="Cannot read image · படம் திறக்கவில்லை"}
        }}
        val open=rememberLauncherForActivityResult(OpenDocument()){uri->uri?.let{load(it)}}
        val library=rememberLauncherForActivityResult(RequestMultiplePermissions()){grants->
            if(grants.values.any{it}) scope.launch {photos=withContext(Dispatchers.IO){runCatching{recentPhotos()}.getOrDefault(emptyList())}}
            else open.launch(arrayOf("image/*"))
        }
        photos?.let { list->AlertDialog({photos=null},title={Text(tr("Recent photos","சமீபத்திய படங்கள்"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
            if(list.isEmpty()) Text(tr("No accessible images","படங்கள் இல்லை"))
            list.forEach{ (uri,label)->TextButton({photos=null;load(uri)}){Text(label)} }
        }},confirmButton={TextButton({photos=null}){Text(tr("Close","மூடு"))}}) }
        val permission=rememberLauncherForActivityResult(RequestPermission()){ok-> live=ok;if(!ok) error="Camera denied · கேமரா அனுமதி இல்லை" }
        LaunchedEffect(Unit){
            try{withContext(worker){ if(model.modelsLoaded() and 4 == 0){model.setThreads(3);check(model.load(assets.open("mirage.cact").use{it.readBytes()})>=0)};check(model.modelsLoaded() and 4 != 0) };ready=true}
            catch(_:Throwable){error="Model unavailable · ARM64 required"}
        }
        DisposableEffect(live,front){
            var bound:ProcessCameraProvider?=null;var active=true
            if(live){val future=ProcessCameraProvider.getInstance(this@MainActivity)
                future.addListener({if(active) try{
                    val provider=future.get();bound=provider
                    val feed=Preview.Builder().build().also{it.setSurfaceProvider(preview.surfaceProvider)}
                    camera=provider.bindToLifecycle(this@MainActivity,if(front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,feed,shot)
                }catch(_:Exception){error="Camera unavailable · கேமரா இல்லை"}},androidx.core.content.ContextCompat.getMainExecutor(this@MainActivity))
            }
            onDispose { active=false;bound?.unbindAll();camera=null;torch=false;stopSpeech() }
        }
        fun readShot(b:Bitmap,resume:Boolean,select:Boolean=false){
            if(capturing)return
            capturing=true
            fun finish(source:Bitmap){scope.launch{
                try{
                    if(select){if(tool==Tool.READER && capturing){region=source;still=source;live=false;page=false};return@launch}
                    selectedArea=false
                    
                    if(tool==Tool.READER && capturing){still=source;region=null;live=false;page=false;hint="";resumeReader=resume;ocr=true}
                }finally{capturing=false}
            }}
            if(live && camera!=null)captureText(shot,androidx.core.content.ContextCompat.getMainExecutor(this)){finish(it?:b)} else finish(b)
        }
        fun description(r:MirageJson.MirageResult):String {
            val matches=r.objects.filter{target(it.name,query)||target(name(it.name,true),query)}
            if(matches.isEmpty() && tool==Tool.FIND){
                val candidate=r.objects.firstOrNull{possibleBin(it.name,query)}
                if(candidate!=null){val x=(candidate.box[0]+candidate.box[2])/2
                    return if(ta)"${if(x<333)"இடதில்" else if(x>667)"வலதில்" else "நடுவில்"} கூடை தெரிகிறது. குப்பைத்தொட்டியாக இருக்கலாம்." else "Basket on the ${if(x<333)"left" else if(x>667)"right" else "centre"}. Possibly a bin."}
            }
            if(matches.isEmpty() && tool==Tool.FIND && personal.isNotBlank())return if(ta)"$personal இருக்கலாம்" else "Possible match: $personal"
            val groups=matches.groupBy{it.name.lowercase()}
            val labels=groups.entries.take(5).joinToString(". "){(key,items)->
                val positions=items.groupingBy{o->val x=(o.box[0]+o.box[2])/2
                    when{x<333->if(ta)"இடப்பக்கத்தில் உள்ளது" else "left";x>667->if(ta)"வலப்பக்கத்தில் உள்ளது" else "right";else->if(ta)"நடுவில்" else "centre"}}.eachCount()
                "${name(key,ta)} ${items.size}: "+positions.entries.joinToString { (pos,n)->if(items.size>1) "$pos $n" else pos }
            }
            if(tool==Tool.PEOPLE && matches.isEmpty()) return if(ta) "நபர் கண்டறியப்படவில்லை" else "No person detected"
            return listOf(if(!concise && !ta && query.isBlank()) r.sceneSummary else "",labels.ifBlank { if(ta) "கண்டறியப்படவில்லை" else if(query.isBlank()) "No object above ${(threshold*100).toInt()}%. Try 35% or switch detector." else "No match detected" }).filter{it.isNotBlank()}.joinToString(". ")
        }
        LaunchedEffect(ready,live,front,still,camera,ta,threshold,auto,mode,focus,scanCode,page,eco,tool,askBusy,if(live)null else query){
            result=MirageJson.empty();frame=null
            if(!ready) return@LaunchedEffect
            var last=0L;var spoken="";var pending="";var stable=0;var before="";var idle=0;val started=android.os.SystemClock.elapsedRealtime()
            personal=""
            do {
                while(!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) delay(500)
                val b=if(live && camera!=null) preview.bitmap?.limit(960) else if(!live) still else null
                var battery=100
                if(b!=null) try{
                    val start=android.os.SystemClock.elapsedRealtime()
                    val fp=fingerprint(b)
                    idle=if(difference(fp,before)<1.4) idle+1 else 0;before=fp
                    if(live && start-started>600000){live=false;error="Camera paused • 10 min";break}
                    if(live && page && tool==Tool.READER){
                        if(lastPage.isNotEmpty() && difference(fp,lastPage)<3.5){frame=b;hint=if(ta)"அடுத்த உரையைக் காட்டவும்" else "Show different text";delay(800);continue}
                        frame=b
                        val paper=detectSheet(b).first()!=androidx.compose.ui.geometry.Offset.Zero
                        val tip=guidance(b,ta,idle>=2,paper)
                        if(tip.isEmpty() && (paper || withContext(worker){analyse(b).texts.any{it.string.length>=3}})){
                            lastPage=fp;readShot(b,true);break
                        }
                        hint=tip.ifBlank{if(ta)"உரையை அருகில் காட்டவும்" else "Bring text closer"}
                        if(hint!=spoken && start-last>3500){say(hint,ta,rate);spoken=hint;last=start}
                        delay(900);continue
                    }
                    if(tool==Tool.ASK && askBusy){frame=b;break}
                    if(tool in listOf(Tool.COLOR,Tool.MAGNIFY,Tool.READER)){frame=b;delay(350);continue}
                    if(live && tool!=Tool.FIND && eco && idle>3 && idle%5!=0 && !scanCode && !page){delay(850);continue}
                    if(scanCode){
                        val found=withContext(worker){barcode(b)}
                        if(found.isNotEmpty()){code=found;frame=b;scanCode=false;if(live){still=b;live=false};break}
                    }
                    if(tool==Tool.QR){frame=b;delay(450);continue}
                    personal=if(tool==Tool.TEACH || tool==Tool.FIND) withContext(worker){memory.match(b,query,tool==Tool.FIND && query.isNotBlank())} else ""
                    if(tool==Tool.TEACH){frame=b;delay(750);continue}
                    val raw=withContext(worker){
                        val first=if(mode==1) MirageJson.empty() else analyse(b)
                        if(mode==0) first else first.copy(objects=combine(first.objects,detector.detect(b),mode==3))
                    }
                    val r=raw.copy(objects=raw.objects.filter{(tool!=Tool.PEOPLE || it.name.equals("person",true)) && it.score>=threshold && (it.name!="toy" || it.score>.78) && (!focus||matchesCenter(it.box))}.sortedByDescending{it.score}.take(if(focus) 1 else 30))
                    battery=(getSystemService(BATTERY_SERVICE) as android.os.BatteryManager).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
                    timing="${android.os.SystemClock.elapsedRealtime()-start} ms • $battery% • ${android.os.Debug.getPss()/1024} MB"
                    result=r;frame=b
                    if(tool==Tool.PEOPLE){
                        val edge=r.objects.any{it.box[0]<20 || it.box[2]>980 || it.box[1]<20}
                        hint=guidance(b,ta,!live||idle>0,false).ifBlank{if(edge) (if(ta) "சற்று பின்னால் செல்லவும்" else "Subject near edge • step back") else ""}
                    }
                    val signature=if(tool==Tool.FIND && personal.isNotBlank())personal else r.objects.filter{target(it.name,query)||target(name(it.name,true),query)||possibleBin(it.name,query)}.take(3).map{it.name+((it.box[0]+it.box[2])/667).toInt()}.sorted().joinToString()
                    if(signature==pending) stable++ else {stable=1;pending=signature}
                    if(auto && stable>=2 && signature!=spoken && android.os.SystemClock.elapsedRealtime()-last>interval*1000 && !local.busy && voice?.isSpeaking!=true && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)){
                        if(query.isNotBlank() && signature.isNotBlank()) (getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator).vibrate(android.os.VibrationEffect.createOneShot(100,120))
                        say(if(signature.isEmpty() && query.isNotBlank()) if(ta) "இப்போது தெரியவில்லை" else "No longer detected" else description(r)+". "+hint,ta,rate)
                        spoken=signature
                        last=android.os.SystemClock.elapsedRealtime()
                    }
                }catch(e:CancellationException){throw e}catch(_:LinkageError){mode=0;error="Detector unavailable • Mirage";break}catch(_:Exception){error="Analysis failed · மீண்டும் முயற்சிக்கவும்";break}
                val hot=android.os.Build.VERSION.SDK_INT>=29 && (getSystemService(POWER_SERVICE) as android.os.PowerManager).currentThermalStatus>=android.os.PowerManager.THERMAL_STATUS_MODERATE
                delay(if(hot || battery in 1..15) 5000 else if(slow) 1800 else 450)
            }while(live)
        }
        val summary=description(result)
        if(code.isNotBlank()){
            val key="product:"+java.security.MessageDigest.getInstance("SHA-256").digest(code.toByteArray()).joinToString(""){"%02x".format(it)}
            var product by remember(code){mutableStateOf(prefs.getString(key,"").orEmpty())}
            AlertDialog({code=""},title={Text("QR / Barcode")},text={Column(Modifier.verticalScroll(rememberScrollState())){
                Text(code);OutlinedTextField(product,{product=it.take(100)},label={Text(tr("Product name","பொருள் பெயர்"))})
                TextButton({say(product.ifBlank{code},ta,rate)}){Text(tr("Speak","பேசு"))}
                TextButton({clip.setText(AnnotatedString(code))}){Text(tr("Copy","நகல்"))}
            }},confirmButton={TextButton({prefs.edit().putString(key,product).apply();code=""}){Text(tr("Save","சேமி"))}},dismissButton={TextButton({prefs.edit().remove(key).apply();code=""}){Text(tr("Delete","நீக்கு"))}})
        }
        if(collection){
            var revision by remember{mutableIntStateOf(0)}
            val groups=remember(revision){prefs.all.filterKeys{it.startsWith("vector:")}.keys.groupBy{prefs.getString(it,"").orEmpty()}}
            AlertDialog({collection=false},title={Text(tr("My objects","என் பொருட்கள்"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
                for((item,keys)in groups){Text("$item × ${keys.size}");Row{
                    TextButton({collection=false;tool=Tool.FIND;query=item;permission.launch(android.Manifest.permission.CAMERA)}){Text(tr("Find","தேடு"))}
                    TextButton({prefs.edit().also{e->keys.forEach{e.remove(it)}}.apply();revision++}){Text(tr("Delete","நீக்கு"))}
                }}
            }},confirmButton={TextButton({collection=false;tool=Tool.TEACH;permission.launch(android.Manifest.permission.CAMERA)}){Text(tr("Teach","கற்பி"))}})
        }
        if(teach) AlertDialog({teach=false},title={Text(tr("Remember this view","இந்தக் காட்சியை நினைவில் வை"))},text={Column{Text(tr("Centre the item. Save several angles under the same name. Stores MobileNet features, not photos. Matches are estimates.","ஒரே பெயரில் பல கோணங்களைச் சேர்க்கவும். படம் சேமிக்கப்படாது."));OutlinedTextField(label,{label=it.take(60)})}},confirmButton={TextButton({still?.let{val item=label;scope.launch{try{withContext(worker){memory.save(it,item)};personal=item}catch(_:Exception){error="Could not store example"}}};teach=false},enabled=label.isNotBlank()){Text(tr("Save","சேமி"))}},dismissButton={TextButton({val edit=prefs.edit();prefs.all.keys.filter{it.startsWith("example:")||it.startsWith("vector:")}.forEach{edit.remove(it)};edit.apply();personal="";teach=false}){Text(tr("Forget all","அழி"))}})
        val image=still
        val rgbSample=frame?.let{sample(it,point.x,point.y)}?:0;val colourName=colour(rgbSample,ta)
        val saveText=rememberLauncherForActivityResult(CreateDocument("text/plain")){uri->if(uri!=null) runCatching{contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(summary)}}}
        val command=rememberLauncherForActivityResult(RequestPermission()){ok->if(ok){
            auto=false;stopSpeech();mic?.cancel();error="Listening… / கேட்கிறது"
            mic=scope.launch { val raw=try{transcribe(this@MainActivity,ta){error="Processing…"}}catch(e:CancellationException){throw e}catch(_:Exception){""}
                error="";heard=heardOnce(raw);val cmd=heard.lowercase().trim().trimEnd('.','!','?')
                when {
                    cmd.isBlank()->error="Try again · மீண்டும் முயலவும்"
                    "stop" in cmd || "நிறுத்து" in cmd || "அமைதி" in cmd -> stopSpeech()
                    "repeat" in cmd || "மீண்டும்" in cmd || "மறுபடி" in cmd -> say(previous,ta,rate)
                    "color" in cmd || "colour" in cmd || "நிறம்" in cmd -> say(colourName,ta,rate)
                    "light" in cmd || "விளக்கு" in cmd -> {torch=!torch;camera?.cameraControl?.enableTorch(torch)}
                    "camera" in cmd || "கேமரா" in cmd -> front=!front
                    "read" in cmd || "படி" in cmd || "வாசி" in cmd -> {tool=Tool.READER;frame?.let{readShot(it,false)}}
                    "how many people" in cmd || "எத்தனை பேர்" in cmd -> {tool=Tool.PEOPLE;mode=1;query="";auto=true}
                    "எங்கே" in cmd || cmd.startsWith("where is ") -> {tool=Tool.FIND;query=cmd.removePrefix("என் ").removePrefix("where is ").removePrefix("my ").substringBefore("எங்கே").trim();auto=true}
                    cmd.startsWith("find ") || "தேடு" in cmd -> {tool=Tool.FIND;query=cmd.removePrefix("find ").replace("தேடு","").trim();auto=true}
                    else -> say(description(result),ta,rate)
                }
            }
        }}
        if(voices) Voices(ta,{say(if(ta) "வணக்கம். அறிவுக் கண்" else "Smart Vision is ready",ta,rate)},{stopSpeech()}){voices=false}
        if(studio && image!=null) Studio(image,result.objects){studio=false}
        region?.let{src->Region(src,{region=null}){crop->region=null;still=crop;selectedArea=true;ocr=true}}
        if(ocr && image!=null) ReadText(image,{text->say(text,text.any{it.code in 0xB80..0xBFF},rate)},{stopSpeech()},{local.busy||voice?.isSpeaking==true},tool==Tool.READER,pages,selectedArea){ocr=false;selectedArea=false;if(resumeReader){resumeReader=false;still=null;live=true;page=true}}
        if(downloads)Downloads{downloads=false}
        if(models) Models({models=false;voices=true}){models=false}
        fun home(){heard="";region=null;selectedArea=false;capturing=false;point=androidx.compose.ui.geometry.Offset(.5f,.5f);lastPage="";resumeReader=false;live=false;still=null;auto=false;page=false;scanCode=false;tool=null;query="";hint="";expanded=false;focus=false;error="";stopSpeech();mic?.cancel()}
        BackHandler(tool!=null){home()}
        Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){
                Text("RP Smart Vision AI",style=MaterialTheme.typography.titleLarge)
                Text(if(ready) "அறிவுக் கண்  •  LOCAL AI" else "Loading Mirage…",color=MaterialTheme.colorScheme.primary)
            };TextButton(language){Text(if(ta) "English" else "தமிழ்")};TextButton({guide=true}){Text(tr("Guide","உதவி"))}}
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
            if(history){val saved=prefs.getString("notes","").orEmpty();AlertDialog({history=false},title={Text(tr("Local notes","குறிப்புகள்"))},text={Text(saved,Modifier.verticalScroll(rememberScrollState()))},confirmButton={TextButton({prefs.edit().putString("notes",(summary+"\n\n"+saved).take(20000)).apply();history=false}){Text(tr("Save current","சேமி"))}},dismissButton={TextButton({prefs.edit().remove("notes").apply();history=false}){Text(tr("Clear","நீக்கு"))}})}
            if(tool==null) Home(simple,{simple=!simple;prefs.edit().putBoolean("simple",simple).apply()}){chosen->
                when(chosen){
                    Tool.LIBRARY->collection=true
                    Tool.NOTES->history=true
                    Tool.VOICE->voices=true
                    Tool.DOWNLOADS->{stopSpeech();downloads=true}
                    Tool.MODELS->{stopSpeech();models=true}
                    else->{
                        tool=chosen;mode=when(chosen){Tool.PEOPLE->1;Tool.CUT->0;else->prefs.getInt("engine",2)}
                        auto=chosen==Tool.PEOPLE;page=false;scanCode=chosen==Tool.QR
                        when(chosen){
                            Tool.PHOTO,Tool.CUT->open.launch(arrayOf("image/*"))
                            Tool.SETTINGS->expanded=true
                            Tool.ASSIST->if(needsSpeechPack){tool=null;downloads=true} else permission.launch(android.Manifest.permission.CAMERA)
                            else->permission.launch(android.Manifest.permission.CAMERA)
                        }
                    }
                }
            } else {
            Row(verticalAlignment=Alignment.CenterVertically){TextButton({home()}){Text(tr("← Home","← முகப்பு"))};tool?.let{Text(tr(it.en,it.ta),Modifier.weight(1f))};if(tool!=Tool.SETTINGS)TextButton({expanded=!expanded}){Text(tr("More","மேலும்"))}}
            if(tool!=Tool.SETTINGS){
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds().background(Color.Black,RoundedCornerShape(22.dp)),contentAlignment=Alignment.Center){
                if(live) AndroidView({preview},Modifier.fillMaxSize())
                else if(image!=null) Image(image.asImageBitmap(),null,Modifier.fillMaxSize())
                else Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(androidx.compose.ui.res.painterResource(R.drawable.eye),null,Modifier.size(108.dp),tint=Color.Unspecified);Text(tr("Choose a camera or photo","கேமரா அல்லது படம் தேர்வு செய்யவும்"),color=Color.White)}
                if(tool==Tool.COLOR)androidx.compose.foundation.Canvas(Modifier.fillMaxSize().pointerInput(Unit){detectTapGestures{point=androidx.compose.ui.geometry.Offset(it.x/size.width,it.y/size.height)}}){
                    val pos=androidx.compose.ui.geometry.Offset(point.x*size.width,point.y*size.height)
                    drawCircle(Color.Black,22f,pos);drawCircle(Color.White,18f,pos);drawCircle(Color(rgbSample),14f,pos)
                }
                if(focus) Box(Modifier.fillMaxSize(.5f).border(2.dp,Color.Yellow))
                if(tool !in listOf(Tool.READER,Tool.COLOR,Tool.QR,Tool.CUT,Tool.MAGNIFY,Tool.ASK)) frame?.let{b->AndroidView({OverlayView(it)},Modifier.fillMaxSize(),update={it.setResult(result.copy(objects=result.objects.filter{target(it.name,query)||target(name(it.name,true),query)||possibleBin(it.name,query)}.map{it.copy(name=name(it.name,ta))}),b.width,b.height,masks,false)})}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Button({error="";if(live){still=frame;live=false;page=false}else{page=false;scanCode=tool==Tool.QR;still=null;permission.launch(android.Manifest.permission.CAMERA)}},Modifier.weight(1f)){Text(if(live) tr("Freeze","நிறுத்து") else tr("Live camera","கேமரா"))}
                OutlinedButton({open.launch(arrayOf("image/*"))},Modifier.weight(1f)){Text(tr("Open image","படம் திற"))}
            }
            if(hint.isNotBlank()) Text(hint)
            Column(Modifier.weight(if(tool==Tool.ASK)1.25f else .56f).verticalScroll(rememberScrollState())){
                when(tool){
                    Tool.ASK->{
                        var chatting by remember { mutableStateOf(false) }
                        if(live && camera!=null) LiveChat(this@MainActivity,ta,{b->withContext(worker){combine(analyse(b).objects,detector.detect(b),false)}},{preview.bitmap?.limit(960)},
                            {s,t->say(s,t,rate)},{local.busy||voice?.isSpeaking==true},{stopSpeech()},
                            {chatting=it;if(it)auto=false},{askBusy=it})
                        if(!chatting) AskPanel(frame,still,{still=it;live=false},summary,{text,tamilVoice->say(text,tamilVoice,rate)},ta){askBusy=it}
                    }
                    Tool.READER->{
                        Row(Modifier.horizontalScroll(rememberScrollState())){
                        Button({frame?.let{readShot(it,false,true)}},enabled=frame!=null&&!capturing){Text(tr("Select area","பகுதி தேர்வு"))}
                        Button({frame?.let{readShot(it,false)}},enabled=frame!=null&&!capturing){Text(tr("Read now","இப்போது படி"))}
                        if(live)TextButton({page=!page;hint=""}){Text(tr("Auto","தானாக")+if(page)" ✓" else " ○")}
                        };ReaderOptions(prefs)}
                    Tool.MAGNIFY->{Text(tr("Magnification","பெரிதாக்கு"));Slider(zoom,{zoom=it;camera?.cameraControl?.setLinearZoom(it)});Button({tool=Tool.READER;page=live}){Text(tr("Read","படி"))}}
                    Tool.TEACH->{Text("≈ $personal");Button({teach=true},enabled=still!=null){Text(tr("Freeze or open photo • Teach","நிறுத்தி கற்பி"))}}
                    Tool.CUT->Button({studio=true},enabled=image!=null){Text(tr("Edit cutout","படம் வெட்டு"))}
                    Tool.COLOR->{Text(tr("Tap a colour","நிறத்தைத் தொடவும்"));Button({say(colourName,ta,rate)}){Text(colourName+" • #%06X".format(rgbSample and 0xffffff))}}
                    Tool.QR->Button({scanCode=true}){Text(tr("Scan code","குறியீடு தேடு"))}
                    Tool.ASSIST->{
                        if(heard.isNotBlank())Text(heard,color=MaterialTheme.colorScheme.primary)
                        if(frame!=null)Text(summary)
                        Button({say(summary,ta,rate)}){Text(tr("What is here?","இது என்ன?"))}
                        if(!needsSpeechPack)Button({command.launch(android.Manifest.permission.RECORD_AUDIO)}){Text(tr("Listen • 4 seconds","கேள் • 4 நொடிகள்"))}else Text(tr("Download Whisper in Voices","Whisper பதிவிறக்கவும்"))}
                    else->{
                        if(tool==Tool.FIND && query.isNotBlank())TextButton({label=query;query="";tool=Tool.TEACH}){Text(tr("Teach this item","இதை கற்பி"))}
                        if(tool==Tool.FIND)OutlinedTextField(query,{query=it},label={Text(tr("Find object","பொருள் தேடு"))})
                        if(frame!=null)Text(summary)
                        if(tool==Tool.FIND && query.isNotBlank()){
                            Row(Modifier.horizontalScroll(rememberScrollState())){result.objects.distinctBy{it.name}.take(6).forEach{o->TextButton({query=o.name}){Text(name(o.name,ta))}}}
                        }
                        Row{Button({say(summary,ta,rate)}){Text(tr("Speak","பேசு"))};if(live)TextButton({front=!front}){Text(tr("Flip","மாற்று"))};if(image!=null)TextButton({ocr=true}){Text(tr("Read text","உரை படி"))}}
                    }
                }
            }
            }
            if(expanded){
            if(tool==Tool.SETTINGS){
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Text(tr("Voice & downloads","குரல் மற்றும் பதிவிறக்கம்"),style=MaterialTheme.typography.titleLarge)
                    TextButton({voices=true}){Text(tr("Voices","குரல்கள்"))}
                    TextButton({downloads=true}){Text(tr("Downloads","பதிவிறக்கம்"))}
                    TextButton({models=true}){Text(tr("Manage models","மாதிரிகள்"))}
                    Text(tr("No automatic downloads. Internet permission is declared.","தானாக பதிவிறக்கம் இல்லை. இணைய அனுமதி உள்ளது."))
                    Text(tr("Voice speed","குரல் வேகம்"));Slider(rate,{rate=it;prefs.edit().putFloat("speed$ta",it).apply()},valueRange=.5f..1.6f)
                    Text(tr("Android pitch","குரல் சுருதி"));Slider(pitch,{pitch=it;prefs.edit().putFloat("pitch",it).apply()},valueRange=.6f..1.5f)
                    Text(tr("Reading","வாசிப்பு"),style=MaterialTheme.typography.titleLarge);ReaderOptions(prefs)
                    Text(tr("Camera","கேமரா"),style=MaterialTheme.typography.titleLarge)
                    TextButton({mode=(mode+1)%4;prefs.edit().putInt("engine",mode).apply()}){Text(listOf("Mirage","EfficientDet","Dual","Agreement")[mode])}
                    Text(tr("Confidence","நம்பிக்கை")+" ${(threshold*100).toInt()}%")
                    Slider(threshold,{threshold=it;prefs.edit().putFloat("conf4",it).apply()},valueRange=.3f.. .95f)
                    Text(tr("Announcement gap","இடைவெளி")+" ${interval.toInt()} s");Slider(interval,{interval=it;prefs.edit().putFloat("gap",it).apply()},valueRange=3f..30f)
                    TextButton({eco=!eco;prefs.edit().putBoolean("eco",eco).apply()}){Text(tr("Power saving","மின்சேமிப்பு")+if(eco)" ✓" else "")}
                    Performance()
                    Text(tr("Appearance & privacy","தோற்றம் மற்றும் தனியுரிமை"),style=MaterialTheme.typography.titleLarge)
                TextButton({light=!light;prefs.edit().putBoolean("light",light).apply()}){Text(tr("Light / dark","வெள்ளை / கருப்பு"))}
                TextButton({black=!black;light=false;prefs.edit().putBoolean("light",false).putBoolean("black",black).apply()}){Text("AMOLED")}
                TextButton({large=!large;prefs.edit().putBoolean("large",large).apply()}){Text(tr("Large text","பெரிய எழுத்து"))}
                TextButton({accent=(accent+1)%3;prefs.edit().putInt("accent",accent).apply()}){Text(tr("Accent colour","வண்ணம்"))}
                TextButton({if(prefs.getBoolean("lock",false)) prefs.edit().putBoolean("lock",false).apply() else unlock(true)}){Text(tr("Toggle biometric lock","உயிர்முறை பூட்டு மாற்று"))}
                TextButton({history=true}){Text(tr("Saved descriptions","சேமித்த விவரங்கள்"))}

                }
            }else{
            Row(Modifier.horizontalScroll(rememberScrollState())){
                TextButton({library.launch(when {android.os.Build.VERSION.SDK_INT>=34->arrayOf("android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VISUAL_USER_SELECTED");android.os.Build.VERSION.SDK_INT>=33->arrayOf("android.permission.READ_MEDIA_IMAGES");else->arrayOf("android.permission.READ_EXTERNAL_STORAGE")})}){Text(tr("Photos","படங்கள்"))}
                TextButton({auto=false;voices=true}){Text(tr("Voices","குரல்கள்"))}
                if(!needsSpeechPack)TextButton({command.launch(android.Manifest.permission.RECORD_AUDIO)}){Text(tr("Command","கட்டளை"))}
                TextButton({studio=true},enabled=image!=null){Text(tr("Cutout","வெட்டு"))}
            }
            Column(Modifier.fillMaxWidth().weight(.85f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(Modifier.horizontalScroll(rememberScrollState())){
                    TextButton({mode=(mode+1)%4;prefs.edit().putInt("engine",mode).apply()}){Text(listOf("Mirage","EfficientDet","Dual","Agreement")[mode])}
                    TextButton({focus=!focus}){Text(tr("Focus","மையம்")+if(focus) " ✓" else "")}
                    TextButton({scanCode=!scanCode}){Text(if(scanCode) "QR…" else "QR")}
                    TextButton({if(live) page=!page else still?.let{still=scan(it);ocr=true}},enabled=live||still!=null){Text(if(page) "Hold steady…" else tr("Scan page","ஆவணம்"))}
                    TextButton({teach=true},enabled=still!=null){Text(tr("Teach","கற்பி"))}
                }
                if(personal.isNotBlank()) Text("≈ $personal")
                if(live) Row(Modifier.horizontalScroll(rememberScrollState())){
                    TextButton({front=!front}){Text(tr("Flip","மாற்று"))}
                    TextButton({torch=!torch;camera?.cameraControl?.enableTorch(torch)},enabled=camera?.cameraInfo?.hasFlashUnit()==true){Text(tr("Light","விளக்கு"))}
                    TextButton({slow=!slow}){Text(if(slow) "Eco • 1.8s" else "Fast • 0.45s")}
                    TextButton({auto=!auto;if(!auto) stopSpeech()}){Text(tr("Auto voice","தானியங்கி குரல்")+if(auto) " ✓" else " ○")}
                }
                if(live) Slider(zoom,{zoom=it;camera?.cameraControl?.setLinearZoom(it)})
                if(frame!=null) Text(summary,style=MaterialTheme.typography.titleMedium)
                Row(Modifier.horizontalScroll(rememberScrollState())){
                    Button({say(if(frame==null) if(ta) "வணக்கம். அறிவுக் கண்" else "Smart Vision is ready" else summary,ta,rate)}){Text(tr("Speak","பேசு"))}
                    TextButton({auto=false;stopSpeech()}){Text(tr("Stop","நிறுத்து"))}
                    TextButton({ocr=true},enabled=image!=null){Text(tr("Read text","உரை படி"))}
                    TextButton({clip.setText(AnnotatedString(summary+"\n"+result.texts.joinToString("\n"){it.string}))}){Text(tr("Copy","நகல்"))}
                    TextButton({masks=!masks}){Text(tr("Masks","நிறக்குறி"))}
                }
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr("Find object • bottle, book…","தேடு • பாட்டில், புத்தகம்…"))})
                Text(tr("Estimated objects: ","தோராயமான எண்ணிக்கை: ")+result.objects.size)
                result.objects.groupBy{it.name}.forEach{(key,items)->Text("${name(key,ta)} × ${items.size} • ${(items.maxOf{it.score}*100).toInt()}%")}
                frame?.let{val rgb=it.getPixel(it.width/2,it.height/2);Text(colourName+" • #%06X".format(rgb and 0xffffff),Modifier.background(Color(rgb)).padding(8.dp),color=if(Color(rgb).luminance()>.4f)Color.Black else Color.White)}
                
                TextButton({say(colourName,ta,rate)},enabled=frame!=null){Text(tr("Speak colour","நிறம் சொல்"))}
                Text(tr("Confidence","நம்பிக்கை")+" ${(threshold*100).toInt()}%")
                Slider(threshold,{threshold=it},valueRange=.3f.. .95f,onValueChangeFinished={prefs.edit().putFloat("conf4",threshold).apply()})
                Text(tr("Announcement gap","இடைவெளி")+" ${interval.toInt()} s")
                Slider(interval,{interval=it},valueRange=3f..30f)
                TextButton({concise=!concise}){Text(if(concise) tr("Short • show details","சுருக்கம்") else tr("Detailed • shorten","விவரம்"))}
                TextButton({if(previous.isNotBlank()) say(previous,ta,rate)}){Text(tr("Repeat","மீண்டும்"))}
                TextButton({saveText.launch("Vision.txt")}){Text(tr("Save TXT","சேமி"))}
                TextButton({startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,summary),null))}){Text(tr("Share","பகிர்"))}
                TextButton({runCatching {startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse("https://universalrp2003.github.io/RP-Android-Apps/")))}}){Text(tr("Our apps ↗ browser","எங்கள் செயலிகள் ↗"))}
                TextButton({light=!light;prefs.edit().putBoolean("light",light).apply()}){Text(tr("Light / dark","வெள்ளை / கருப்பு"))}
                TextButton({black=!black;light=false;prefs.edit().putBoolean("light",false).putBoolean("black",black).apply()}){Text("AMOLED")}
                TextButton({large=!large;prefs.edit().putBoolean("large",large).apply()}){Text(tr("Large text","பெரிய எழுத்து"))}
                TextButton({accent=(accent+1)%3;prefs.edit().putInt("accent",accent).apply()}){Text(tr("Accent colour","வண்ணம்"))}
                TextButton({if(prefs.getBoolean("lock",false)) prefs.edit().putBoolean("lock",false).apply() else unlock(true)}){Text(tr("Toggle biometric lock","உயிர்முறை பூட்டு மாற்று"))}
                TextButton({history=true}){Text(tr("Saved descriptions","சேமித்த விவரங்கள்"))}

                frame?.let{ b->Row(Modifier.horizontalScroll(rememberScrollState())){for(x in 1..5){ val rgb=b.getPixel((b.width*x/6).coerceAtMost(b.width-1),b.height/2);Text(colour(rgb,ta),Modifier.background(Color(rgb)).padding(6.dp),color=if(Color(rgb).luminance()>.4f)Color.Black else Color.White)}}}
                Text(timing)
                TextButton({eco=!eco}){Text("Auto idle • $eco")}
                Text(tr("Voice speed","குரல் வேகம்"));Slider(rate,{rate=it},valueRange=.5f..1.6f)
            }
        }
        }}
        }
        if(guide) AlertDialog({},title={Text("RP Smart Vision AI • 0.8")},text={Column(Modifier.verticalScroll(rememberScrollState())){
            Text("அறிவுக் கண் • Rameshprathap R\n\nAI runs locally. Internet permission is used for optional downloads you start in Downloads; they can continue in the background. No camera uploads, advertising or tracking. Valluvar, Amy, Whisper and SmolVLM are optional. Ask Camera freezes one frame for local English answers. Results may be invented. Choose OCR language and layout in Settings. Use centre third for one newspaper column. Keep the page flat. Book pages are temporary; export TXT before leaving the app. Results can be wrong. Never rely on AI for safety.\n\nவிருப்பப் பதிவிறக்கத்திற்கு மட்டும் இணையம். படங்கள் அனுப்பப்படாது. அமைப்புகளில் மொழி தேர்வு செய்யவும். முடிவுகளில் தவறு இருக்கலாம்.\n\nMirage • Cactus Compute • nuaimat/cactus-mirage-android • Tesseract (Apache 2.0)")
        }},confirmButton={TextButton({guide=false;prefs.edit().putBoolean("seen5",true).apply()}){Text("Start · தொடங்கு")}})
    }

}
