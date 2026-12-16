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
private val words = "dog:நாய்,cat:பூனை,cow:மாடு,bird:பறவை,car:கார்,person:மனிதர்,man:ஆண்,woman:பெண்,child:குழந்தை,chair:நாற்காலி,table:மேசை,bottle:பாட்டில்,water bottle:தண்ணீர் பாட்டில்,book:புத்தகம்,phone:கைபேசி,cell phone:கைபேசி,mobile phone:கைபேசி,tree:மரம்,flower:பூ,door:கதவு,window:சாளரம்,cup:கோப்பை,bag:பை,bed:படுக்கை,computer:கணினி,laptop:மடிக்கணினி,bus:பேருந்து,bicycle:மிதிவண்டி,train:ரயில்,road:சாலை,house:வீடு,wall:சுவர்,screen:திரை,sky:வானம்,clock:கடிகாரம்".split(',').associate { it.substringBefore(':') to it.substringAfter(':') }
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
class MainActivity:ComponentActivity(){
    private var voice:TextToSpeech?=null
    private var available by mutableStateOf(false)
    private val prefs by lazy { getSharedPreferences("vision",0) }
    override fun onCreate(savedInstanceState:android.os.Bundle?){
        super.onCreate(savedInstanceState)
        voice=TextToSpeech(this){ available=it==TextToSpeech.SUCCESS }
        setContent {
            var ta by remember { mutableStateOf(prefs.getBoolean("ta",false)) }
            MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xff68ecc2),onPrimary=Color(0xff003829),background=Color(0xff07171b),surface=Color(0xff10272c))){
                CompositionLocalProvider(tamil provides ta){ Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
                    Vision(ta){ ta=!ta; prefs.edit().putBoolean("ta",ta).apply() }
                } }
            }
        }
    }
    override fun onStop(){voice?.stop();super.onStop()}
    override fun onDestroy(){voice?.shutdown();super.onDestroy()}
    private fun say(text:String,ta:Boolean,rate:Float){
        val t=voice ?: return
        val v=if(available) t.voices?.filter { !it.isNetworkConnectionRequired && it.locale.language==(if(ta) "ta" else "en") && "notInstalled" !in it.features.orEmpty() }?.maxByOrNull { it.quality } else null
        if(v==null || t.setVoice(v)!=TextToSpeech.SUCCESS){
            Toast.makeText(this,if(ta) "சாதனத்தில் தமிழ் குரல் தேவை" else "Install an offline English voice in Android speech settings",Toast.LENGTH_LONG).show();return
        }
        t.setSpeechRate(rate);t.speak(text.take(3900),TextToSpeech.QUEUE_FLUSH,null,"vision")
    }
    private fun photo(uri:Uri):Bitmap {
        fun input()=requireNotNull(contentResolver.openInputStream(uri))
        val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true}
        input().use { BitmapFactory.decodeStream(it,null,opts) }
        while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>2048) opts.inSampleSize*=2
        opts.inJustDecodeBounds=false
        val b=requireNotNull(input().use { BitmapFactory.decodeStream(it,null,opts) })
        val exif=runCatching { input().use { ExifInterface(it) } }.getOrNull() ?: return b
        val m=Matrix().apply { if(exif.isFlipped) postScale(-1f,1f);postRotate(exif.rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(b,0,0,b.width,b.height,m,true)
    }
    @Composable private fun Vision(ta:Boolean,language:()->Unit){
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
        val open=rememberLauncherForActivityResult(GetContent()){uri-> if(uri!=null) scope.launch {
            live=false;error="";result=MirageJson.empty();frame=null;still=null
            try{still=withContext(Dispatchers.IO){photo(uri)}}catch(_:Exception){error="Cannot read image · படம் திறக்கவில்லை"}
        }}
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
            onDispose { active=false;bound?.unbindAll();camera=null;torch=false;voice?.stop() }
        }
        fun description(r:MirageJson.MirageResult):String {
            val matches=r.objects.filter{it.name.contains(query.trim(),true)||name(it.name,true).contains(query.trim())}
            val labels=matches.joinToString(", "){o->val x=(o.box[0]+o.box[2])/2
                name(o.name,ta)+" "+when {x<333->if(ta) "இடது" else "left";x>667->if(ta) "வலது" else "right";else->if(ta) "நடுவில்" else "centre"}}
            return listOf(if(!ta && query.isBlank()) r.sceneSummary else "",labels.ifBlank { if(ta) "கண்டறியப்படவில்லை" else "No match detected" }).filter{it.isNotBlank()}.joinToString(". ")
        }
        LaunchedEffect(ready,live,front,still,camera,ta){
            result=MirageJson.empty();frame=null
            if(!ready) return@LaunchedEffect
            var last=0L
            do {
                if(!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)){delay(500);continue}
                val b=if(live && camera!=null) preview.bitmap?.limit(960) else if(!live) still else null
                if(b!=null) try{
                    val r=withContext(worker){analyse(b)}
                    result=r;frame=b
                    if(auto && android.os.SystemClock.elapsedRealtime()-last>5000 && voice?.isSpeaking==false && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)){
                        val text=description(r);if(query.isBlank() || r.objects.any{it.name.contains(query,true)||name(it.name,true).contains(query)}) say(text,tamilVoice(),rate)
                        last=android.os.SystemClock.elapsedRealtime()
                    }
                }catch(e:CancellationException){throw e}catch(_:Exception){error="Analysis failed · மீண்டும் முயற்சிக்கவும்";break}
                delay(if(slow) 1800 else 450)
            }while(live)
        }
        val summary=description(result)
        val image=still
        if(ocr && image!=null) ReadText(image,{say(it,ta,rate)}){ocr=false}
        BackHandler(live||still!=null){live=false;still=null;auto=false}
        Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){
                Text("RP Smart Vision AI",style=MaterialTheme.typography.titleLarge)
                Text(if(ready) "அறிவுக் கண்  •  OFFLINE" else "Loading Mirage…",color=MaterialTheme.colorScheme.primary)
            };TextButton(language){Text(if(ta) "English" else "தமிழ்")};TextButton({guide=true}){Text(tr("Guide","உதவி"))}}
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
            Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black,RoundedCornerShape(22.dp)),contentAlignment=Alignment.Center){
                if(live) AndroidView({preview},Modifier.fillMaxSize())
                else if(image!=null) Image(image.asImageBitmap(),null,Modifier.fillMaxSize())
                else Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(androidx.compose.ui.res.painterResource(R.drawable.eye),null,Modifier.size(108.dp),tint=Color.Unspecified);Text(tr("Choose a camera or photo","கேமரா அல்லது படம் தேர்வு செய்யவும்"))}
                frame?.let{b->AndroidView({OverlayView(it)},Modifier.fillMaxSize(),update={it.setResult(result,b.width,b.height,masks,true)})}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Button({error="";if(live){still=frame;live=false}else{still=null;permission.launch(android.Manifest.permission.CAMERA)}},Modifier.weight(1f)){Text(if(live) tr("Freeze","நிறுத்து") else tr("Live camera","கேமரா"))}
                OutlinedButton({open.launch("image/*")},Modifier.weight(1f)){Text(tr("Open image","படம் திற"))}
            }
            Column(Modifier.fillMaxWidth().weight(.85f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                if(live) Row(Modifier.horizontalScroll(rememberScrollState())){
                    TextButton({front=!front}){Text(tr("Flip","மாற்று"))}
                    TextButton({torch=!torch;camera?.cameraControl?.enableTorch(torch)},enabled=camera?.cameraInfo?.hasFlashUnit()==true){Text(tr("Light","விளக்கு"))}
                    TextButton({slow=!slow}){Text(if(slow) "Eco • 1.8s" else "Fast • 0.45s")}
                    TextButton({auto=!auto;if(!auto) voice?.stop()}){Text(tr("Auto voice","தானியங்கி குரல்")+if(auto) " ✓" else " ○")}
                }
                if(frame!=null) Text(summary,style=MaterialTheme.typography.titleMedium)
                Row(Modifier.horizontalScroll(rememberScrollState())){
                    Button({say(if(frame==null) if(ta) "வணக்கம். அறிவுக் கண்" else "Smart Vision is ready" else summary,ta,rate)}){Text(tr("Speak","பேசு"))}
                    TextButton({auto=false;voice?.stop()}){Text(tr("Stop","நிறுத்து"))}
                    TextButton({ocr=true},enabled=image!=null){Text(tr("Read text","உரை படி"))}
                    TextButton({clip.setText(AnnotatedString(summary+"\n"+result.texts.joinToString("\n"){it.string}))}){Text(tr("Copy","நகல்"))}
                    TextButton({masks=!masks}){Text(tr("Masks","நிறக்குறி"))}
                }
                OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(tr("Find object • bottle, book…","தேடு • பாட்டில், புத்தகம்…"))})
                Text(tr("Estimated objects: ","தோராயமான எண்ணிக்கை: ")+result.objects.size)
                result.objects.groupBy{it.name}.forEach{(key,items)->Text("${name(key,ta)} × ${items.size} • ${(items.maxOf{it.score}*100).toInt()}%")}
                frame?.let{val rgb=it.getPixel(it.width/2,it.height/2);Text(tr("Centre colour","நடு நிறம்")+" • #%06X".format(rgb and 0xffffff),Modifier.background(Color(rgb)).padding(8.dp),color=if(Color(rgb).luminance()>.4f)Color.Black else Color.White)}
                result.texts.forEach{Text(it.string)}
                Text(tr("Voice speed","குரல் வேகம்"));Slider(rate,{rate=it},valueRange=.5f..1.6f)
            }
        }
        if(guide) AlertDialog({},title={Text("RP Smart Vision AI • 0.1")},text={Column(Modifier.verticalScroll(rememberScrollState())){
            Text("அறிவுக் கண் • Rameshprathap R\n\nFree, open source. No internet permission, ads, tracking or saved history. Camera access only for live mode. Speak uses your installed Android speech engine with an offline voice.\n\nTap Speak to test voice. Freeze or open a photo for Tamil and English OCR. Type an object name to filter spoken results. Tamil uses a small dictionary, not full translation. AI makes mistakes. Never rely on it for navigation or safety.\n\nஇணைய அனுமதி, விளம்பரம், கண்காணிப்பு இல்லை. பேசுவதற்கு சாதனத்தில் தமிழ் குரல் தேவை. படம் திறந்து உரையைப் படிக்கலாம். முடிவுகளில் தவறுகள் இருக்கலாம். வழிகாட்டலுக்கு நம்ப வேண்டாம்.\n\nMirage • Cactus Compute • nuaimat/cactus-mirage-android • Tesseract (Apache 2.0)")
        }},confirmButton={TextButton({guide=false;prefs.edit().putBoolean("seen",true).apply()}){Text("Start · தொடங்கு")}})
    }
    private fun tamilVoice()=prefs.getBoolean("ta",false)
}
