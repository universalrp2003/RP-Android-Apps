package com.universalrp.speechengine

import java.text.Normalizer

internal object ErrorRate {
    private fun clean(s:String)=Normalizer.normalize(s.lowercase(),Normalizer.Form.NFC)
        .replace(Regex("[\\p{P}\\s]+")," ").trim()
    private fun <T> rate(a:List<T>,b:List<T>):Int {
        val row=IntArray(b.size+1){it}
        for(i in a.indices){
            var diag=row[0];row[0]=i+1
            for(j in b.indices){
                val old=row[j+1]
                row[j+1]=minOf(old+1,row[j]+1,diag+if(a[i]==b[j])0 else 1)
                diag=old
            }
        }
        return (100*row.last()+a.size/2)/a.size
    }
    fun score(reference:String,output:String):String {
        val a=clean(reference);val b=clean(output)
        if(a.isEmpty())return ""
        val wer=rate(a.split(' '),if(b.isBlank()) emptyList() else b.split(' '))
        val cer=rate(a.replace(" ","").codePoints().toArray().toList(),b.replace(" ","").codePoints().toArray().toList())
        return "Word error $wer% • Character error $cer%"
    }
}
