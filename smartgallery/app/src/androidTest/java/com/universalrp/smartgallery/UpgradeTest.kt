package com.universalrp.smartgallery

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import javax.crypto.Cipher
import javax.crypto.spec.*
import org.junit.*

class UpgradeTest {
    private val host get()=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun encryptedRandomAccess() {
        val data=ByteArray(610000){ (it*31).toByte() }
        val file=File.createTempFile("test",".original",host.cacheDir)
        val key=SecretKeySpec(ByteArray(32){it.toByte()},"AES")
        val enc=Cipher.getInstance("AES/GCM/NoPadding").apply {init(Cipher.ENCRYPT_MODE,key)}
        fun open()=OriginalSource(file,Cipher.getInstance("AES/GCM/NoPadding").apply {init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,enc.iv))})
        try {
            sealOriginal(data.inputStream(),data.size.toLong(),"video/mp4",enc,file)
            open().use { src ->
                Assert.assertEquals("video/mp4",src.type)
                val sample=ByteArray(512);src.readAt(530001,sample,0,512)
                Assert.assertArrayEquals(data.copyOfRange(530001,530513),sample)
                Assert.assertArrayEquals(data,src.stream().readBytes())
            }
            java.io.RandomAccessFile(file,"rw").use { f-> val i=f.length()-2;f.seek(i);val n=f.read();f.seek(i);f.write(n xor 1) }
            Assert.assertTrue(runCatching {open().use {it.stream().readBytes()} }.isFailure)
        } finally {file.delete()}
    }
    @Test fun whiteSheetAndCutout() {
        val source=Bitmap.createBitmap(300,400,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLACK);Canvas(source).drawRect(20f,30f,240f,320f,Paint().apply {color=Color.WHITE})
        Assert.assertNotEquals(corners,detectSheet(source))
        val result=cutout(source,20,true)
        Assert.assertEquals(0,result.getPixel(2,2))
        Assert.assertEquals(Color.WHITE,result.getPixel(80,80))
    }
    @Test fun backupDoesNotDisableLock() {
        val prefs=host.getSharedPreferences("gallery",0)
        val before=prefs.getBoolean("lock",false)
        val data=org.json.JSONObject(host.backup()).put("lock",!before)
        host.restorePrefs(data.toString())
        Assert.assertEquals(before,prefs.getBoolean("lock",false))
    }
}
