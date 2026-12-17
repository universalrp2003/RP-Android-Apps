package com.universalrp.smartvision

import android.graphics.Bitmap
import kotlin.math.abs

internal fun visualQuestion(q:String)=Regex("""\b(what|where|which|how|describe|identify|look|read|show|tell|see|colour|color|repeat|again|change|count|is|are|can)\b|என்ன|என்[னே]|எங்கே|எங்கு|எது|எத்தனை|சொல்|பார்|படி|வாசி|வண்ண|நிறம்|மாற்ற|மாறி|மீண்டும்|இதியன்ன|இது|இவை""").containsMatchIn(q.lowercase())
internal fun canonical(label:String)=when(val s=label.lowercase().trim()){
    "tv","television","tv monitor"->"television"
    "screen","monitor","computer monitor"->"screen"
    "sofa"->"couch"
    else->s
}
private val translations=mapOf("television" to "தொலைக்காட்சி","screen" to "திரை","onion" to "வெங்காயம்","carrot" to "கேரட்","potato" to "உருளைக்கிழங்கு","cabbage" to "முட்டைக்கோஸ்","vegetables" to "காய்கறிகள்","green herb" to "கீரை","couch" to "சோபா","water filter" to "தண்ணீர் வடிகட்டி","stove" to "அடுப்பு","induction cooktop" to "மின்சார அடுப்பு","mouse" to "கணினி சுட்டி","door" to "கதவு","plate" to "தட்டு","window" to "ஜன்னல்")
internal fun localized(s:String,ta:Boolean)=if(ta)translations[s]?:name(s,true).takeIf{it.any{c->c.code in 0xb80..0xbff}} else s
internal fun sceneLabels(objects:List<OverlayView.Obj>):Map<String,Int>{
    val out=linkedMapOf<String,Int>()
    val valid=objects.filter{it.score>=.58 && it.box.size>=4}.sortedByDescending{it.score}
    for(o in valid){
        val key=canonical(o.name)
        if(key in listOf("wall","floor","tiled floor","ceiling"))continue
        if(valid.any{canonical(it.name)=="television" && overlap(it.box,o.box)>.18f} && key in listOf("screen","person","sign"))continue
        val x=(o.box[0]+o.box[2])/2
        out.putIfAbsent(key,if(x<333)0 else if(x>667)2 else 1)
    }
    return out
}
internal fun narrate(labels:Map<String,Int>,ta:Boolean):String{
    val sentences=labels.mapNotNull{(key,pos)->
        val noun=localized(key,ta)?:return@mapNotNull null
        if(ta)listOf("இடப்புறத்தில்","நடுவில்","வலப்புறத்தில்")[pos]+" $noun இருப்பது போல் தெரிகிறது."
        else "I may see $noun "+listOf("on the left.","in the middle.","on the right.")[pos]
    }
    return sentences.take(2).joinToString(" ").ifBlank{if(ta)"தெளிவாகத் தெரியவில்லை. சற்று அருகில் காட்டுங்கள்." else "I'm not sure. Could you show it closer?"}
}
internal fun edgeScore(b:Bitmap):Long{
    val small=Bitmap.createScaledBitmap(b,112,112,true)
    var score=0L
    for(y in 1..110 step 2)for(x in 1..110 step 2){
        fun green(i:Int)=small.getPixel(i,y) shr 8 and 255
        score+=abs(2*green(x)-green(x-1)-green(x+1))
    }
    return score
}
