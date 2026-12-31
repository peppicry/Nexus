package app.nexus.session

import android.app.*
import android.content.Intent
import androidx.core.app.*
import app.nexus.*
import app.nexus.net.optional

class MonitorService : Service() {
    private val runtime get() = (application as Nexus).runtime
    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "app.nexus.STOP" || runtime.monitor.state.value.mode != Mode.RUNNING) {
            runtime.monitor.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        val manager = NotificationManagerCompat.from(this)
        val channel = "live"
        manager.createNotificationChannel(NotificationChannelCompat.Builder(channel,NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(getString(R.string.monitor)).build())
        val pending = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val stop = PendingIntent.getService(this,1,Intent(this,MonitorService::class.java).setAction("app.nexus.STOP"),pending)
        val open = PendingIntent.getActivity(this,2,Intent(this,MainActivity::class.java),pending)
        val notification = NotificationCompat.Builder(this,channel).setSmallIcon(R.drawable.ic_monitor)
            .setContentTitle("Nexus").setContentText(getString(R.string.running)).setContentIntent(open)
            .addAction(R.drawable.ic_stop,getString(R.string.stop),stop)
            .setOngoing(true).setOnlyAlertOnce(true).build()
        if (optional { startForeground(23,notification) } == null ||
            manager.getNotificationChannelCompat(channel)?.importance == NotificationManagerCompat.IMPORTANCE_NONE) {
            runtime.message.value=R.string.bg_unavailable
            runtime.monitor.pause()
            stopSelf()
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        if (runtime.monitor.state.value.mode == Mode.RUNNING && runtime.monitor.state.value.config?.background == true)
            runtime.monitor.pause()
        super.onDestroy()
    }
}
