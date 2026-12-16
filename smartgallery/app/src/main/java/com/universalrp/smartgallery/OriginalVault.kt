package com.universalrp.smartgallery

import android.content.ContentValues
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.Build
import android.provider.MediaStore
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.*
import java.io.*
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// Each original gets a fresh random key. Keystore biometric authentication seals/opens
// that key and the file length/type. Fixed-size authenticated records allow video seeks.
private const val BLOCK = 262144
private fun record(key:ByteArray, number:Long, mode:Int):Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
    val nonce=ByteBuffer.allocate(12).putInt(1).putLong(number).array()
    init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,nonce))
}

internal fun sealOriginal(input:InputStream, length:Long, type:String, cipher:Cipher, destination:File) {
    val key=ByteArray(32).also { SecureRandom().nextBytes(it) }
    try {
        require(length>0 && type.length in 1..128 && cipher.iv.size==12)
        val header=ByteArrayOutputStream()
        DataOutputStream(header).use { it.write(key);it.writeLong(length);it.writeUTF(type) }
        val wrapped=cipher.doFinal(header.toByteArray())
        DataOutputStream(destination.outputStream().buffered()).use { out ->
            out.write(cipher.iv);out.writeInt(wrapped.size);out.write(wrapped)
            val buffer=ByteArray(BLOCK);val src=DataInputStream(input)
            var offset=0L
            while(offset<length) {
                val n=minOf(length-offset,BLOCK.toLong()).toInt()
                src.readFully(buffer,0,n)
                out.write(record(key,offset/BLOCK,Cipher.ENCRYPT_MODE).doFinal(buffer,0,n));offset+=n
            }
            check(src.read()==-1)
        }
    } finally {key.fill(0)}
}

internal class OriginalSource(private val file:File, cipher:Cipher): MediaDataSource() {
    private val key=ByteArray(32)
    private val start:Long
    private val length:Long
    val type:String
    init {
        val header=DataInputStream(file.inputStream()).use { input ->
            input.readFully(ByteArray(12));val size=input.readInt();require(size in 58..512)
            val bytes=ByteArray(size);input.readFully(bytes)
            cipher.doFinal(bytes) to (16L+size)
        }
        start=header.second
        val data=DataInputStream(header.first.inputStream())
        data.readFully(key);length=data.readLong();type=data.readUTF();header.first.fill(0)
        require(length>0 && file.length()==start+length+16*((length-1)/BLOCK+1))
    }
    private val disk=RandomAccessFile(file,"r")
    private var cached=-1L
    private var plain=ByteArray(0)
    override fun getSize()=length
    @Synchronized override fun readAt(position:Long, buffer:ByteArray, offset:Int, size:Int):Int {
        if(position>=length) return -1
        val index=position/BLOCK
        if(index!=cached) {
            disk.seek(start+index*(BLOCK+16))
            val bytes=ByteArray(minOf(length-index*BLOCK,BLOCK.toLong()).toInt()+16)
            disk.readFully(bytes)
            plain=record(key,index,Cipher.DECRYPT_MODE).doFinal(bytes);cached=index
        }
        val from=(position%BLOCK).toInt();val n=minOf(size,plain.size-from)
        plain.copyInto(buffer,offset,from,from+n);return n
    }
    fun stream()=object:InputStream(){
        var pos=0L
        override fun read(b:ByteArray,off:Int,len:Int):Int=readAt(pos,b,off,len).also { if(it>0) pos+=it }
        override fun read():Int {val b=ByteArray(1);return if(read(b)<0) -1 else b[0].toInt() and 255}
    }
    @Synchronized override fun close(){disk.close();key.fill(0);plain.fill(0)}
}

