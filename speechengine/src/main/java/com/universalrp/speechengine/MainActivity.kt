package com.universalrp.speechengine

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.*
import android.os.*
import android.view.*
import android.widget.*
import com.k2fsa.sherpa.onnx.*
import java.util.concurrent.Executors
import kotlin.math.abs

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var engine: OfflineRecognizer? = null // worker thread only
    private var loaded = "-"
    @Volatile private var session = 0
    @Volatile private var stop = false
    private lateinit var status: TextView
    private lateinit var original: TextView
    private lateinit var stats: TextView
    private lateinit var action: Button
    private lateinit var cancel: Button
    private lateinit var language: RadioGroup
    private lateinit var level: ProgressBar
    private lateinit var transcript: EditText
    private var clip:FloatArray?=null
    private var player:AudioTrack?=null
    private lateinit var silence:CheckBox
    private lateinit var lab:TextView
    private lateinit var expected:EditText
    private val runs=linkedMapOf<String,Pair<String,Long>>()
    private fun clearClip(){
        player?.release();player=null;clip=null;runs.clear();lab.text=""
    }
    private fun playback(){
        val audio=clip ?: return
        player?.release();player=null
        try {
            val track=AudioTrack.Builder().setAudioFormat(AudioFormat.Builder()
                .setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(audio.size*2).build()
            player=track
            val pcm=ShortArray(audio.size){(audio[it]*32768).toInt().toShort()}
            check(track.write(pcm,0,pcm.size)==pcm.size)
            track.play()
        } catch(e:RuntimeException){player?.release();player=null;status.text="Playback unavailable"}
    }
    private fun report(){
        val reference=expected.text.toString()
        lab.text=runs.map { (name,pair) ->
            val (text,ms)=pair
            "$name • $ms ms\n$text\n${ErrorRate.score(reference,text)}"
        }.joinToString("\n\n")
    }
    private lateinit var suggestion:Button
    private lateinit var formatting:CheckBox
    private lateinit var punctuation:CheckBox
    private val dictionary by lazy { getSharedPreferences("corrections",MODE_PRIVATE) }
    private fun offer(){
        val before=transcript.text.toString()
        val after=Review.suggest(before,dictionary.all.mapValues { it.value.toString() })
        suggestion.visibility=if(before==after) View.GONE else View.VISIBLE
        suggestion.text="Review corrections • திருத்தம்"
        suggestion.setOnClickListener {
            AlertDialog.Builder(this).setTitle("Use this text?").setMessage(after)
                .setNegativeButton("Keep original",null).setPositiveButton("Apply"){_,_->
                    if(transcript.text.toString()==before)transcript.setText(after)
                }.show()
        }
    }
    private var busy = false
    private val navy = Color.rgb(16,52,75)
    private val teal = Color.rgb(0,111,97)
    private fun dp(n:Int) = (resources.displayMetrics.density*n).toInt()

    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val keyboard="com.universalrp.tamilkeyboard.experimental"
        val fromKeyboard=callingPackage==keyboard && packageManager.checkSignatures(packageName,keyboard)==android.content.pm.PackageManager.SIGNATURE_MATCH
        val english=if(fromKeyboard) intent.getStringExtra("language")=="en" else getPreferences(MODE_PRIVATE).getBoolean("english",false)
        val page = ScrollView(this).apply { setBackgroundColor(Color.rgb(241,247,248)) }
        if(Build.VERSION.SDK_INT >= 35) page.setOnApplyWindowInsetsListener { v,w ->
            val i=w.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
            v.setPadding(i.left,i.top,i.right,i.bottom); w
        }
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(20),dp(24),dp(20),dp(24)) }
        page.addView(root)
        var body=root
        fun label(value:String,size:Int=16)=TextView(this).apply {
            text=value; textSize=size.toFloat(); setTextColor(navy);setPadding(0,dp(6),0,dp(6));body.addView(this)
        }
        fun button(value:String,click:()->Unit)=Button(this).apply {
            text=value; isAllCaps=false;setTextColor(Color.WHITE);backgroundTintList=android.content.res.ColorStateList.valueOf(teal)
            minHeight=dp(54);setOnClickListener { click() };body.addView(this)
        }
        label("RP IDEAS    /    OFFLINE   •   0.8",13).setTextColor(teal)
        label("Speech Recognition",28)
        val nav=LinearLayout(this);root.addView(nav)
        val sections=List(4){ index -> LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL;visibility=if(index==0)View.VISIBLE else View.GONE;root.addView(this)
        } }
        listOf("Speak","Lab","Teach","Setup").forEachIndexed { index,name ->
            nav.addView(Button(this).apply {
                text=name;isAllCaps=false;setPadding(0,0,0,0);setTextColor(navy)
                setOnClickListener {
                    if(busy && index!=0){android.widget.Toast.makeText(this@MainActivity,"Finish recording or cancel first",Toast.LENGTH_SHORT).show();return@setOnClickListener}
                    sections.forEachIndexed { i,v->v.visibility=if(i==index)View.VISIBLE else View.GONE }
                    page.scrollTo(0,0)
                    if(index==0 && transcript.length()<=5000)offer()
                }
            },LinearLayout.LayoutParams(0,dp(50),1f))
        }
        body=sections[0]
        val modelLabel=label("",14)
        language=RadioGroup(this).apply {
            orientation=RadioGroup.HORIZONTAL
            listOf("தமிழ்","English").forEach { name ->
                addView(RadioButton(this@MainActivity).apply { id=View.generateViewId();text=name;minHeight=dp(48);setTextColor(navy) },LinearLayout.LayoutParams(0,-2,1f))
            }
            val prefs=getPreferences(MODE_PRIVATE)
            check(getChildAt(if(english) 1 else 0).id)
            if(!fromKeyboard) setOnCheckedChangeListener { _,checked -> prefs.edit().putBoolean("english",checked==getChildAt(1).id).apply() }
            body.addView(this)
        }
        modelLabel.text="தமிழ் • IndicConformer   /   English • Whisper Tiny"
        status=label("Ready • Speak for up to 20 seconds, then tap Stop.",17)
        level=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply { body.addView(this,-1,dp(18)) }
        body=sections[3]
        label("Settings • அமைப்புகள்",21)
        fun option(key:String,title:String,default:Boolean)=CheckBox(this).apply {
            val prefs=getPreferences(MODE_PRIVATE)
            text=title
            isChecked=prefs.getBoolean(key,default)
            setOnCheckedChangeListener { _,value -> prefs.edit().putBoolean(key,value).apply() }
            body.addView(this)
        }
        formatting=option("latin","Write familiar Tamil loanwords in English",false)
        punctuation=option("period","Add a full stop after each Tamil clip",true)
        silence=CheckBox(this).apply {
            text="Stop after 1.5 s quiet • optional";body.addView(this)
        }
        body=sections[0]
        action=button("Start recording • தொடங்கு") {
            if(busy) { stop=true;action.isEnabled=false;status.text="Finishing…" }
            else if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),1)
            else record()
        }
        cancel=button("Cancel • ரத்து") { reset("Cancelled • audio discarded") }
        cancel.visibility=View.GONE
        stats=label("16 kHz • Local processing • No recording history",14)
        original=label("",14).apply { visibility=View.GONE; setTextIsSelectable(true) }
        transcript=EditText(this).apply {
            hint="Your transcript • உரை";minLines=4;gravity=Gravity.TOP;setTextColor(navy);isSaveEnabled=false
            importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO;body.addView(this)
        }
        if(fromKeyboard) button("Return to keyboard • விசைப்பலகைக்கு அனுப்பு") {
            val result=transcript.text.toString().trim()
            if(!busy && result.length in 1..5000) {
                setResult(RESULT_OK,android.content.Intent().putExtra("text",result))
                finish()
            } else status.text="Finish recording and review 1–5000 characters first."
        }
        suggestion=button("Review corrections") { offer() }
        suggestion.visibility=View.GONE
        transcript.addTextChangedListener(object:android.text.TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){}
            override fun afterTextChanged(s:android.text.Editable?){ if(s!=null && s.length<=5000)offer() else suggestion.visibility=View.GONE }
        })
        button("Copy text • நகலெடு") {
            if(transcript.text.isNotBlank())getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Transcript",transcript.text.toString()))
        }
        button("Clear text • அழி") { transcript.text.clear();original.text="";original.visibility=View.GONE }
        label("No internet access. Audio stays in memory. Check names and numbers before using the text.",14)
        body=sections[1]
        label("Recognition lab • ஒப்பீடு",21)
        label("Last clip only, in memory until you leave. Select language in Speak to retry. Compare results without changing your transcript.",14)
        button("▶ Play last recording") { if(!busy)playback() }
        button("Stop playback") {player?.release();player=null}
        button("Delete audio and results") { if(!busy)clearClip() }
        button("Retry last clip • current mode") { if(!busy)clip?.let {record(it)} }
        expected=EditText(this).apply {
            hint="What did you say? • optional";isSaveEnabled=false
            filters=arrayOf(android.text.InputFilter.LengthFilter(500));body.addView(this)
        }
        button("Score • word and character errors") { report() }
        lab=label("",16).apply { setTextIsSelectable(true) }
        body=sections[2]
        label("Teach • கற்றுக்கொடு",21)
        label("Save a phrase and preferred spelling on this phone. Changes are offered for review, not applied automatically. Tap a rule to remove it.",15)
        fun field(title:String)=EditText(this).apply {
            hint=title;isSaveEnabled=false;filters=arrayOf(android.text.InputFilter.LengthFilter(80));body.addView(this)
        }
        val from=field("Recognised phrase");val to=field("Preferred spelling")
        val rules=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        fun refresh(){
            rules.removeAllViews()
            dictionary.all.toSortedMap().forEach { (key,value)->
                rules.addView(Button(this).apply {text="$key → $value   ×";isAllCaps=false
                    setOnClickListener {dictionary.edit().remove(key).apply();refresh()}
                })
            }
        }
        button("Save correction") {
            val a=from.text.toString().trim();val b=to.text.toString().trim()
            if(a.isBlank() || b.isBlank() || a==b)from.error="Enter two different phrases"
            else if(!dictionary.contains(a) && dictionary.all.size>=100)from.error="100 rules • remove one first"
            else {dictionary.edit().putString(a,b).apply();from.text.clear();to.text.clear();refresh()}
        }
        body.addView(rules);refresh()
        body=sections[3]
        button("Guide • வழிகாட்டி") {
            AlertDialog.Builder(this).setTitle("Offline dictation • குரல் தட்டச்சு").setMessage(
                "Choose தமிழ் or English in Speak. Tap Start, allow microphone access, speak for up to 20 seconds and tap Stop. Edit before copying. Each clip adds a line.\n\nUse Lab to replay or retry before leaving the app. Teach stores spelling suggestions on this device. English formatting replaces known words only.\n\nமொழியைத் தேர்ந்தெடுத்து தொடங்கு என்பதை அழுத்தவும். ஒலிவாங்கி அனுமதி கொடுத்துப் பேசவும். 20 வினாடிக்குள் நிறுத்தவும். நகலெடுக்கும் முன் உரையைச் சரிபார்க்கவும். இணையம் தேவையில்லை.")
                .setPositiveButton("OK",null).show()
        }
        button("About & licences") {
            val notices=listOf("indic","whisper","sherpa","onnx").joinToString("\n\n") { name -> name+"\n"+assets.open("$name.txt").bufferedReader().use { it.readText() } }
            AlertDialog.Builder(this).setTitle("RP Speech Recognition Engine").setMessage("Rameshprathap R • RP Ideas • v0.8\nAI4Bharat IndicConformer Tamil • Transly CTC int8 conversion. OpenAI Whisper Tiny via k2-fsa sherpa-onnx and ONNX Runtime. Experimental offline transcription.\n\n$notices").setPositiveButton("Close",null).show()
        }
        setContentView(page)
        if(fromKeyboard && state==null) status.text="Tamilan Keyboard • Tap Start, review the text, then return it to the keyboard."
    }
    override fun onRequestPermissionsResult(requestCode:Int, permissions:Array<out String>, grantResults:IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        status.text=if(grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) "Ready • tap Start to record" else "Allow microphone in Android app settings to record."
    }
    private fun reset(message:String) {
        session++;stop=true;busy=false;action.isEnabled=true;action.text="Start recording • தொடங்கு"
        cancel.visibility=View.GONE;level.progress=0;status.text=message
        for(i in 0 until language.childCount)language.getChildAt(i).isEnabled=true
    }
    override fun onPause(){ if(busy)reset("Stopped • audio discarded");clearClip();super.onPause() }
    override fun onDestroy(){worker.execute { engine?.release();engine=null };worker.shutdown();super.onDestroy()}

    private fun record(replay:FloatArray?=null, overrideLimit:Int?=null){
        if(replay==null)clearClip() else {player?.release();player=null}
        val autoStop=silence.isChecked
        val id=++session
        val mode=listOf("ta","en")[language.indexOfChild(language.findViewById<View>(language.checkedRadioButtonId))]
        val lang=mode
        val useLatin=lang=="ta" && formatting.isChecked
        val addPeriod=lang=="ta" && punctuation.isChecked
        val size=if(lang=="ta") "indic" else "tiny"
        val limit=overrideLimit ?: if(lang=="ta") 16 else 6
        val key="$size:$lang"
        busy=true;stop=false;cancel.visibility=View.VISIBLE;action.text="Stop & transcribe • நிறுத்து"
        for(i in 0 until language.childCount)language.getChildAt(i).isEnabled=false
        if(replay!=null) {
            action.isEnabled=false
            lab.text="Comparing • $size…";lab.announceForAccessibility(lab.text)
        }
        status.text=if(replay==null) "Opening microphone…" else "Comparing the same recording…"
        fun ui(block:()->Unit)=runOnUiThread { if(session==id)block() }
        worker.execute {
            try {
                if(session!=id)return@execute
                val audio=replay ?: capture(id,autoStop) { seconds,peak -> ui { level.progress=peak;status.text="Listening • $seconds / 20 s" } }
                if(session!=id)return@execute
                require(audio.size>=8000){"Speak for at least half a second"}
                require(audio.any { abs(it)>0.002f }){"No microphone signal • check Android microphone access"}
                ui { action.isEnabled=false;level.progress=0;status.text="Transcribing on this phone…" }
                val start=SystemClock.elapsedRealtime()
                if(engine==null || loaded!=key){
                    engine?.release();engine=null
                    val model=if(size=="indic") OfflineModelConfig(
                        nemo=OfflineNemoEncDecCtcModelConfig(model="indic/indicconformer-ta-int8-matmul.onnx"),
                        tokens="indic/indicconformer-ta-tokens.txt",numThreads=3
                    ) else OfflineModelConfig(whisper=OfflineWhisperModelConfig(
                        encoder="whisper/$size-encoder.int8.onnx",decoder="whisper/$size-decoder.int8.onnx",language=lang),
                        tokens="whisper/$size-tokens.txt",modelType="whisper",numThreads=3)
                    engine=OfflineRecognizer(assets,OfflineRecognizerConfig(modelConfig=model));loaded=key
                }
                if(session!=id)return@execute
                val recognizer=checkNotNull(engine)
                val ready=SystemClock.elapsedRealtime()
                val stream=recognizer.createStream()
                val result=try {
                    if(size!="indic")stream.setOption("max_tokens_per_second",limit.toString())
                    stream.acceptWaveform(audio,16000);recognizer.decode(stream);recognizer.getResult(stream)
                } finally { stream.release() }
                val elapsed=SystemClock.elapsedRealtime()-ready
                ui {
                    val raw=result.text.trim()
                    val words=if(useLatin) MixedText.format(raw) else raw
                    val text=if(addPeriod && words.isNotBlank() && words.last() !in ".!?…") "$words." else words
                    val loop=Review.suspicious(raw)
                    original.text=if(loop) "Repetition detected • withheld. See Lab for raw text." else if(raw!=text) "Before formatting: $raw" else ""
                    original.visibility=if(loop || raw!=text) View.VISIBLE else View.GONE
                    clip=audio
                    val tag=if(size=="indic") "Tamil CTC" else "$limit/s"
                    runs["$mode • $size • $tag"]=raw to elapsed
                    if(raw!=text)runs["Formatted • $size • $tag"]=text to elapsed
                    report()
                    if(replay==null && !loop && text.isNotBlank()) {
                        if(transcript.text.isNotBlank())transcript.append("\n")
                        transcript.append(text)
                    }
                    val peak=audio.maxOf { abs(it) }
                    val signal=when { peak>=0.999f -> "Peak near clipping"; peak<0.03f -> "Low signal"; else -> "Signal OK" }
                    stats.text="$signal • $size • Audio ${audio.size/16} ms • Load ${ready-start} ms • Decode $elapsed ms • ${result.lang}"
                    reset(if(loop) "Repeated output • retry in Lab" else if(replay!=null) "Compared • see Lab" else if(text.isBlank())"No words detected" else "Done • review and edit below")
                }
            } catch(e:Exception){ui {
                reset(e.message ?: "Could not record or decode")
                if(replay!=null){report();lab.append("\nComparison failed • see Speak")}
            }}
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun capture(id:Int, autoStop:Boolean, update:(Int,Int)->Unit):FloatArray {
        val mono=AudioFormat.CHANNEL_IN_MONO
        val pcm=AudioFormat.ENCODING_PCM_16BIT
        val min=AudioRecord.getMinBufferSize(16000,mono,pcm)
        check(min>0){"16 kHz microphone unavailable"}
        val recorder=AudioRecord(MediaRecorder.AudioSource.MIC,16000,mono,pcm,maxOf(min,8192))
        try {
            check(recorder.state==AudioRecord.STATE_INITIALIZED){"Microphone not ready"}
            recorder.startRecording()
            check(recorder.recordingState==AudioRecord.RECORDSTATE_RECORDING){"Microphone busy"}
            val samples=FloatArray(20*16000);val buf=ShortArray(1600);var n=0
            var lastVoice=-1
            var end=samples.size
            while(id==session && n<end){
                // A manual stop retains up to 300 ms of final consonants. Cancel bypasses it.
                if(stop)end=minOf(end,n+4800)
                val count=recorder.read(buf,0,minOf(buf.size,samples.size-n))
                check(count>0){"Microphone interrupted"}
                var peak=0
                for(i in 0 until count){samples[n++]=buf[i]/32768f;peak=maxOf(peak,abs(buf[i].toInt()))}
                if(peak>600)lastVoice=n
                if(autoStop && lastVoice>=0 && n-lastVoice>=24000) break
                update(n/16000,(peak/100).coerceAtMost(100))
            }
            return samples.copyOf(n)
        } finally { recorder.release() }
    }
}
