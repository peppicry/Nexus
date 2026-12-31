package app.nexus.session

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.*
import androidx.core.app.*
import app.nexus.*
import app.nexus.core.*
import app.nexus.net.optional
import java.util.Calendar
import app.nexus.R.string as S

val AlarmRule.label get()=when(this) {
    AlarmRule.LATENCY->S.high_latency;AlarmRule.JITTER->S.high_jitter;AlarmRule.FAILURE->S.high_fail
    AlarmRule.LOST->S.lost;AlarmRule.BACK->S.back_online;AlarmRule.MOBILE->S.to_cell;AlarmRule.WIFI->S.to_wifi
    AlarmRule.WEAK->S.weak_wifi;AlarmRule.ACCESS->S.lost_access;AlarmRule.INTERRUPTED->S.interrupted
}
@SuppressLint("MissingPermission")
fun Context.alert(rule:AlarmRule,p:Alerts) {
    if(!p.enabled || rule !in p.selected || p.muted(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))) return
    optional {
        val manager=NotificationManagerCompat.from(this)
        if(!manager.areNotificationsEnabled()) return
        val id="network_"+p.sound+"_"+p.vibrate
        val channel=NotificationChannelCompat.Builder(id,NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(getString(S.alerts)+" · "+getString(if(p.sound) S.sound else S.off_state)+
                if(p.vibrate) " + "+getString(S.vibration) else "")
            .setVibrationEnabled(p.vibrate)
        if(!p.sound) channel.setSound(null,null)
        manager.createNotificationChannel(channel.build())
        val open=PendingIntent.getActivity(this,2,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
        val note=NotificationCompat.Builder(this,id).setSmallIcon(R.drawable.ic_monitor).setContentIntent(open)
            .setContentTitle("Nexus").setContentText(getString(rule.label)).setAutoCancel(true)
            .setDefaults((if(p.sound) NotificationCompat.DEFAULT_SOUND else 0) or
                (if(p.vibrate) NotificationCompat.DEFAULT_VIBRATE else 0))
        if(!p.sound && !p.vibrate) note.setSilent(true)
        manager.notify(120+rule.ordinal,note.build())
    }
}
