package com.universalrp.smartvision

import android.content.Context
import com.universalrp.smartvision.tts.*
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

internal val whisperPack=VerifiedVoiceFile("tiny.tar.bz2","https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2",116204861,"c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1")
internal fun Context.whisper()=File(filesDir,"commands-v1")
internal val transfer=kotlinx.coroutines.sync.Mutex()
internal suspend fun fetchPack(ctx:Context,id:String,wifi:Boolean,progress:(Int)->Unit)=withContext(Dispatchers.IO){
    transfer.lock()
    try{
        val specs=packSpecs(id)
        val total=specs.sumOf{it.bytes};check(ctx.filesDir.usableSpace>total*4){"storage"}
        val files=specs.map{File(ctx.noBackupFilesDir,it.sha256+".part")}
        var done=0L
        fun checkNetwork(){
            if(wifi){val cm=ctx.getSystemService(android.net.ConnectivityManager::class.java);check(cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)==true){"wifi"}}
        }
        for((spec,f) in specs.zip(files)){
            checkNetwork();ensureActive()
            var url=URL(spec.url);var redirects=0
            while(f.length()<spec.bytes){
                checkNetwork();ensureActive();check(url.protocol=="https" && redirects++<10)
                val conn=url.openConnection() as HttpsURLConnection
                try{
                    conn.instanceFollowRedirects=false;conn.connectTimeout=15000;conn.readTimeout=20000
                    val offset=f.length();if(offset>0)conn.setRequestProperty("Range","bytes=$offset-")
                    val status=conn.responseCode
                    if(status==429 || status>=500)throw java.io.IOException("temporary server error")
                    if(status in listOf(301,302,303,307,308)){url=URL(url,conn.getHeaderField("Location"));continue}
                    check(status==200 || status==206)
                    if(status==206)check(conn.getHeaderField("Content-Range")?.startsWith("bytes $offset-")==true)
                    conn.inputStream.use{input->java.io.FileOutputStream(f,status==206).use{out->
                        val buf=ByteArray(65536);var untilCheck=0
                        while(true){ensureActive();if(untilCheck--<=0){checkNetwork();untilCheck=16}
                            val n=input.read(buf);if(n<0)break
                            check(f.length()+n<=spec.bytes);out.write(buf,0,n);progress(((done+f.length())*100/total).toInt())
                        }
                    }}
                    if(f.length()!=spec.bytes)throw java.io.EOFException()
                }finally{conn.disconnect()}
            }
            try{f.inputStream().use{spec.copyVerified(it,object:java.io.OutputStream(){override fun write(b:Int){};override fun write(b:ByteArray,off:Int,len:Int){} }){}}}catch(e:Exception){f.delete();throw e}
            done+=spec.bytes
        }
        ensureActive()
        if(id=="ask"){
            val tmp=File(ctx.filesDir,".ask-install");tmp.deleteRecursively();check(tmp.mkdirs())
            specs.zip(files).forEach{(spec,file)->file.copyTo(File(tmp,spec.fileName))}
            check(tmp.renameTo(ctx.askDir()))
        }else if(id=="commands"){
            val dir=File(ctx.filesDir,".commands");dir.deleteRecursively();check(dir.mkdirs())
            val names=mutableSetOf("tiny-encoder.int8.onnx","tiny-decoder.int8.onnx","tiny-tokens.txt")
            TarArchiveInputStream(BZip2CompressorInputStream(files.single().inputStream().buffered())).use{tar->
                while(true){ensureActive();val entry=tar.nextEntry?:break;val name=entry.name.substringAfterLast('/')
                    if(entry.isFile && names.remove(name))File(dir,name).outputStream().use{tar.copyTo(it)}
                }
            }
            check(names.isEmpty() && dir.renameTo(ctx.whisper()))
        }else SherpaVoiceManager.install(ctx,id,verified=files).getOrThrow()
        files.forEach{it.delete()}
    }finally{transfer.unlock()}
}
