package com.universalrp.smartvision

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import com.universalrp.smartvision.tts.*
import kotlinx.coroutines.*

internal enum class Tool(val en:String,val ta:String,val symbol:String){
    ASK("Ask Camera","கேமராவிடம் கேள்","?"), CAMERA("Live camera","கேமரா","◎"), PHOTO("Open photo","படம் திற","▧"),
    READER("Read text","உரை படி","Aa"), PEOPLE("People","மக்கள்","♙"),
    FIND("Find object","பொருள் தேடு","⌕"), COLOR("Colours","நிறங்கள்","◉"),
    QR("QR & barcode","குறியீடு","▦"), CUT("AI cutout","படம் வெட்டு","✂"),
    TEACH("Teach AI","கற்பி","＋"), ASSIST("Voice assist","குரல் உதவி","◖"),
    VOICE("Voices","குரல்கள்","♫"), MODELS("Models","மாதிரிகள்","▤"),
    MAGNIFY("Magnifier","பெரிதாக்கி","⊕"), LIBRARY("My objects","என் பொருட்கள்","◇"), NOTES("Saved notes","குறிப்புகள்","≡"), SETTINGS("Settings","அமைப்புகள்","⚙")
}
@Composable internal fun Home(simple:Boolean,toggle:()->Unit,go:(Tool)->Unit){
    val colors=MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Icon(painterResource(R.drawable.eye),null,Modifier.size(52.dp),tint=androidx.compose.ui.graphics.Color.Unspecified)
            Text(tr("Choose a tool","கருவியைத் தேர்வு செய்க"),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            TextButton(toggle){Text(if(simple) tr("All tools","அனைத்தும்") else tr("Simple","எளிமை"))}
        }
        val tools=if(simple) listOf(Tool.ASK,Tool.CAMERA,Tool.READER,Tool.PEOPLE,Tool.FIND,Tool.PHOTO,Tool.VOICE) else Tool.entries.toList()
        tools.chunked(if(simple)1 else 2).forEach { pair->
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                for(tool in pair){
                    Card({go(tool)},Modifier.weight(1f),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=if(tool==Tool.CAMERA)colors.primary else colors.surfaceVariant)){
                        Column(Modifier.padding(16.dp).heightIn(min=72.dp),verticalArrangement=Arrangement.SpaceBetween){
                            Text(tool.symbol,style=MaterialTheme.typography.headlineMedium,color=if(tool==Tool.CAMERA)colors.onPrimary else colors.primary)
                            Text(tr(tool.en,tool.ta),fontWeight=FontWeight.Bold,style=if(simple)MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
        Text(tr("Local AI • Optional downloads","சாதனத்தில் மட்டும் • பதிவேற்றம் இல்லை"),color=colors.primary)
    }
}
@Composable internal fun Models(voices:()->Unit,close:()->Unit){
    val ctx=LocalContext.current;val prefs=ctx.getSharedPreferences("vision",0)
    var tick by remember{mutableIntStateOf(0)}
    var report by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    var advanced by remember{mutableStateOf(false)}
    if(advanced){VisionPack{advanced=false};return}
    val lite=ctx.packageName.endsWith(".lite")
    AlertDialog(close,title={Text(if(lite) "Vision Lite" else "Vision Modular")},text={Column(Modifier.verticalScroll(rememberScrollState())){
        TextButton({advanced=true}){Text("SmolVLM 500M • 546 MB "+if(packReady(ctx))"✓" else "↓")}
        Text("${ctx.filesDir.usableSpace/1048576} MiB • "+tr("available","காலி இடம்"))
        val files=remember {java.util.zip.ZipFile(ctx.applicationInfo.sourceDir).use{z->z.entries().asSequence().filter{it.name.startsWith("assets/")&&it.size>500000}.associate{it.name to it.size}}}
        files.forEach{(key,n)->Text("${friendly(key)} • ${n/1000000}.${n/100000%10} MB",Modifier.padding(vertical=6.dp))}
        Text(tr("Mirage: scenes • EfficientDet: objects • MobileNet: examples • Tesseract: text. Bundled files stay in the APK.","காட்சி, பொருள், கற்றல் மற்றும் உரை மாதிரிகள் செயலியில் உள்ளன."))
        Text(tr("Optional downloads: Valluvar, Amy and Whisper. Processing stays local.","விருப்பப் பதிவிறக்கம்: வள்ளுவர், ஏமி, Whisper."))
        TextButton({scope.launch{report="…";report=withContext(Dispatchers.IO){runCatching{
            val lines=ctx.assets.open("checksums.txt").bufferedReader().use{it.readLines()}
            for(line in lines){val hash=java.security.MessageDigest.getInstance("SHA-256");ctx.assets.open(line.substringAfter(' ')).use{input->val buf=ByteArray(65536);while(true){val n=input.read(buf);if(n<0)break;hash.update(buf,0,n)}};check(hash.digest().joinToString(""){"%02x".format(it)}==line.substringBefore(' '))};"SHA-256 ✓ ${lines.size}"
        }.getOrDefault("Verification failed")}}}){Text(tr("Verify models","சரிபார்"))};Text(report)
        TextButton(voices){Text(tr("Select or import voices","குரல் சேர்க்க"))}
        key(tick){SherpaVoiceCatalog.voices.filter{SherpaVoiceManager.isInstalled(ctx,it.id)}.forEach{pack->
            TextButton({SherpaVoiceManager.delete(ctx,pack.id);prefs.edit().remove("voice${pack.language==VoiceLanguage.TAMIL}").apply();tick++}){Text(tr("Remove unpacked: ","நீக்கு: ")+pack.titleEn)}
        }}
    }},confirmButton={TextButton(close){Text(tr("Close","மூடு"))}})
}
internal fun guidance(b:Bitmap,ta:Boolean,steady:Boolean,document:Boolean):String {
    val tiny=Bitmap.createScaledBitmap(b,64,64,true)
    val values=IntArray(4096);tiny.getPixels(values,0,64,0,0,64,64)
    val lum=values.map{(it shr 8) and 255}
    val edges=(1..4095).map{kotlin.math.abs(lum[it]-lum[it-1])}.average()
    fun msg(en:String,t:String)=if(ta)t else en
    return when {
        lum.average()<48->msg("Increase lighting","வெளிச்சத்தை அதிகரிக்கவும்")
        !steady->msg("Hold steady","அசைக்காமல் பிடிக்கவும்")
        edges<3->msg("Check focus or move closer","அருகில் செல்லவும்")
        document->{val points=detectSheet(b);val x=points.map{it.x}.average();when{
            points.first()==androidx.compose.ui.geometry.Offset.Zero->msg("Show all four edges or tap Read now","நான்கு ஓரங்களையும் காட்டவும்")
            x<.36->msg("Move camera left","இடப்பக்கம் நகர்த்தவும்")
            x>.64->msg("Move camera right","வலப்பக்கம் நகர்த்தவும்")
            else->""}}
        else->""
    }
}
private fun friendly(key:String)=when(key.substringAfterLast('/')){
    "objects.tflite"->"EfficientDet • Objects"
    "embedding.tflite"->"MobileNet • Teach AI"
    "mirage.cact"->"Mirage • Scenes"
    "tam.traineddata.gz.bin"->"தமிழ் OCR"
    "eng.traineddata.gz.bin"->"English OCR"
    else->key.substringAfterLast('/')
}
