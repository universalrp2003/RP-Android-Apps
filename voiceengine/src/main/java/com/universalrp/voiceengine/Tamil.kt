package com.universalrp.voiceengine

private val small="பூஜ்ஜியம் ஒன்று இரண்டு மூன்று நான்கு ஐந்து ஆறு ஏழு எட்டு ஒன்பது பத்து பதினொன்று பன்னிரண்டு பதின்மூன்று பதினான்கு பதினைந்து பதினாறு பதினேழு பதினெட்டு பத்தொன்பது".split(' ')
private val tens="x x இருபது முப்பது நாற்பது ஐம்பது அறுபது எழுபது எண்பது தொண்ணூறு".split(' ')
private val hundreds="x நூறு இருநூறு முந்நூறு நானூறு ஐந்நூறு அறுநூறு எழுநூறு எண்ணூறு தொள்ளாயிரம்".split(' ')
fun number(n:Int):String {
    require(n>=0)
    if(n<20)return small[n]
    if(n<100){
        val t=tens[n/10]
        return if(n%10==0)t else t.dropLast(2)+(if(n>=90)"ற்று " else "த்து ")+small[n%10]
    }
    if(n<1000){
        val h=hundreds[n/100]
        return if(n%100==0)h else h.dropLast(2)+(if(n>=900)"த்து " else "ற்று ")+number(n%100)
    }
    val unit=when{n>=10000000->10000000;n>=100000->100000;else->1000}
    val tail=n%unit
    val prefix=if(n/unit==1)"ஒரு" else number(n/unit)
    val name=when(unit){10000000->if(tail==0)"கோடி" else "கோடியே";100000->if(tail==0)"லட்சம்" else "லட்சத்து";else->if(tail==0)"ஆயிரம்" else "ஆயிரத்து"}
    return "$prefix $name"+if(tail==0)"" else " "+number(tail)
}
private val numeric=Regex("""(?<![\p{L}\p{M}0-9])(?:(₹|ரூபாய்|ரூ\.)\s*)?([0-9]+(?:,[0-9]+)*)(?:\.([0-9]+))?(?:\s*(%|kg|km|V|ரூபாய்))?(?![\p{L}\p{M}0-9])""")
private val months="ஜனவரி பிப்ரவரி மார்ச் ஏப்ரல் மே ஜூன் ஜூலை ஆகஸ்ட் செப்டம்பர் அக்டோபர் நவம்பர் டிசம்பர்".split(' ')
fun spokenTamil(text:String, casual:Boolean=false):String {
    val dated=Regex("""\b(\d{1,2})\s*[/⁄∕／-]\s*(\d{1,2})\s*[/⁄∕／-]\s*(\d{4})\b""").replace(text){m->
        val (day,month,year)=m.destructured
        runCatching{val date=java.time.LocalDate.of(year.toInt(),month.toInt(),day.toInt());"${number(date.dayOfMonth)} ${months[date.monthValue-1]} ${number(date.year).replace("இரண்டு ஆயிரத்து", "இரண்டாயிரத்து").replace("இருபத்து ஆறு","இருபத்தாறு")}"}.getOrDefault(m.value)
    }
    val timed=Regex("""(?i)(?<![\d:])([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?(?:\s*(AM|PM))?(?![\d:])""").replace(dated){m->
        val (h,min,sec,ap)=m.destructured
        if(ap.isNotEmpty() && h.toInt() !in 1..12)return@replace m.value
        val hour=if(ap.isEmpty())h.toInt() else h.toInt()%12+if(ap.equals("PM",true))12 else 0
        val period=when(hour){in 1..5->"அதிகாலை";in 6..11->"காலை";in 12..15->"மதியம்";in 16..18->"மாலை";0->"நள்ளிரவு";else->"இரவு"}
        val h12=(hour+11)%12+1
        val base=if(h12==1)"ஒரு" else number(h12)
        val pause=if(dated.take(m.range.first).trimEnd().lastOrNull()?.code?.let{it in 0xb80..0xbff}==true) ", " else ""
        val prefix="$pause$period "
        if(casual && (sec.isEmpty() || sec=="00")){
            if(min=="30")return@replace prefix+"ஒன்றரை இரண்டரை மூன்றரை நாலரை ஐந்தரை ஆறரை ஏழரை எட்டரை ஒன்பதரை பத்தரை பதினொன்றரை பன்னிரண்டரை".split(' ')[h12-1]+" மணி"
            if(min=="15" || min=="45"){
                val stem="ஒன்றே இரண்டே மூன்றே நாலே ஐந்தே ஆறே ஏழே எட்டே ஒன்பதே பத்தே பதினொன்றே பன்னிரண்டே".split(' ')[h12-1]
                return@replace prefix+stem+if(min=="15")" கால் மணி" else " முக்கால் மணி"
            }
        }
        fun duration(value:String,unit:String)=when(value){"","00"->"";"01"->" ஒரு $unit";else->" ${number(value.toInt())} ${if(unit=="நிமிடம்")"நிமிடங்கள்" else "விநாடிகள்"}"}
        "$prefix$base மணி"+duration(min,"நிமிடம்")+duration(sec,"விநாடி")
    }
    return numeric.replace(timed){m->
        val (prefix,raw,fraction,suffix)=m.destructured
        if(',' in raw && !raw.matches(Regex("""\d{1,3}(?:,\d{2})*,\d{3}|\d{1,3}(?:,\d{3})+""")))return@replace m.value
        val digits=raw.replace(",","")
        fun spell(s:String)=s.map{small[it-'0']}.joinToString(" ")
        val money=prefix.isNotEmpty()||suffix=="ரூபாய்"
        val value=if(digits.length>9 || (digits.startsWith('0') && digits.length>1) || timed.take(m.range.first).takeLast(12).trimEnd().endsWith("OTP",true))spell(digits) else number(digits.toInt())
        if(money && fraction.length<=2){
            val coins=fraction.padEnd(2,'0').toInt()
            value+" ரூபாய்"+if(coins==0)"" else " ${number(coins)} காசுகள்"
        }else value+(if(fraction.isBlank())"" else " புள்ளி "+spell(fraction))+when(suffix){"%"->" சதவீதம்";"kg"->" கிலோ";"km"->" கிலோமீட்டர்";"V"->" வோல்ட்";else->if(money)" ரூபாய்" else ""}
    }
}

