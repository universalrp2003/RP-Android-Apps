package com.universalrp.voiceengine

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Bundle
import android.speech.tts.*
import android.speech.tts.TextToSpeech as T
import java.util.Locale
import kotlin.math.roundToInt

val packs = SherpaVoiceCatalog.voices
val Context.settings get() = getSharedPreferences("speech", Context.MODE_PRIVATE)
val SherpaVoicePack.ta get() = language == VoiceLanguage.TAMIL
fun Context.available() = packs.filter { SherpaVoiceManager.isInstalled(this,it.id) }
fun Context.preferred(tamil:Boolean): SherpaVoicePack? {
    val choices = available().filter { it.ta == tamil }
    return choices.firstOrNull { it.id == settings.getString("voice$tamil",null) }
        ?: choices.firstOrNull { it.recommended } ?: choices.firstOrNull()
}
fun demo(ta:Boolean) = if(ta) "வணக்கம். உங்கள் வீட்டின் வாசலில் ஒருவர் இருக்கிறார்." else "Hello! Someone is at the front door."
fun tamilCode(code:String?) = when(code?.lowercase()?.substringBefore('-')){
    "tam","ta" -> true
    "eng","en" -> false
    else -> null
}
fun localeCodes(ta:Boolean) = if(ta) arrayOf("tam","IND","") else arrayOf("eng","USA","")
fun packLocaleCodes(pack:SherpaVoicePack):Array<String> {
    val locale = Locale.forLanguageTag(pack.localeTag)
    return arrayOf(locale.isO3Language, locale.isO3Country, "")
}

class DataCheck:Activity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        val result=Intent()
        if(intent.action==T.Engine.ACTION_GET_SAMPLE_TEXT){
            val ta=tamilCode(intent.getStringExtra("language")) ?: (preferred(true)!=null)
            setResult(if(preferred(ta)!=null) T.LANG_AVAILABLE else T.LANG_MISSING_DATA,result.putExtra("sampleText",demo(ta)))
        }else{
            val installed = available()
            val yes = ArrayList(installed.map{packLocaleCodes(it).take(2).joinToString("-")}.distinct())
            val no = ArrayList(listOf(true,false).filter { preferred(it)==null }.map { localeCodes(it).take(2).joinToString("-") })
            result.putStringArrayListExtra(T.Engine.EXTRA_AVAILABLE_VOICES,yes)
            result.putStringArrayListExtra(T.Engine.EXTRA_UNAVAILABLE_VOICES,no)
            setResult(if(yes.isEmpty())T.Engine.CHECK_VOICE_DATA_FAIL else T.Engine.CHECK_VOICE_DATA_PASS,result)
        }
        finish()
    }
}

// Each utterance uses one output format even when neighbouring voices have different native rates.
fun pcm(samples:FloatArray,hz:Int,pitch:Float):ByteArray {
    if(samples.isEmpty() || hz<=0) return ByteArray(0)
    val step=hz*variablePitch(pitch)/22050.0
    val bytes=ByteArray(2*(samples.size/step).toInt())
    for(i in 0 until bytes.size/2){
        val pos=i*step;val k=pos.toInt().coerceIn(0,samples.lastIndex);val next=minOf(k+1,samples.lastIndex)
        val value=((samples[k]+(samples[next]-samples[k])*(pos-k).coerceIn(0.0,1.0)).coerceIn(-1.0,1.0)*32767).roundToInt()
        bytes[2*i]=value.toByte();bytes[2*i+1]=(value shr 8).toByte()
    }
    return bytes
}
private fun variablePitch(pitch:Float)=pitch.coerceIn(.7f,1.4f)

fun segments(input:String,initial:Boolean,auto:Boolean):List<Pair<Boolean,String>> {
    val list=mutableListOf<Pair<Boolean,String>>()
    var lang=initial;val part=StringBuilder()
    fun emit(){if(part.isNotBlank())list.add(lang to part.toString().trim());part.clear()}
    for(c in input){
        val next=when { !auto->lang; c.code in 0xb80..0xbff->true; c in 'a'..'z'||c in 'A'..'Z'->false;else->lang }
        if(lang!=next || part.length>=220 || (part.length>=120 && c.isWhitespace()))emit()
        lang=next;part.append(c)
        if(c in "!?\n" || (c=='.' && part.length>30))emit()
    }
    emit();return list
}
fun pronounce(input:String,rules:String):String {
    val map=rules.lineSequence().take(50).filter{'=' in it}.associate{it.substringBefore('=').trim().lowercase() to it.substringAfter('=').trim().take(80)}
    return Regex("[\\p{L}\\p{M}\\p{N}]+").replace(input){map[it.value.lowercase()]?:it.value}.take(8000)
}

