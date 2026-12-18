package com.universalrp.announcer

import android.content.Context
import org.json.JSONObject

private fun setting(key:String)=when {
    key.matches(Regex("(cameraRules|label|sender|alias|names|word|phrase|rules|people|pronounce):.+|(name|alias)[0-9]+|custom[0-9]+[A-Z_]+(true|false)"))->"text"
    key.matches(Regex("(profile|mode|priority):.+|profile|start|end|stopWhen|count|delay[0-9]+"))->"number"
    key.matches(Regex("(scene[1-4]|bundle|cameraOnly|cameraLocked|allow|normalOff|locked|groups|hide|family):.+|tapoHealth|speech|night|summary|privateRoute|offOnly|enabled[0-9]+|(nightPass)?[0-9]+[A-Z_]+"))->"switch"
    else->null
}
fun Context.exportRules()=JSONObject().put("announcer",1).put("rules",JSONObject(prefs.all.filterKeys{setting(it)!=null})).toString()
fun Context.restoreRules(text:String){
    val root=JSONObject(text);require(root.getInt("announcer")==1)
    val rules=root.getJSONObject("rules")
    val edit=prefs.edit().putBoolean("on",false)
    prefs.all.keys.filter{setting(it)!=null}.forEach{edit.remove(it)}
    for(key in rules.keys()){
        val value=rules.get(key)
        when(setting(key)){
            "switch"->edit.putBoolean(key,value as Boolean)
            "text"->edit.putString(key,(value as String).also{require(it.length<=8000)})
            "number"->{
                val max=when{key=="count"->500;key.startsWith("delay")->180;key=="start"||key=="end"->23;key.startsWith("priority")->3;key.startsWith("profile:")->5;else->4}
                require(value is Int && value in (if(key=="count")1 else 0)..max)
                edit.putInt(key,value)
            }
            else->error("Unknown setting")
        }
    }
    check(edit.commit())
}
