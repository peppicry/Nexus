@file:Suppress("DEPRECATION")
package app.nexus.surface

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.*
import android.provider.Settings
import android.service.quicksettings.*
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.nexus.*
import app.nexus.Runtime
import app.nexus.data.Preferences
import app.nexus.net.optional
import app.nexus.session.Mode
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import app.nexus.R.string as S

internal const val START="app.nexus.start"
internal const val STOP="app.nexus.stop"
internal const val FLOAT="app.nexus.overlay"
internal fun Context.commandIntent(action:String)=Intent(this,ControlActivity::class.java)
    .setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
internal fun Context.command(action:String):PendingIntent=PendingIntent.getActivity(this,4,commandIntent(action),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

// Only a private PendingIntent can request a session. The exported launcher ignores action strings.
class ControlActivity:ComponentActivity() {
    private var dispatched=false
    override fun onResume() {
        super.onResume()
        if(dispatched) return
        dispatched=true
        val rt=(application as Nexus).runtime
        lifecycleScope.launch {
            // onResume can run before the Lifecycle owner publishes RESUMED, especially with a warm DataStore.
            lifecycle.currentStateFlow.first { it==androidx.lifecycle.Lifecycle.State.RESUMED }
            val p=Preferences(rt.app).flow.first()
            val m=rt.monitor
            var open=false
            when(intent.action) {
                STOP->m.stop()
                START->if(m.state.value.mode==Mode.IDLE) {
                    rt.network.refresh()
                    withTimeoutOrNull(900) {rt.network.state.first {it.network!=null}}
                    if(lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                        m.start(p)
                        open=!p.background || !m.inForegroundService
                        if(open) rt.showMonitor.value=true
                    }
                }
                FLOAT->{
                    if(!Settings.canDrawOverlays(rt.app) || m.state.value.mode!=Mode.RUNNING) {
                        rt.showFloat.value=true;open=true
                    } else rt.change {it.copy(overlay=it.overlay.copy(enabled=!it.overlay.enabled))}
                }
            }
            if(open) startActivity(Intent(this@ControlActivity,MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
        }
    }
}

abstract class NexusTile(private val floating:Boolean):TileService() {
    private var observe:Job?=null
    private val rt:Runtime get()=(application as Nexus).runtime
    override fun onStartListening() {
        super.onStartListening()
        observe?.cancel()
        observe=CoroutineScope(Dispatchers.Main.immediate).launch {
            combine(rt.monitor.state.map {it.mode},rt.config.map {it.overlay.enabled}) {mode,enabled->
                if(floating) enabled && mode==Mode.RUNNING && Settings.canDrawOverlays(this@NexusTile)
                else mode!=Mode.IDLE
            }.distinctUntilChanged().collect { active->
                qsTile?.apply {
                    state=if(active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                    label=getString(if(floating) S.overlay else if(active) S.stop else S.monitoring)
                    contentDescription=label
                    updateTile()
                }
            }
        }
    }
    override fun onStopListening() {observe?.cancel();super.onStopListening()}
    override fun onDestroy() {observe?.cancel();super.onDestroy()}
    @SuppressLint("NewApi")
    override fun onClick() {
        super.onClick()
        val action=when {floating->FLOAT;rt.monitor.state.value.mode!=Mode.IDLE->STOP;else->START}
        unlockAndRun {
            try {startActivityAndCollapse(command(action))}
            catch (_:LinkageError) {
                // Older hosts can still deliver the identical action, without explicit shade collapse.
                if(optional { command(action).send();true }!=true) rt.message.value=S.missing
            }
            catch (_:Exception) {rt.message.value=S.missing}
        }
    }
}
class MonitorTile:NexusTile(false)
class OverlayTile:NexusTile(true)
