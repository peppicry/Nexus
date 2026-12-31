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


internal enum class Category(val seed:Int) {
    CONNECTION(0x2466EF),DNS(0x009A95),TCP(0x7151E6),HTTPS(0x16844D),
    DOWNLOAD(0x009FC8),UPLOAD(0xA344CF),LATENCY(0x419BEC),JITTER(0xE39205),FAILURE(0xDC323C)
}
internal val Metric.category get()=when(this) {
    Metric.DOWNLOAD->Category.DOWNLOAD; Metric.UPLOAD->Category.UPLOAD
    Metric.LATENCY,Metric.PLOT->Category.LATENCY;Metric.JITTER->Category.JITTER
    Metric.FAILURE->Category.FAILURE;else->Category.CONNECTION
}
internal val Metric.label get()=when(this) {
    Metric.DOWNLOAD->S.download;Metric.UPLOAD->S.upload;Metric.LATENCY->S.latency
    Metric.JITTER->S.jitter;Metric.FAILURE->S.failure;Metric.SIGNAL->S.signal
    Metric.LINK->S.connection;Metric.DURATION->S.elapsed_short;Metric.PLOT->S.include_plot
}
internal val Metric.unit get()=when(this) {
    Metric.DOWNLOAD,Metric.UPLOAD->"Mbit/s";Metric.SIGNAL->"dBm";Metric.FAILURE,Metric.LINK->""
    Metric.DURATION->"s";else->"ms"
}
internal val Protocol.category get()=Category.valueOf(name.takeUnless { this==Protocol.LOCAL } ?: "CONNECTION")
internal val Protocol.icon get()=when(this) {
    Protocol.TCP->D.ic_link;Protocol.DNS->D.ic_layers;Protocol.LOCAL->D.ic_network;Protocol.HTTPS->D.ic_shield
}
internal val Protocol.facet get()=when(this) {
    Protocol.LOCAL->Facet.GENERAL; Protocol.DNS->Facet.ACCESS; Protocol.TCP->Facet.LAB; Protocol.HTTPS->Facet.DATA
}
@Composable internal fun Category.tones():Tones {
    val surface=cs.surfaceContainer
    val ink=cs.onSurface
    return remember(this,surface,ink) {
        val dark=surface.luminance()<.2f
        val base=rgb(seed)
        val fill=lerp(surface,base,if(dark) .185f else .115f)
        Tones(fill,legible(ink,fill),legible(lerp(ink,fill,.21f),fill),
            legible(if(dark) lerp(base,Color.White,.52f) else base,fill))
    }
}
internal val LocalBoard=compositionLocalOf { Board() }
@Composable internal fun Metric.paint(surface:Color=cs.surfaceContainer):Color =
    legible(LocalBoard.current.colors[this]?.let(::rgb) ?: category.tones().accent,surface,3.2f)
internal enum class Outcome(val label:Int,val icon:Int) {
    PASS(S.ok,D.ic_check), ALERT(S.attention,D.ic_warning),FAIL(S.failed,D.ic_close),
    CANCEL(S.cancelled,D.ic_stop), UNAVAILABLE(S.missing,D.ic_info)
}
internal val Issue.outcome get()=when(this) {
    Issue.OK -> Outcome.PASS
    Issue.CANCELLED -> Outcome.CANCEL
    Issue.UNVALIDATED,Issue.CHANGED,Issue.PORTAL,Issue.OFFLINE,Issue.GAP,Issue.PAUSED,Issue.RESET -> Outcome.ALERT
    Issue.POLICY,Issue.UNKNOWN,Issue.LITERAL -> Outcome.UNAVAILABLE
    else -> Outcome.FAIL
}
internal fun Outcome.foreground(surface:Color,error:Color,muted:Color):Color {
    val dark=surface.luminance()<.2f
    return legible(when(this) {
        Outcome.PASS->rgb(if(dark) 0x68E2B6 else 0x006947)
        Outcome.ALERT->rgb(if(dark) 0xFFC36C else 0x8B4F00)
        Outcome.FAIL->error
        else->muted
    },surface)
}
@Composable internal fun Outcome.Badge(text:String=s(label),surface:Color=cs.surfaceContainer) {
    val color=foreground(surface,cs.error,cs.onSurfaceVariant)
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        Glyph(icon,Modifier.size(16.dp),tint=color)
        Text(text,style=MaterialTheme.typography.labelMedium,color=color,fontWeight=FontWeight.SemiBold)
    }
}
internal fun shortTime(t:Long)=when {
    t<=0 -> "—"; t<1000 -> num(t,"ms");t<60000 -> num(t/1000.0,"s",3);else->span(t)
}
internal fun throughput(v:Double?)=when {
    v==null->"—" to ""; v>=1000 -> num(v/1000) to "Gbit/s"
    v>=1 -> num(v) to "Mbit/s";v>=.001 ->num(v*1000) to "kbit/s"
    else ->num(v*1e6) to "bit/s"
}
internal fun bytes(n:Long?)=when {
    n==null -> "—";n>=1000000000L->num(n/1e9,"GB");n>=1000000->num(n/1e6,"MB")
    n>=1000->num(n/1e3,"kB");else->num(n,"B")
}
@Composable internal fun MovingValue(value:String,style:androidx.compose.ui.text.TextStyle,color:Color=cs.onSurface) {
    val scheme=MaterialTheme.motionScheme
    AnimatedContent(value,transitionSpec={
        (fadeIn(scheme.fastEffectsSpec())+slideInVertically(scheme.fastSpatialSpec()){it/5})
            .togetherWith(fadeOut(scheme.fastEffectsSpec())).using(null)
    }) { Text(it,style=style.copy(fontFeatureSettings="tnum"),color=color) }
}

internal val Event.label get()=when(this) {
    Event.FREEZE->S.freeze;Event.LAG->S.lag;Event.DROP->S.drop;Event.SLOW->S.slow
    Event.CUSTOM->S.custom;Event.WIFI_LINK->S.link_change;Event.ACCESS_LOST->S.lost_access
    Event.ACCESS_BACK->S.back_access;Event.ALARM->S.alerts;Event.INTERRUPTED->S.interrupted;Event.RECOVERY->S.back_online
}
internal fun metricText(m:Metric,l:Live,n:Status)=when(m) {
    Metric.LATENCY->ms(l.stats.current);Metric.JITTER->ms(l.stats.jitter)
    Metric.FAILURE->num(l.stats.failure,"%");Metric.SIGNAL->num(n.dbm,"dBm")
    Metric.DOWNLOAD,Metric.UPLOAD->throughput(if(m==Metric.DOWNLOAD) l.traffic?.down else l.traffic?.up).toList().joinToString(" ")
    Metric.LINK->n.links.joinToString("+") {if(it==Link.WIFI) "Wi-Fi" else it.name}
    Metric.DURATION->shortTime(l.elapsed);Metric.PLOT->""
}
