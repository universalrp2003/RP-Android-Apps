package com.universalrp.smartvision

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
private val words = "light fixture:விளக்கு,light:விளக்கு,air conditioner:குளிர்சாதனம்,fan:மின்விசிறி,sofa:சோபா,couch:சோபா,paper:காகிதம்,fabric:துணி,floral pattern:மலர் வடிவம்,blanket:போர்வை,rug:விரிப்பு,plant:செடி,floor:தரை,painting:ஓவியம்,blinds:திரைச்சீலை,curtain:திரைச்சீலை,wardrobe:அலமாரி,cabinet:அலமாரி,pillow:தலையணை,mirror:கண்ணாடி,television:தொலைக்காட்சி,tv:தொலைக்காட்சி,remote control:தொலை இயக்கி,clothes:ஆடைகள்,shelf:தட்டு,mattress:மெத்தை,ceiling:மேற்கூரை,dog:நாய்,cat:பூனை,cow:மாடு,bird:பறவை,car:கார்,person:மனிதர்,man:ஆண்,woman:பெண்,child:குழந்தை,chair:நாற்காலி,table:மேசை,bottle:பாட்டில்,water bottle:தண்ணீர் பாட்டில்,book:புத்தகம்,phone:கைபேசி,cell phone:கைபேசி,mobile phone:கைபேசி,tree:மரம்,flower:பூ,door:கதவு,window:சாளரம்,cup:கோப்பை,bag:பை,bed:படுக்கை,computer:கணினி,laptop:மடிக்கணினி,bus:பேருந்து,bicycle:மிதிவண்டி,train:ரயில்,road:சாலை,house:வீடு,wall:சுவர்,screen:திரை,sky:வானம்,clock:கடிகாரம்".split(',').associate { it.substringBefore(':') to it.substringAfter(':') }
private fun name(s:String,ta:Boolean)=if(ta) words[s.lowercase()] ?: s else s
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
        val id=prefs.getString("voice$ta",defaultVoice(ta)) ?: defaultVoice(ta)
        if(id!="system"){local.speak(id,text,rate);return}
        val t=voice ?: return
        val v=if(available) t.voices?.filter { !it.isNetworkConnectionRequired && it.locale.language==(if(ta) "ta" else "en") && "notInstalled" !in it.features.orEmpty() }?.maxByOrNull { it.quality } else null
        if(v==null || t.setVoice(v)!=TextToSpeech.SUCCESS){
            Toast.makeText(this,if(ta) "சாதனத்தில் தமிழ் குரல் தேவை" else "Install an offline English voice in Android speech settings",Toast.LENGTH_LONG).show();return
        }
        t.setSpeechRate(rate);t.speak(text.take(3900),TextToSpeech.QUEUE_FLUSH,null,"vision")
    }
    private fun photo(uri:Uri):Bitmap {
        fun input()=requireNotNull(contentResolver.openInputStream(uri))
        val opts=BitmapFactory.Options().apply {inSampleSize=1;inJustDecodeBounds=true}
        input().use { BitmapFactory.decodeStream(it,null,opts) }
        while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>2048) opts.inSampleSize*=2
        opts.inJustDecodeBounds=false
        val b=requireNotNull(input().use { BitmapFactory.decodeStream(it,null,opts) })
        val exif=runCatching { input().use { ExifInterface(it) } }.getOrNull() ?: return b
        val m=Matrix().apply { if(exif.isFlipped) postScale(-1f,1f);postRotate(exif.rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(b,0,0,b.width,b.height,m,true)
    }
    @Composable private fun Vision(ta:Boolean,language:()->Unit){
        var voices by remember { mutableStateOf(false) }
        var studio by remember { mutableStateOf(false) }
        var photos by remember { mutableStateOf<List<Pair<Uri,String>>?>(null) }
        var threshold by remember { mutableFloatStateOf(prefs.getFloat("conf",.50f)) }
        var zoom by remember { mutableFloatStateOf(0f) }
        var interval by remember { mutableFloatStateOf(7f) }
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
        var rate by remember { mutableFloatStateOf(1f) }
        var masks by remember { mutableStateOf(true) }
        var ocr by remember { mutableStateOf(false) }
        var guide by remember { mutableStateOf(!prefs.getBoolean("seen",false)) }
        val preview=remember {PreviewView(this).apply { implementationMode=PreviewView.ImplementationMode.COMPATIBLE }}
        val scope=rememberCoroutineScope()
        val clip=LocalClipboardManager.current
        fun load(uri:Uri){ scope.launch {
            live=false;error="";result=MirageJson.empty();frame=null;still=null
            try{still=withContext(Dispatchers.IO){photo(uri)}}catch(_:Exception){error="Cannot read image · படம் திறக்கவில்லை"}
        }}
        val open=rememberLauncherForActivityResult(GetContent()){uri->uri?.let{load(it)}}
        val library=rememberLauncherForActivityResult(RequestMultiplePermissions()){grants->
            if(grants.values.any{it}) scope.launch {photos=withContext(Dispatchers.IO){runCatching{recentPhotos()}.getOrDefault(emptyList())}}
            else open.launch("image/*")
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
                    camera=provider.bindToLifecycle(this@MainActivity,if(front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,feed)
                }catch(_:Exception){error="Camera unavailable · கேமரா இல்லை"}},androidx.core.content.ContextCompat.getMainExecutor(this@MainActivity))
            }
            onDispose { active=false;bound?.unbindAll();camera=null;torch=false;stopSpeech() }
        }
        fun description(r:MirageJson.MirageResult):String {
            val matches=r.objects.filter{it.name.contains(query.trim(),true)||name(it.name,true).contains(query.trim())}
            val labels=matches.joinToString(", "){o->val x=(o.box[0]+o.box[2])/2
                name(o.name,ta)+" "+when {x<333->if(ta) "இடது" else "left";x>667->if(ta) "வலது" else "right";else->if(ta) "நடுவில்" else "centre"}}
            return listOf(if(!concise && !ta && query.isBlank()) r.sceneSummary else "",labels.ifBlank { if(ta) "கண்டறியப்படவில்லை" else "No match detected" }).filter{it.isNotBlank()}.joinToString(". ")
        }
        LaunchedEffect(ready,live,front,still,camera,ta,threshold,auto){
            result=MirageJson.empty();frame=null
            if(!ready) return@LaunchedEffect
            var last=0L;var spoken="";var pending="";var stable=0
            do {
                while(!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) delay(500)
                val b=if(live && camera!=null) preview.bitmap?.limit(960) else if(!live) still else null
                if(b!=null) try{
                    val raw=withContext(worker){analyse(b)}
                    val r=raw.copy(objects=raw.objects.filter{it.score>=threshold}.sortedByDescending{it.score})
                    result=r;frame=b
                    val signature=r.objects.filter{it.name.contains(query,true)||name(it.name,true).contains(query)}.take(3).map{it.name+((it.box[0]+it.box[2])/667).toInt()}.sorted().joinToString()
                    if(signature==pending) stable++ else {stable=1;pending=signature}
                    if(auto && stable>=2 && signature!=spoken && android.os.SystemClock.elapsedRealtime()-last>interval*1000 && !local.busy && voice?.isSpeaking!=true && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)){
                        if(query.isNotBlank() && signature.isNotBlank()) (getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator).vibrate(android.os.VibrationEffect.createOneShot(100,120))
                        say(if(signature.isEmpty() && query.isNotBlank()) if(ta) "இப்போது தெரியவில்லை" else "No longer detected" else description(r),ta,rate)
                        spoken=signature
                        last=android.os.SystemClock.elapsedRealtime()
                    }
                }catch(e:CancellationException){throw e}catch(_:Exception){error="Analysis failed · மீண்டும் முயற்சிக்கவும்";break}
                val hot=android.os.Build.VERSION.SDK_INT>=29 && (getSystemService(POWER_SERVICE) as android.os.PowerManager).currentThermalStatus>=android.os.PowerManager.THERMAL_STATUS_MODERATE
                delay(if(hot) 5000 else if(slow) 1800 else 450)
            }while(live)
        }
        val summary=description(result)
        val image=still
        val colourName=frame?.let{colour(it.getPixel(it.width/2,it.height/2),ta)}.orEmpty()
        val saveText=rememberLauncherForActivityResult(CreateDocument("text/plain")){uri->if(uri!=null) runCatching{contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(summary)}}}
        val command=rememberLauncherForActivityResult(RequestPermission()){ok->if(ok){
            auto=false;stopSpeech();mic?.cancel();error="Listening… / கேட்கிறது"
            mic=scope.launch { val raw=try{transcribe(this@MainActivity,ta){error="Processing…"}}catch(e:CancellationException){throw e}catch(_:Exception){""}
                error="";val cmd=raw.lowercase().trim()
                when {
                    cmd.isBlank()->error="Try again · மீண்டும் முயலவும்"
                    "stop" in cmd || "நிறுத்து" in cmd -> stopSpeech()
                    "repeat" in cmd || "மீண்டும்" in cmd -> say(previous,ta,rate)
                    "color" in cmd || "colour" in cmd || "நிறம்" in cmd -> say(colourName,ta,rate)
                    "light" in cmd || "விளக்கு" in cmd -> {torch=!torch;camera?.cameraControl?.enableTorch(torch)}
                    "camera" in cmd || "கேமரா" in cmd -> front=!front
                    "read" in cmd || "படி" in cmd -> {still=frame;live=false;ocr=true}
                    cmd.startsWith("find ") || "தேடு" in cmd -> {query=cmd.removePrefix("find ").replace("தேடு","").trim();auto=true}
                    else -> say(summary,ta,rate)
                }
            }
        }}
        if(voices) Voices(ta,{say(if(ta) "வணக்கம். அறிவுக் கண்" else "Smart Vision is ready",ta,rate)},{stopSpeech()}){voices=false}
        if(studio && image!=null) Studio(image,result.objects){studio=false}
        if(ocr && image!=null) ReadText(image,{say(it,ta,rate)}){ocr=false}
        BackHandler(live||still!=null){live=false;still=null;auto=false}
        Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){
                Text("RP Smart Vision AI",style=MaterialTheme.typography.titleLarge)
                Text(if(ready) "அறிவுக் கண்  •  OFFLINE" else "Loading Mirage…",color=MaterialTheme.colorScheme.primary)
            };TextButton(language){Text(if(ta) "English" else "தமிழ்")};TextButton({guide=true}){Text(tr("Guide","உதவி"))}}
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds().background(Color.Black,RoundedCornerShape(22.dp)),contentAlignment=Alignment.Center){
                if(live) AndroidView({preview},Modifier.fillMaxSize())
                else if(image!=null) Image(image.asImageBitmap(),null,Modifier.fillMaxSize())
                else Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(androidx.compose.ui.res.painterResource(R.drawable.eye),null,Modifier.size(108.dp),tint=Color.Unspecified);Text(tr("Choose a camera or photo","கேமரா அல்லது படம் தேர்வு செய்யவும்"),color=Color.White)}
                frame?.let{b->AndroidView({OverlayView(it)},Modifier.fillMaxSize(),update={it.setResult(result.copy(objects=result.objects.filter{it.name.contains(query,true)||name(it.name,true).contains(query)}.map{it.copy(name=name(it.name,ta))}),b.width,b.height,masks,true)})}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Button({error="";if(live){still=frame;live=false}else{still=null;permission.launch(android.Manifest.permission.CAMERA)}},Modifier.weight(1f)){Text(if(live) tr("Freeze","நிறுத்து") else tr("Live camera","கேமரா"))}
                OutlinedButton({open.launch("image/*")},Modifier.weight(1f)){Text(tr("Open image","படம் திற"))}
            }
            Row(Modifier.horizontalScroll(rememberScrollState())){
                TextButton({library.launch(when {android.os.Build.VERSION.SDK_INT>=34->arrayOf("android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VISUAL_USER_SELECTED");android.os.Build.VERSION.SDK_INT>=33->arrayOf("android.permission.READ_MEDIA_IMAGES");else->arrayOf("android.permission.READ_EXTERNAL_STORAGE")})}){Text(tr("Photos","படங்கள்"))}
                TextButton({auto=false;voices=true}){Text(tr("Voices","குரல்கள்"))}
                TextButton({command.launch(android.Manifest.permission.RECORD_AUDIO)}){Text(tr("Command","கட்டளை"))}
                TextButton({studio=true},enabled=image!=null){Text(tr("Cutout","வெட்டு"))}
            }
            Column(Modifier.fillMaxWidth().weight(.85f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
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
                result.texts.forEach{Text(it.string)}
                TextButton({say(colourName,ta,rate)},enabled=frame!=null){Text(tr("Speak colour","நிறம் சொல்"))}
                Text(tr("Confidence","நம்பிக்கை")+" ${(threshold*100).toInt()}%")
                Slider(threshold,{threshold=it},valueRange=.3f.. .95f,onValueChangeFinished={prefs.edit().putFloat("conf",threshold).apply()})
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
                if(history){val saved=prefs.getString("notes","").orEmpty();AlertDialog({history=false},title={Text(tr("Local notes","குறிப்புகள்"))},text={Text(saved,Modifier.verticalScroll(rememberScrollState()))},confirmButton={TextButton({prefs.edit().putString("notes",(summary+"\n\n"+saved).take(20000)).apply();history=false}){Text(tr("Save current","சேமி"))}},dismissButton={TextButton({prefs.edit().remove("notes").apply();history=false}){Text(tr("Clear","நீக்கு"))}})}
                Text(tr("Voice speed","குரல் வேகம்"));Slider(rate,{rate=it},valueRange=.5f..1.6f)
            }
        }
        if(guide) AlertDialog({},title={Text("RP Smart Vision AI • 0.2")},text={Column(Modifier.verticalScroll(rememberScrollState())){
            Text("அறிவுக் கண் • Rameshprathap R\n\nFree, open source. No internet permission, ads, tracking or automatic history. Valluvar and Lessac unpack locally. Optional packs open in your browser. Photos and microphone are optional. Commands on Android 12+ require installed offline recognition: find, repeat, read, colour, flashlight, change camera.\n\nTap Speak to test voice. Freeze or open a photo for Tamil and English OCR. Type an object name to filter spoken results. Tamil uses a small dictionary, not full translation. AI makes mistakes. Never rely on it for navigation or safety.\n\nஇணைய அனுமதி, விளம்பரம், கண்காணிப்பு இல்லை. வள்ளுவர் குரல் இணைக்கப்பட்டுள்ளது. படம் திறந்து உரையைப் படிக்கலாம். முடிவுகளில் தவறுகள் இருக்கலாம். வழிகாட்டலுக்கு நம்ப வேண்டாம்.\n\nMirage • Cactus Compute • nuaimat/cactus-mirage-android • Tesseract (Apache 2.0)")
        }},confirmButton={TextButton({guide=false;prefs.edit().putBoolean("seen",true).apply()}){Text("Start · தொடங்கு")}})
    }

}
