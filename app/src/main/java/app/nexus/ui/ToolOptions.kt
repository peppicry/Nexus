@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package app.nexus.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nexus.*
import app.nexus.Runtime
import app.nexus.core.*
import app.nexus.session.*
import app.nexus.access.*
import app.nexus.R.string as S
import app.nexus.R.drawable as D
import java.text.*
import java.util.Locale


import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.*
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import app.nexus.net.optional
import app.nexus.surface.NexusWidget

@Composable internal fun GameOptions(rt:Runtime,p:Options,start:()->Unit,open:(Tool)->Unit) {
    val g=p.gaming
    val session by rt.monitor.state.collectAsStateWithLifecycle()
    val diagnostic by rt.diagnostics.state.collectAsStateWithLifecycle()
    var host by rememberSaveable {mutableStateOf(g.host)}
    var port by rememberSaveable {mutableStateOf(g.port.toString())}
    var configure by rememberSaveable {mutableStateOf(false)}
    val ok=normalizeHost(host)!=null && port.toIntOrNull() in 1..65535
    fun edit(f:(Gaming)->Gaming) = rt.change {it.copy(gaming=f(it.gaming))}
    fun target()=g.copy(host=normalizeHost(host)!!,port=port.toInt())
    Note(s(S.game_note))
    if(session.mode!=Mode.IDLE || diagnostic.active!=null) {
        Note(s(S.session_lock))
        if(session.game) Primary(S.stop,D.ic_stop){rt.monitor.stop();start()}
        return
    }
    OutlinedTextField(host,{host=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(s(S.host))})
    OutlinedTextField(port,{port=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(s(S.port))})
    if(!ok) Note(s(S.error_input))
    val protocols=Protocol.entries.filterNot {it==Protocol.LOCAL}
    Pick(S.protocol,protocols.map {it.label()},protocols.indexOf(g.protocol)){i->edit {it.copy(protocol=protocols[i])}}
    NumberPick(S.interval,g.interval,listOf(1,2,5,10,15,30,60,120),"s"){v->edit {it.copy(interval=v)}}
    Fold(S.visible,D.ic_plot,Facet.DIAGNOSTICS,num(g.metrics.size)) {
        MetricsPick(S.readings,g.metrics,traces+Metric.DURATION){v->edit {it.copy(metrics=v)}}
    }
    val notify=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        rt.change {it.copy(background=granted)}
        if(!granted)rt.message.value=S.bg_unavailable
    }
    Toggle(S.background,p.background){v->
        if(v && !NotificationManagerCompat.from(rt.app).areNotificationsEnabled())notify.launch(Manifest.permission.POST_NOTIFICATIONS)
        else rt.change {it.copy(background=v)}
    }
    Note(s(S.bg_note))
    KV(S.duration,num(p.duration,"min"));KV(S.limit,num(p.limit));KV(S.timeout,num(p.timeout,"s"))
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        OutlinedButton({configure=true}) {Text(s(S.monitoring))}
        OutlinedButton({open(Tool.ALERT)}) {Text(s(S.alerts))}
        OutlinedButton({open(Tool.FLOAT)}) {Text(s(S.overlay))}
    }
    OutlinedButton({val save=target();edit {save};rt.message.value=S.saved},enabled=ok){Text(s(S.save))}
    Primary(S.start_game,D.ic_games,Modifier.fillMaxWidth().testTag("startGame"),ok){
        val input=target()
        edit {input}
        rt.monitor.start(p.copy(host=input.host,port=input.port,interval=input.interval,protocol=input.protocol,gaming=input),true)
        start()
    }
    if(configure) MonitoringSheet(rt,p){configure=false}
}

@Composable internal fun AlertOptions(rt:Runtime,a:Alerts) {
    fun edit(f:(Alerts)->Alerts)=rt.change {it.copy(alerts=f(it.alerts))}
    val permissions=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){allowed->
        if(!allowed)rt.message.value=S.denied
    }
    Toggle(S.enable,a.enabled){v->
        edit {it.copy(enabled=v)}
        if(v && !NotificationManagerCompat.from(rt.app).areNotificationsEnabled()) permissions.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    Note(s(S.alert_note))
    Fold(S.alert_rules,D.ic_bell,Facet.UPDATES,num(a.selected.size)) {
        AlarmRule.entries.forEach {rule->Toggle(rule.label,rule in a.selected){edit {it.copy(selected=it.selected.toggle(rule))}}}
    }
    Fold(S.readings,D.ic_signal,Facet.DIAGNOSTICS,s(S.latency)+" · "+ms(a.latency)) {
        NumberPick(S.latency,a.latency,listOf(30,50,80,100,150,200,300,500,1000),"ms"){v->edit {it.copy(latency=v)}}
        NumberPick(S.jitter,a.jitter,listOf(5,10,20,30,40,50,75,100,150),"ms"){v->edit {it.copy(jitter=v)}}
        NumberPick(S.failure,a.failure,listOf(0,1,2,5,10,15,20,30,50,75),"%"){v->edit {it.copy(failure=v)}}
        NumberPick(S.weak_wifi,a.weak,listOf(-50,-55,-60,-65,-70,-75,-80,-85,-90),"dBm"){v->edit {it.copy(weak=v)}}
    }
    Fold(S.cooldown,D.ic_timer,Facet.GENERAL,num(a.cooldown,"s")) {
        NumberPick(S.persistence,a.seconds,listOf(0,2,5,10,20,30,60,120),"s"){v->edit {it.copy(seconds=v)}}
        NumberPick(S.min_samples,a.minimum,listOf(1,2,3,5,10,20),""){v->edit {it.copy(minimum=v)}}
        NumberPick(S.cooldown,a.cooldown,listOf(15,30,60,120,300,600,1800),"s"){v->edit {it.copy(cooldown=v)}}
    }
    Toggle(S.timeline,a.log){v->edit {it.copy(log=v)}}
    Fold(S.sounds_time,D.ic_clock,Facet.AUTOMATION,s(S.quiet)+" · "+bool(a.quiet)) {
        Toggle(S.sound,a.sound){v->edit {it.copy(sound=v)}}
        Toggle(S.vibration,a.vibrate){v->edit {it.copy(vibrate=v)}}
        Toggle(S.quiet,a.quiet){v->edit {it.copy(quiet=v)}}
        if(a.quiet) {
            NumberPick(S.from_hour,a.from,(0..23).toList(),"h"){v->edit {it.copy(from=v)}}
            NumberPick(S.to_hour,a.to,(0..23).toList(),"h"){v->edit {it.copy(to=v)}}
        }
    }

}

