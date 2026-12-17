package com.universalrp.smartvision

import androidx.compose.ui.unit.sp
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
internal fun recognize(ctx:Context,b:Bitmap,lang:String,mode:Int)=synchronized(ocrLock){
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
        Reading(text,api.meanConfidence(),api.wordConfidences()?.toList().orEmpty())
    }finally{api.recycle()}
}
@Composable internal fun ReadText(photo:Bitmap,speak:(String)->Unit,stop:()->Unit,busy:()->Boolean,autoplay:Boolean=false,pages:MutableList<String>,selectedArea:Boolean,close:()->Unit){
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val prefs=ctx.getSharedPreferences("vision",0)
    val clipboard=LocalClipboardManager.current
    var book by remember{mutableStateOf(false)}
    var result by remember{mutableStateOf<String?>(null)}
    var weak by remember{mutableIntStateOf(0)}
    var trusted by remember{mutableStateOf(false)}
    var confidence by remember{mutableIntStateOf(0)}
    var index by remember{mutableIntStateOf(0)}
    var reading by remember{mutableStateOf(false)}
    val warning=tr("Unclear. Move closer or select one column.","உரை தெளிவில்லை. ஒரு பத்தியை மட்டும் காட்டவும்.")
    val failed=tr("OCR failed. Try another image.","உரை படிக்க முடியவில்லை.")
    var language by remember{mutableStateOf(prefs.getString("ocrLang","tam")!!)}
    LaunchedEffect(photo,language){
        result=null;trusted=false;weak=0;confidence=0;stop();index=0;reading=false;book=false
        try{
            val pair=withContext(Dispatchers.Default){
                val input=if(selectedArea)photo else preparePage(photo,prefs)
                val edge=maxOf(input.width,input.height)
                val b=if(selectedArea && edge in 160..1400)Bitmap.createScaledBitmap(input,input.width*2,input.height*2,true) else input
                val layout=if(selectedArea)6 else prefs.getInt("layout",3)
                val page=if(layout==11)b else deskew(b)
                val initial=recognize(ctx,page,language,layout)
                if(initial.automatic)initial else {
                    ensureActive()
                    val dominant=if(language!="tam+eng")language else if(initial.text.count{it.code in 0xb80..0xbff}>initial.text.count{it.lowercaseChar() in 'a'..'z'})"tam" else "eng"
                    val enhanced=normalizePage(page)
                    val split=if(layout==3)columns(enhanced) else emptyList()
                    val retry=if(split.isEmpty())recognize(ctx,enhanced,dominant,if(layout==6 && !selectedArea)3 else layout) else {
                        val parts=split.map{ensureActive();recognize(ctx,it,dominant,6)}
                        val scores=parts.flatMap{it.scores}
                        Reading(parts.joinToString("\n\n"){it.text},if(scores.isEmpty())0 else scores.average().toInt(),scores)
                    }
                    if(retry.betterThan(initial))retry else initial
                }
            }
            confidence=pair.mean;weak=pair.uncertain;trusted=pair.automatic;result=pair.text
            if(autoplay){if(trusted)reading=true else speak(warning)}
        }catch(e:CancellationException){throw e}catch(_:Exception){result="";speak(failed)}catch(_:LinkageError){result="";speak(failed)}
    }
    val original=if(book)pages.joinToString("\n\n") else result.orEmpty()
    var text by remember(original){mutableStateOf(original)}
    var editing by remember{mutableStateOf(false)}
    var size by remember{mutableStateOf(20)}
    var mark by remember(original){mutableStateOf(0)}
    val scroll=androidx.compose.foundation.lazy.rememberLazyListState()
    val lines=remember(text){text.split(Regex("(?<=[.!?])\\s+|\\n+")).filter{it.isNotBlank()}}
    val save=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")){uri->if(uri!=null)runCatching{ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(text)}}}
    DisposableEffect(Unit){onDispose{stop()}}
    LaunchedEffect(reading,index){if(reading && index in lines.indices){speak(lines[index]);delay(700);while(busy())delay(250);if(index<lines.lastIndex)index++ else reading=false}}
    AlertDialog(close,properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false),modifier=Modifier.fillMaxSize().systemBarsPadding(),title={Text(tr("Reader","உரை வாசிப்பு"))},text={Column{
        if(result==null) LinearProgressIndicator() else {
            if(!trusted && !book)Text(warning,color=MaterialTheme.colorScheme.error)
            if(!book)Text("OCR • $confidence% • $weak "+tr("uncertain words","தெளிவற்ற சொற்கள்"))
            Row{for(lang in listOf("tam","eng","tam+eng"))TextButton({language=lang},enabled=lang!=language){Text(when(lang){"tam"->"தமிழ்";"eng"->"English";else->tr("Mixed","இரண்டும்")})}}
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
            Row(Modifier.horizontalScroll(rememberScrollState())){
                TextButton({size=(size-2).coerceAtLeast(14)}){Text("A−")}
                TextButton({size=(size+2).coerceAtMost(40)}){Text("A+")}
                TextButton({stop();reading=false;editing=!editing}){Text(if(editing)tr("Done","முடி") else tr("Edit","திருத்து"))}
                TextButton({stop();reading=false;text=original;index=0}){Text(tr("Original","அசல்"))}
                TextButton({mark=index}){Text(tr("Bookmark","குறியிடு"))}
                TextButton({stop();reading=false;index=mark},enabled=mark in lines.indices){Text("↩ ${mark+1}")}
            }
            if(editing)OutlinedTextField(text,{text=it;index=0},Modifier.weight(1f)) else {
                LaunchedEffect(index,lines){if(index in lines.indices)scroll.scrollToItem(index)}
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f),state=scroll){items(lines.size){i->Text(lines[i],Modifier.fillMaxWidth().clickable{stop();reading=false;index=i}.padding(6.dp),fontSize=size.sp,lineHeight=(size+8).sp,color=if(index==i)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)}}
            }
        }
    }},confirmButton={TextButton({clipboard.setText(AnnotatedString(text))},enabled=text.isNotBlank()){Text(tr("Copy","நகல்"))}},dismissButton={TextButton(close){Text(tr("Close","மூடு"))}})
}