class Engine:TextToSpeechService(){
    @Volatile private var stopped=false
    @Volatile private var current:Boolean?=null
    private val models=mutableMapOf<Boolean,Pair<String,SherpaOnnxTtsEngine>>()
    // Only the two public preview phrases are eligible, never arbitrary client text.
    private val previews=mutableMapOf<Boolean,Pair<String,ByteArray>>()
    override fun onGetLanguage():Array<String> {
        val ta=current ?: (preferred(true)!=null)
        return preferred(ta)?.let(::packLocaleCodes) ?: localeCodes(ta)
    }
    override fun onIsLanguageAvailable(lang:String?,country:String?,variant:String?):Int {
        val ta=tamilCode(lang)?:return T.LANG_NOT_SUPPORTED
        if(preferred(ta)==null)return T.LANG_MISSING_DATA
        val requested = country.orEmpty()
        val matches = available().filter { it.ta == ta }.any {
            val locale = Locale.forLanguageTag(it.localeTag)
            requested.equals(locale.country, true) || requested.equals(locale.isO3Country, true)
        }
        return if(matches)T.LANG_COUNTRY_AVAILABLE else T.LANG_AVAILABLE
    }
    override fun onLoadLanguage(lang:String?,country:String?,variant:String?)=onIsLanguageAvailable(lang,country,variant).also{if(it>=0)current=tamilCode(lang)}
    override fun onGetVoices()=available().map { Voice(it.id,Locale.forLanguageTag(it.localeTag),Voice.QUALITY_NORMAL,Voice.LATENCY_NORMAL,false,emptySet()) }.toMutableList()
    override fun onGetDefaultVoiceNameFor(lang:String?,country:String?,variant:String?)=tamilCode(lang)?.let{preferred(it)?.id}
    override fun onIsValidVoiceName(voiceName:String?)=if(available().any{it.id==voiceName})T.SUCCESS else T.ERROR
    override fun onLoadVoice(voiceName:String?)=onIsValidVoiceName(voiceName).also{
        if(it==T.SUCCESS) available().firstOrNull{pack->pack.id==voiceName}?.let{pack->current=pack.ta}
    }
    override fun onStop(){stopped=true}
    override fun onTrimMemory(level:Int){
        super.onTrimMemory(level)
        if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW){
            synchronized(this){ models.values.forEach{it.second.release()};models.clear();previews.clear() }
        }
    }
    @Synchronized override fun onDestroy(){models.values.forEach{it.second.release()};models.clear();super.onDestroy()}
    @Synchronized override fun onSynthesizeText(request:SynthesisRequest,callback:SynthesisCallback){
        stopped=false
        try{
            val selected=available().find{it.id==request.voiceName}?:preferred(tamilCode(request.language)?:current?:false)
            if(selected==null){callback.error(T.ERROR_NOT_INSTALLED_YET);return}
            val original=pronounce(request.charSequenceText.toString().take(4000),settings.getString("dictionary","").orEmpty())
            val auto=settings.getBoolean("auto",true)
            val tamilNumbers=useTamilNumbers(original,selected.ta,auto,settings.getBoolean("numbers",true)) && preferred(true)!=null
            val englishTime=settings.getInt("clock",0)==2 && preferred(false)!=null && englishClock(original)!=original
            val text=when{
                englishTime && tamilNumbers->spokenWithEnglishClock(original,settings.getBoolean("casual",false))
                englishTime->englishClock(original)
                tamilNumbers->spokenTamil(original,settings.getBoolean("casual",false))
                else->original
            }
            if(callback.start(22050,AudioFormat.ENCODING_PCM_16BIT,1)!=T.SUCCESS)return
            for((ta,chunk) in segments(text,selected.ta || tamilNumbers,auto || englishTime)){
                if(stopped)return
                val pack=if(ta==selected.ta)selected else preferred(ta)?:selected
                val old=models[pack.ta]
                val engine=if(old?.first==pack.id && SherpaVoiceManager.isInstalled(this,old.first))old.second else {
                    models.remove(pack.ta)?.second?.release()
                    SherpaOnnxTtsEngine.create(this,pack).also{models[pack.ta]=pack.id to it}
                }
                val pitch=variablePitch(request.pitch*settings.getFloat("pitch${pack.ta}",1f)/100f)
                val rate=(settings.getFloat("rate${pack.ta}",1f)*request.speechRate/100f/pitch).coerceIn(.5f,2f)
                val speaker=settings.getInt(pack.id,0)
                val key="${pack.id}:$speaker:$rate:$pitch"
                val cacheable=chunk==demo(pack.ta)
                val bytes=previews[pack.ta]?.takeIf{cacheable && it.first==key}?.second
                    ?:pcm(engine.render(chunk,rate,speaker),engine.sampleRate(),pitch).also{if(cacheable)previews[pack.ta]=key to it}
                var offset=0
                while(offset<bytes.size && !stopped){
                    val n=minOf(callback.maxBufferSize,bytes.size-offset)
                    if(n<=0||callback.audioAvailable(bytes,offset,n)!=T.SUCCESS)return
                    offset+=n
                }
            }
            if(!stopped)callback.done()
        }catch(_:Exception){if(!stopped)callback.error(T.ERROR_SYNTHESIS)}
        catch(_:LinkageError){if(!stopped)callback.error(T.ERROR_SYNTHESIS)}
    }
}
