package com.universalrp.announcer

import android.app.*
import android.content.*
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

private const val CHANNEL = "announcement_controls"
private const val ID = 110
private const val PERMISSION = android.Manifest.permission.POST_NOTIFICATIONS

class MonitorApp : Application() {
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key?.substringBefore(":") in listOf("on", "panel", "ta", "mute", "scene", "allow", "cameraOnly", "night", "start", "end", "count") || key?.startsWith("name")==true || key?.startsWith("enabled")==true) refreshMonitor()
    }
    override fun onCreate() {
        super.onCreate()
        prefs.registerOnSharedPreferenceChangeListener(changes)
        refreshMonitor()
    }
}

class MonitorAction : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!context.prefs.getBoolean("panel", false)) return
        if(context.getSystemService(KeyguardManager::class.java).isDeviceLocked && intent.action !in listOf("stop","mute"))return
        when (intent.action) {
            "mute" -> context.prefs.edit().putLong("mute", System.currentTimeMillis()+900000).apply()
            "resume" -> context.prefs.edit().putLong("mute",0).apply()
            "scene" -> context.prefs.edit().putInt("scene",(clampSceneIndex(context.prefs.getInt("scene",0))+1)%scenes.size).apply()
            "stop" -> context.prefs.edit().putBoolean("on", false).apply()
            "start" -> context.prefs.edit().putBoolean("on", true).apply()
        }
        context.refreshMonitor()
    }
}

fun Context.refreshMonitor() {
    val manager = getSystemService(NotificationManager::class.java)
    if (!prefs.getBoolean("panel", false)) {
        manager.cancel(ID)
        return
    }
    manager.createNotificationChannel(NotificationChannel(CHANNEL, "Announcement controls", NotificationManager.IMPORTANCE_LOW))
    if (!manager.areNotificationsEnabled() || (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED)) return
    val running = prefs.getBoolean("on", false)
    fun text(en:String, ta:String) = if (prefs.getBoolean("ta", true)) ta else en
    val action = Intent(this, MonitorAction::class.java).setAction(if (running) "stop" else "start")
    val toggle = PendingIntent.getBroadcast(this, 110, action, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val open = PendingIntent.getActivity(this, ID, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val status = when {
        !running -> text("Stopped", "நிறுத்தப்பட்டது")
        !connected.value -> text("Waiting for listener • Tap to check access", "இணைப்புக்காகக் காத்திருக்கிறது")
        else -> text("Connected • Your speech rules apply", "இணைக்கப்பட்டது • வாசிப்பு விதிகள் செயலிலுள்ளன")
    }
    val label = if (running) text("Stop", "நிறுத்து") else text("Start", "தொடங்கு")
    val button = Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.bell), label, toggle)
    if (Build.VERSION.SDK_INT >= 31 && !running) button.setAuthenticationRequired(true)
    val muted = prefs.getLong("mute",0)>System.currentTimeMillis()
    val scene=(if(prefs.getBoolean("ta",true)) tamilScenes else scenes)[clampSceneIndex(prefs.getInt("scene",0))]
    val enabled=prefs.all.filter{it.key.startsWith("allow:") && it.value==true}.keys.map{it.removePrefix("allow:")}
    val cameras=enabled.count{it!=TAPO && isCamera(it)} + if(TAPO in enabled) (0 until prefs.getInt("count",3)).count{prefs.getBoolean("enabled$it",true) && !prefs.getString("name$it","").isNullOrBlank()} else 0
    val stats=getSharedPreferences("daily",0)
    val total=if(stats.getString("day",null)==java.time.LocalDate.now().toString())stats.getInt("total",0) else 0
    val night=if(prefs.getBoolean("night",false)) "${prefs.getInt("start",22)}:00–${prefs.getInt("end",6)}:00" else "—"
    val details="$status • $scene\n${text("Apps","செயலிகள்")} ${enabled.size} • ${text("Camera sources","கேமரா ஆதாரங்கள்")} $cameras • ${text("Today","இன்று")} $total\n${text("Quiet","அமைதி")} $night"
    fun extra(id:String,name:String):Notification.Action {
        val requestCode=when(id){"scene"->112;else->111}
        val pending=PendingIntent.getBroadcast(this,requestCode,Intent(this,MonitorAction::class.java).setAction(id),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val item=Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,R.drawable.bell),name,pending)
        // "mute" must silence instantly from the lock screen; resume/scene keep the unlock gate.
        if(Build.VERSION.SDK_INT>=31 && id!="mute")item.setAuthenticationRequired(true)
        return item.build()
    }
    val notification = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.bell)
        .setContentTitle("RP Smart Announcer").setContentText(status).setContentIntent(open)
        .setStyle(Notification.BigTextStyle().bigText(details))
        .addAction(button.build())
        .addAction(if(muted)extra("resume",text("Resume","தொடர்")) else extra("mute",text("Mute 15 min","15 நிமிடம்")))
        .addAction(extra("scene",text("Next profile","அடுத்த நிலை")))
        .setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true).build()
    manager.notify(ID, notification)
}

@Composable fun MonitorControls(tamil:Boolean) {
    val ctx = LocalContext.current
    var panel by remember { mutableStateOf(ctx.prefs.getBoolean("panel", false)) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        panel = allowed
        ctx.prefs.edit().putBoolean("panel", allowed).apply()
        ctx.refreshMonitor()
    }
    OutlinedButton({
        if (!panel && Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED) request.launch(PERMISSION)
        else {
            panel = !panel
            ctx.prefs.edit().putBoolean("panel", panel).apply()
        }
    }) {
        Text(if (panel) { if (tamil) "அறிவிப்பை மறை" else "Hide ongoing notification" }
             else if (tamil) "தொடங்கு / நிறுத்து அறிவிப்பைக் காட்டு" else "Show ongoing Start / Stop notification")
    }
    if (panel) TextButton({
        ctx.refreshMonitor()
        ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
    }) { Text(if (tamil) "அறிவிப்பு அமைப்புகள்" else "Notification settings") }
}
