package com.universalrp.announcer

const val TAPO="com.tplink.iot"
enum class Event(val en:String,val ta:String,val pattern:String){
    PERSON("Person detected","ஒருவர் தென்படுகிறார்","person"),
    VEHICLE("Vehicle detected","வாகனம் தென்படுகிறது","vehicle"),
    LINE("Line crossing detected","எல்லைக் கோடு கடக்கப்பட்டுள்ளது","(?:a )?line[- ]crossing(?: event)?"),
    MOTION("Motion detected","அசைவு தெரிகிறது","motion"),
    PET("Pet detected","செல்லப்பிராணி தென்படுகிறது","pet"),
    AREA("Area intrusion detected","கண்காணிப்புப் பகுதியில் நுழைவு பதிவானது","(?:an )?area intrusion(?: event)?"),
    TAMPER("Camera tampering alert","கேமரா தொடர்பான எச்சரிக்கை","camera tampering")
}
fun classify(pkg:String,fields:List<String>):Event? {
    if(pkg!=TAPO)return null
    return Event.entries.singleOrNull{e->fields.any{Regex("(?:^|[:|\\n]\\s*)${e.pattern} (?:was |has been )?detected\\b",RegexOption.IGNORE_CASE).containsMatchIn(it.trim())}}
}
fun matchCamera(names:List<String>,fields:List<String>):Int? = names.indices.singleOrNull{i->
    names[i].isNotBlank() && fields.any{line->line.split('|',':','\n').any{it.trim().equals(names[i].trim(),true)}}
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