fun useTamilNumbers(text:String, tamilVoice:Boolean, auto:Boolean, enabled:Boolean):Boolean {
    if(!enabled || text.none { it.isDigit() }) return false
    val numericOnly=text.replace(Regex("""(?i)\b(?:am|pm|kg|km|v)\b"""),"").none { it.isLetter() }
    return numericOnly || tamilVoice || (auto && text.any { it.code in 0xb80..0xbff })
}

private val clockPattern=Regex("""(?i)(?<![\d:])([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?(?:\s*(AM|PM))?(?![\d:])""")

/**
 * English clock first, then Tamil numbers for everything else. The spoken English clock
 * phrase is placeholder-protected so spokenTamil never re-converts its digits
 * ("9 oh 5 PM" must not become Tamil words).
 */
fun spokenWithEnglishClock(text:String, casual:Boolean=false):String {
    val spoken=mutableListOf<String>()
    val marker="\uE000CLOCK\uE001"
    val marked=clockPattern.replace(text){ m ->
        spoken += englishClock(m.value)
        marker
    }
    if(spoken.isEmpty()) return spokenTamil(text,casual)
    val converted=spokenTamil(marked,casual)
    var index=0
    return Regex(Regex.escape(marker)).replace(converted){ spoken[index++] }
}

fun englishClock(text:String)=clockPattern.replace(text){m->
    val (h,min,sec,ap)=m.destructured
    val hour=h.toInt()
    if(ap.isNotEmpty() && hour !in 1..12)return@replace m.value
    val minutes=when{min=="00"->"";min.startsWith('0')->" oh ${min.last()}";else->" $min"}
    val seconds=if(sec==""||sec=="00")"" else " and ${sec.toInt()} seconds"
    val period=ap.ifBlank{if(hour<12)"AM" else "PM"}
    "${(hour+11)%12+1}$minutes$seconds $period"
}
