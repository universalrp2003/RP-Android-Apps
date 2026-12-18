package com.universalrp.announcer

const val TAPO="com.tplink.iot"
enum class Event(val en:String,val ta:String,val pattern:String){
    PERSON("Person detected","ஒருவர் தென்படுகிறார்","person"),
    VEHICLE("Vehicle detected","வாகனம் தென்படுகிறது","vehicle"),
    LINE("Line crossing detected","எல்லைக் கோடு கடக்கப்பட்டுள்ளது","(?:a )?line[- ]crossing(?: event)?"),
    MOTION("Motion detected","அசைவு தெரிகிறது","motion"),
    PET("Pet detected","செல்லப்பிராணி தென்படுகிறது","pet"),
    AREA("Area intrusion detected","கண்காணிப்புப் பகுதியில் நுழைவு பதிவானது","(?:an )?area intrusion(?: event)?"),
    BABY("Baby crying","குழந்தை அழும் சத்தம்","baby crying"),
    GLASS("Glass break","கண்ணாடி உடையும் சத்தம்","glass break(?:ing)?"),
    DOG("Dog barking","நாய் குரைக்கும் சத்தம்","dog bark(?:s|ing)?"),
    CAT("Cat meowing","பூனை கத்தும் சத்தம்","cat meow(?:s|ing)?"),
    TAMPER("Camera tampering alert","கேமரா தொடர்பான எச்சரிக்கை","camera tampering")
}
fun classify(pkg:String,fields:List<String>):Event? {
    if(pkg!=TAPO)return null
    return Event.entries.singleOrNull{e->fields.any{Regex("(?:^|[:|\\n]\\s*)${e.pattern} (?:was |has been )?detected\\b",RegexOption.IGNORE_CASE).containsMatchIn(it.trim())}}
}
fun matchCamera(names:List<String>,fields:List<String>):Int? = names.indices.singleOrNull{i->
    names[i].isNotBlank() && fields.any{line->line.split('|',':','\n').any{cameraKey(it).equals(cameraKey(names[i]),true)}}
}
class Gate {
    private val last=mutableMapOf<Pair<Int,Event>,Long>()
    fun allow(camera:Int,event:Event,now:Long,delay:Int):Boolean {
        fun recent(e:Event,seconds:Int)=last[camera to e]?.let{now-it<seconds*1000L}?:false
        if(recent(event,delay))return false
        if(event==Event.LINE && recent(Event.PERSON,20))return false
        last[camera to event]=now
        return true
    }
}

fun cameraKey(s:String)=java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFC)
    .replace(Regex("""\p{Cf}"""),"").replace(Regex("""[\s\p{Z}]+""")," ").trim(' ','"','“','”')
fun discovered(fields:List<String>)=fields.mapNotNull {
    Regex("""^["“]([^"”]{1,120})["”]\s*:""").find(it.trim())?.groupValues?.get(1)?.let(::cameraKey)
}.distinct().singleOrNull()

val sensitive=Regex("""(?i)otp|passcode|password|one.time|verification|security code|\bpin\b|cvv|account|balance|card number|கடவுச்சொல்|குறியீடு|(?:\p{Nd}[\s.\-]*){4}""")
fun announcement(app:String,title:String,body:String,mode:Int,keyword:String="",phrase:String=""):String {
    val raw="$title $body"
    if(mode==0 || sensitive.containsMatchIn(raw)) return app
    if(keyword.isNotBlank() && phrase.isNotBlank() && raw.contains(keyword,true))return phrase
    val heading=listOf(app,title).filter{it.isNotBlank()}.distinct().joinToString(". ")
    if(mode==1 || body.isBlank() || title==body)return heading
    if(mode==4)return "$heading. "+body.replace(Regex("""(?i)(https?://|www\.)\S+"""),"").trim()
    if(mode==3)return "$heading. $body"
    val short=body.replace(Regex("""(?i)(https?://|www\.)\S+"""),"").trim()
        .split(Regex("""(?<=[.!?])\s+|\n"""),limit=2).first().take(120)
    return "${heading.take(80)}. $short"
}