@Composable internal fun OverlayOptions(rt:Runtime,o:Overlay) {
    val ctx=LocalContext.current
    fun edit(f:(Overlay)->Overlay)=rt.change {it.copy(overlay=f(it.overlay))}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val allowed=Settings.canDrawOverlays(ctx)
        edit {it.copy(enabled=allowed)}
        if(!allowed)rt.message.value=S.overlay_error
    }
    Toggle(S.enable,o.enabled && Settings.canDrawOverlays(ctx)){v->
        if(!v || Settings.canDrawOverlays(ctx)) edit {it.copy(enabled=v)}
        else {
            val intent=Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,("package:"+ctx.packageName).toUri())
            runCatching {permission.launch(intent)}.onFailure {rt.message.value=S.overlay_error}
        }
    }
    Note(s(S.overlay_note))
    Pick(S.format,listOf(s(S.minimal),s(S.compact),s(S.detailed)),o.style.ordinal){i->edit{it.copy(style=Style.entries[i])}}
    MetricsPick(S.visible,o.metrics){v->edit {it.copy(metrics=v)}}
    NumberPick(S.delay_title,o.period,listOf(1,2,3,5,10,15,30),"s"){v->edit {it.copy(period=v)}}
    Fold(S.placement,D.ic_drag,Facet.DATA,num(o.size,"%")+" · "+bool(o.lock)+" ("+s(S.locked)+")") {
        Toggle(S.locked,o.lock){v->edit {it.copy(lock=v)}}
        Toggle(S.vertical,o.vertical){v->edit {it.copy(vertical=v)}}
        val pos=(0..100 step 5).toList()
        NumberPick(S.position_x,o.x,(pos+o.x).distinct().sorted(),"%"){v->edit {it.copy(x=v)}}
        NumberPick(S.position_y,o.y,(pos+o.y).distinct().sorted(),"%"){v->edit {it.copy(y=v)}}
        NumberPick(S.size,o.size,listOf(70,80,90,100,110,125,150),"%"){v->edit {it.copy(size=v)}}
    }
    Fold(S.visual_settings,D.ic_palette,Facet.PALETTE,num(o.font,"sp")+" · "+num(o.opacity,"%")) {
        NumberPick(S.opacity,o.opacity,(20..100 step 10).toList(),"%"){v->edit {it.copy(opacity=v)}}
        NumberPick(S.font_size,o.font,(10..24 step 2).toList(),"sp"){v->edit {it.copy(font=v)}}
        NumberPick(S.radius,o.radius,listOf(0,6,12,16,20,24,32,40),"dp"){v->edit {it.copy(radius=v)}}
        Swatches(S.foreground_color,o.fg){v->edit {it.copy(fg=v)}}
        Swatches(S.background_color,o.bg){v->edit {it.copy(bg=v)}}
    }

}
@Suppress("NewApi")
@Composable internal fun WidgetOptions(rt:Runtime,w:Widget) {
    fun edit(f:(Widget)->Widget)=rt.change {it.copy(widget=f(it.widget))}
    val ctx=LocalContext.current
    val manager=AppWidgetManager.getInstance(ctx)
    Note(s(S.widget_note))
    if(optional {manager.isRequestPinAppWidgetSupported}==true) Primary(S.pin,D.ic_grid) {
        if(optional {manager.requestPinAppWidget(ComponentName(ctx,NexusWidget::class.java),null,null)}!=true) rt.message.value=S.missing
    }
    NumberPick(S.delay_title,w.period,listOf(10,15,30,60,120,300),"s"){v->edit {it.copy(period=v)}}
    MetricsPick(S.visible,w.metrics){v->edit {it.copy(metrics=v)}}
    Swatches(S.background_color,w.color){v->edit {it.copy(color=v)}}
    Note(s(S.tile_note))
}