internal fun MainActivity.saveOriginal(shot:Shot, scope:CoroutineScope) {
    fun show(text:String)=Toast.makeText(this,text,Toast.LENGTH_LONG).show()
    val cipher=runCatching { vaultCipher(null) }.getOrNull()
    if(cipher==null){show("Strong biometrics required");return}
    authenticate(cipher) { ok -> if(ok) scope.launch {
        show("Encrypting copy. Keep the viewer open.")
        val saved=withContext(Dispatchers.IO) {runCatching {
            val tmp=File.createTempFile("original", ".tmp",safe)
            try {
                checkNotNull(contentResolver.openInputStream(shot.uri)).use {sealOriginal(it,shot.bytes,shot.type,cipher,tmp)}
                check(tmp.renameTo(File(safe,"${System.nanoTime()}.original")))
            } finally {tmp.delete()}
        }.isSuccess }
        show(if(saved) "Encrypted original saved. Public file remains visible." else "Vault copy failed")
    } }
}

@Composable internal fun MainActivity.OriginalViewer(source:OriginalSource, file:File, close:()->Unit) {
    var deleting by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    val video=source.type.startsWith("video/")
    DisposableEffect(source) { onDispose { source.close() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { close() }
    BackHandler { close() }
    Column {
        if(video) {
            val player=remember(source){MediaPlayer()}
            DisposableEffect(player){onDispose { player.release() }}
            AndroidView(factory={ctx->SurfaceView(ctx).apply {
                holder.addCallback(object:SurfaceHolder.Callback {
                    override fun surfaceCreated(holder:SurfaceHolder){
                        player.reset();player.setDataSource(source);player.setDisplay(holder)
                        player.setOnPreparedListener { it.start() };player.prepareAsync()
                    }
                    override fun surfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int) {}
                    override fun surfaceDestroyed(holder:SurfaceHolder) { runCatching { player.setDisplay(null) } }
                })
            }},modifier=Modifier.weight(1f).fillMaxWidth())
            TextButton({runCatching { if(player.isPlaying) player.pause() else player.start() }}) {Text("▶ / Ⅱ")}
        } else {
            val preview by produceState<android.graphics.Bitmap?>(null,source) {
                value=withContext(Dispatchers.IO) { runCatching {
                    val opts=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true;inSampleSize=1 }
                    android.graphics.BitmapFactory.decodeStream(source.stream(),null,opts)
                    while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>2400) opts.inSampleSize*=2
                    opts.inJustDecodeBounds=false
                    android.graphics.BitmapFactory.decodeStream(source.stream(),null,opts)
                }.getOrNull() }
            }
            AsyncImage(remember(preview) {ImageRequest.Builder(this@OriginalViewer).data(preview).memoryCachePolicy(CachePolicy.DISABLED).build()},"Private",loader,Modifier.weight(1f).fillMaxWidth())
        }
        Row {
            TextButton(close){Text(tr("Close","மூடு"))}
            if(Build.VERSION.SDK_INT>=29) TextButton({busy=true;scope.launch {
                val ok=withContext(Dispatchers.IO) {runCatching {
                    val base=if(video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    val ext=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(source.type) ?: if(video) "mp4" else "jpg"
                    val uri=checkNotNull(contentResolver.insert(base,ContentValues().apply {
                        put("_display_name","Restored_${System.currentTimeMillis()}.$ext");put("mime_type",source.type);put("is_pending",1)
                    }))
                    try {
                        checkNotNull(contentResolver.openOutputStream(uri)).use {check(source.stream().copyTo(it)==source.size)}
                        check(contentResolver.update(uri,ContentValues().apply {put("is_pending",0)},null,null)==1)
                    } catch(e:Exception){contentResolver.delete(uri,null,null);throw e}
                }.isSuccess }
                busy=false;Toast.makeText(this@OriginalViewer,if(ok) "Public copy saved" else "Export failed",Toast.LENGTH_LONG).show()
            }},enabled=!busy){Text(tr("Export original","அசல் சேமி"))}
            TextButton({deleting=true},enabled=!busy){Text(tr("Delete","நீக்கு"))}
        }
    }
    if(deleting) AlertDialog({deleting=false},title={Text(tr("Delete encrypted copy permanently?","நிரந்தரமாக நீக்கவா?"))},confirmButton={TextButton({if(file.delete()) close()}){Text(tr("Delete","நீக்கு"))}},dismissButton={TextButton({deleting=false}){Text(tr("Cancel","ரத்து"))}})
}