fun smartMedia(body:String,ta:Boolean):String? {
    val text=body.trim().replace(Regex("^[^a-zA-Z0-9\\p{L}]+"),"")
    Regex("(?i)(?:sent )?(\\d{1,3}) photos?").matchEntire(text)?.let{
        return it.groupValues[1]+if(ta)" படங்கள்" else " photos"
    }
    val kind=when {
        Regex("""(?i)https?://(?:www\.)?(?:flipkart.com|fkrt.it)/""").containsMatchIn(text)->"Flipkart link" to "ஃபிளிப்கார்ட் இணைப்பு"
        Regex("""(?i)https?://(?:www\.)?(?:maps.app.goo.gl/|google.com/maps/)""").containsMatchIn(text)->"Map link" to "இருப்பிட இணைப்பு"
        Regex("""(?i)https?://drive.google.com/""").containsMatchIn(text)->"Drive link" to "கோப்பு இணைப்பு"
        text.matches(Regex("(?i)(?:sent a )?voice message( \\(\\d+:\\d+\\))?"))->"Voice message" to "குரல் செய்தி"
        text.equals("Photo",true)->"Photo" to "படம்"
        text.equals("Video",true)->"Video" to "காணொளி"
        text.equals("Sticker",true)->"Sticker" to "ஸ்டிக்கர்"
        text.contains(Regex("(?i)https?://(?:www\\.)?(?:amzn\\.in|amazon\\.in|amazon\\.com)/"))->"Amazon link" to "அமேசான் இணைப்பு"
        text.contains(Regex("(?i)https?://(?:www\\.)?(?:youtu\\.be|youtube\\.com)/"))->"YouTube link" to "யூடியூப் இணைப்பு"
        text.matches(Regex("https?://\\S+"))->"Link" to "இணைய இணைப்பு"
        else->return null
    }
    return if(ta)kind.second else kind.first
}
fun quiet(hour:Int,start:Int,end:Int)=if(start>end)hour>=start||hour<end else hour in start until end

fun cameraKeys(index:Int)=buildList {
    for(prefix in listOf("name","alias","enabled","delay"))add("$prefix$index")
    for(event in Event.entries){
        add("$index$event")
        add("nightPass$index$event")
        for(ta in listOf(true,false))add("custom$index$event$ta")
    }
}
fun sendingStatus(text:String)=Regex("""(?i)sending(?: (?:messages?|(?:\d+ )?files?)(?: to .+)?)?[.…]*""").matches(text.trim())
fun photoUpdate(text:String)=Regex("""(?i)(?:📷\s*)?sent \d{1,3} photos?""").matches(text.trim())
fun replacement(lines:String,source:String,exact:Boolean=false):String? {
    for(line in lines.lineSequence().take(50)){
        val key=line.substringBefore('=').trim()
        val value=line.substringAfter('=',"").trim()
        if(key.isBlank() || value.isBlank())continue
        if(if(exact)source.equals(key,true) else source.contains(key,true))return value.take(160)
    }
    return null
}

fun screenMode(mode:Int,interactive:Boolean,locked:Boolean,offOnly:Boolean,normalOff:Boolean,nameOnly:Boolean):Int? {
    if(interactive && offOnly)return null
    if(!locked || mode==0 || (!interactive && normalOff))return mode
    return if(nameOnly)0 else null
}

