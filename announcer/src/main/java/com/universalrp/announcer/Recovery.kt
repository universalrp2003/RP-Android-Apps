package com.universalrp.announcer

import android.app.job.*
import android.content.*
import android.service.notification.NotificationListenerService

class Recovery:JobService(){
    override fun onStartJob(params:JobParameters):Boolean {
        Review.rows(this)
        val component=ComponentName(this,Listener::class.java)
        if(!connected.value && prefs.getBoolean("on",false))runCatching{
            if(android.os.Build.VERSION.SDK_INT>=27 && !getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(component))return false
            NotificationListenerService.requestRebind(component)
        }
        return false
    }
    override fun onStopJob(params:JobParameters)=false
}
fun Context.ensureRecovery(){
    val scheduler=getSystemService(JobScheduler::class.java)
    if(scheduler.getPendingJob(10)==null)runCatching{
        scheduler.schedule(JobInfo.Builder(10,ComponentName(this,Recovery::class.java)).setPeriodic(900000L).setPersisted(true).build())
    }
}
