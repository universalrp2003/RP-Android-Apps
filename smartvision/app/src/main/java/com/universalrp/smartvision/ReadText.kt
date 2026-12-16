package com.universalrp.smartvision

import android.graphics.Bitmap
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File
import java.util.zip.GZIPInputStream
import com.googlecode.tesseract.android.TessBaseAPI

private val ocrLock=Any()
private fun recognize(ctx:Context,b:Bitmap,lang:String,mode:Int)=synchronized(ocrLock){
    val root=File(ctx.filesDir,"reader");val data=File(root,"tessdata");data.mkdirs()
    for(code in lang.split('+')){
        val target=File(data,"$code.traineddata")
        if(!target.exists()){
            val tmp=File(data,"$code.part")
            GZIPInputStream(ctx.assets.open("ocr/$code.traineddata.gz.bin")).use{input->tmp.outputStream().use{input.copyTo(it)}}
            check(tmp.renameTo(target))
        }
    }
    val api=TessBaseAPI()
    try{
        check(api.init(root.absolutePath,lang))
        api.setPageSegMode(mode)
        api.setImage(b)
        val text=api.getUTF8Text().orEmpty().trim()
        text to api.meanConfidence()
    }finally{api.recycle()}
}
@Composable internal fun ReadText(photo:Bitmap,speak:(String)->Unit,stop:()->Unit,busy:()->Boolean,autoplay:Boolean=false,pages:MutableList<String>,close:()->Unit){
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val prefs=ctx.getSharedPreferences("vision",0)
    val clipboard=LocalClipboardManager.current
    var book by remember{mutableStateOf(false)}
    var result by remember{mutableStateOf<String?>(null)}
    var confidence by remember{mutableIntStateOf(0)}
    var index by remember{mutableIntStateOf(0)}
    var reading by remember{mutableStateOf(false)}
    val warning=tr("Unclear. Move closer or select one column.","உரை தெளிவில்லை. ஒரு பத்தியை மட்டும் காட்டவும்.")
    val failed=tr("OCR failed. Try another image.","உரை படிக்க முடியவில்லை.")
    LaunchedEffect(photo){
        try{
            val pair=withContext(Dispatchers.Default){recognize(ctx,photo,prefs.getString("ocrLang","tam")!!,prefs.getInt("layout",3))}
            confidence=pair.second;result=pair.first
            if(autoplay){if(confidence>=75 && pair.first.isNotBlank())reading=true else speak(warning)}
        }catch(e:CancellationException){throw e}catch(_:Exception){result="";speak(failed)}catch(_:LinkageError){result="";speak(failed)}
    }
    val text=if(book)pages.joinToString("\n\n") else result.orEmpty()
    val lines=remember(text){text.split(Regex("(?<=[.!?])\\s+|\\n+")).filter{it.isNotBlank()}}
    val save=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")){uri->if(uri!=null)runCatching{ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(text)}}}
    DisposableEffect(Unit){onDispose{stop()}}
    LaunchedEffect(reading,index){if(reading && index in lines.indices){speak(lines[index]);delay(700);while(busy())delay(250);if(index<lines.lastIndex)index++ else reading=false}}
    AlertDialog(close,title={Text(tr("Reader","உரை வாசிப்பு"))},text={Column{
        if(result==null) LinearProgressIndicator() else {
            if(confidence<75||text.isBlank())Text(warning,color=MaterialTheme.colorScheme.error)
            Text("OCR • $confidence%")
            Row(Modifier.horizontalScroll(rememberScrollState())){
                Button({if(reading)stop();reading=!reading},enabled=lines.isNotEmpty()){Text(if(reading)tr("Pause","நிறுத்து") else tr("Read","படி"))}
                TextButton({reading=false;stop();index=(index-1).coerceAtLeast(0)}){Text(tr("Previous","முந்தையது"))}
                TextButton({reading=false;lines.getOrNull(index)?.let(speak)}){Text(tr("Repeat","மீண்டும்"))}
                TextButton({save.launch("Pages.txt")}){Text("TXT")}
            }
            Row(Modifier.horizontalScroll(rememberScrollState())){
                TextButton({pages.add(text)},enabled=!book&&text.isNotBlank()&&pages.lastOrNull()!=text){Text(tr("Add page","சேர்"))}
                TextButton({stop();reading=false;book=!book;index=0},enabled=pages.isNotEmpty()){Text(if(book)tr("Page","பக்கம்") else tr("Book","நூல்")+" ${pages.size}")}
                TextButton({stop();reading=false;pages.removeAt(pages.lastIndex);index=0;if(pages.isEmpty())book=false},enabled=pages.isNotEmpty()){Text(tr("Undo","மீளமை"))}
            }
            Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState())){lines.forEachIndexed{i,line->Text(line,Modifier.fillMaxWidth().clickable{stop();reading=false;index=i}.padding(6.dp),color=if(index==i)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)}}
        }
    }},confirmButton={TextButton({clipboard.setText(AnnotatedString(text))},enabled=text.isNotBlank()){Text(tr("Copy","நகல்"))}},dismissButton={TextButton(close){Text(tr("Close","மூடு"))}})
}