fun profileAllows(profile:Int,interactive:Boolean,wired:Boolean,bluetooth:Boolean)=when(profile){
    0 -> !interactive
    1 -> true
    2 -> wired
    3 -> bluetooth
    4 -> interactive
    else -> false
}
fun naturalMedia(sender:String,media:String):String {
    val action=when {
        media.endsWith("படங்கள்")->media.removeSuffix("படங்கள்")+"படங்களை அனுப்பியுள்ளார்"
        media.endsWith("இணைப்பு")->media.removeSuffix("இணைப்பு")+"இணைப்பை அனுப்பியுள்ளார்"
        media=="குரல் செய்தி"->"குரல் செய்தியை அனுப்பியுள்ளார்"
        media=="படம்"->"படத்தை அனுப்பியுள்ளார்"
        media=="காணொளி"->"காணொளியை அனுப்பியுள்ளார்"
        else->media
    }
    return "$sender $action".trim()
}

// Literal pairs, not regex or substrings: Gate 1 must not match Gate 10.
fun cameraPhrase(rules: String, title: String, message: String): String? {
    if (title.isBlank() || message.isBlank()) return null
    for (line in rules.lineSequence()) {
        val parts = line.split('|').map { it.trim() }
        if (parts.size != 3 || parts.any { it.isEmpty() }) continue
        if (parts[0].equals(title.trim(), true) && (parts[1].equals(message.trim(), true) || (parts[1].startsWith("@") && signal(message)?.name == parts[1].drop(1)))) {
            return parts[2].take(160)
        }
    }
    return null
}

enum class Signal(val en:String,val ta:String,val pattern:String) {
    PERSON("Person detected","ஒருவர் தென்படுகிறார்","(?:person|human|human shape) detected|someone is approaching"),
    MOTION("Motion detected","அசைவு தெரிகிறது","(?:motion|movement) detected"),
    VEHICLE("Vehicle detected","வாகனம் தெரிகிறது","vehicle detected"),
    OFFLINE("Camera offline","கேமரா இணைப்பு துண்டிக்கப்பட்டது","(?:camera |device )?(?:is )?(?:offline|disconnected)"),
    ONLINE("Camera back online","கேமரா மீண்டும் இணைந்தது","(?:camera |device )?(?:is )?(?:back )?online"),
    STORAGE("Memory card error","நினைவக அட்டை பிழை","(?:memory|sd) card error"),
    FULL("Storage full","சேமிப்பிடம் நிரம்பியது","storage (?:is )?full"),
    POWER("Low battery","மின்கலம் குறைவு","low battery|battery (?:is )?low"),
    RECORD("Recording failed","பதிவு தோல்வி","recording (?:failed|failure)"),
    TAMPER("Camera tampering","கேமராவில் தலையீடு","camera tampering(?: detected)?")
}
private val signals = Signal.entries.associateWith { Regex("(?:${it.pattern})[.!]?(?: at [0-9: ]+(?:am|pm)?)?", RegexOption.IGNORE_CASE) }
fun signal(body:String) = signals.entries.firstOrNull { it.value.matches(body.trim()) }?.key
fun safeField(value:String) = value.isNotBlank() && value.length<=160 && value.none { it in "|\r\n" }
fun sceneAllows(scene:Int,member:Boolean,camera:Boolean,priority:Int,family:Boolean,headset:Boolean) = when(scene) {
    0 -> true
    1 -> member || camera || family
    2 -> member || priority>=2
    3 -> member || priority==3
    4 -> camera && member
    5 -> headset
    else -> false
}
internal class Burst {
    private val seen = mutableSetOf<Pair<Long,Int>>()
    var photos = 0
    val count get() = seen.size
    fun add(time:Long, text:String) {
        if (count<100 && seen.add(time to text.hashCode()) && text.trim().removePrefix("📷").trim().equals("Photo",true)) photos++
    }
    fun summary(heading:String,ta:Boolean):String {
        val messages=count-photos
        return listOf(heading, if(messages==0) "" else if(ta) "$messages செய்திகள்" else if(messages==1) "1 message" else "$messages messages",
            if(photos==0) "" else if(ta) "$photos படங்கள்" else if(photos==1) "1 photo" else "$photos photos").filter { it.isNotBlank() }.joinToString(". ")
    }
}
