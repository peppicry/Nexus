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


import androidx.compose.ui.geometry.*
import android.net.TrafficStats
import kotlinx.coroutines.*

@Composable private fun SignalDial(db:Int,quality:Int,accent:Color,ink:Color,compact:Boolean) {
    val label=s(when(quality){4->S.great;3->S.good;2->S.fair;else->S.weak})
    val progress=animateFloatAsState(quality.toFloat(),MaterialTheme.motionScheme.fastSpatialSpec(),label="signal")
    val description=s(S.signal)+" · "+num(db,"dBm")+" · "+label
    if(compact) {
        FlowRow(Modifier.clearAndSetSemantics {contentDescription=description},
            horizontalArrangement=Arrangement.spacedBy(8.dp),itemVerticalAlignment=Alignment.CenterVertically) {
            Glyph(D.ic_signal,Modifier.size(24.dp),tint=accent)
            MovingValue(num(db,"dBm"),MaterialTheme.typography.titleLarge,ink)
            Text(label,style=controlTitle,color=accent)
        }
        return
    }
    Box(Modifier.width(116.dp).height(91.dp).clearAndSetSemantics {contentDescription=description},
        contentAlignment=Alignment.TopCenter) {
        Canvas(Modifier.matchParentSize().padding(horizontal=3.dp,vertical=4.dp)) {
            val stroke=androidx.compose.ui.graphics.drawscope.Stroke(7.dp.toPx(),cap=StrokeCap.Round)
            val side=size.width-stroke.width
            val offset=Offset(stroke.width/2,stroke.width/2)
            repeat(4) {i->
                drawArc(accent.copy(alpha=.16f+.84f*(progress.value-i).coerceIn(0f,1f)),
                    151f+i*62f,51f,false,offset,Size(side,side),style=stroke)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom=1.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            MovingValue(num(db),MaterialTheme.typography.headlineMedium.copy(lineHeight=31.sp),ink)
            Text("dBm",style=MaterialTheme.typography.labelSmall,color=ink)
            Text(label,style=MaterialTheme.typography.labelMedium,color=accent)
        }
    }
}

@Composable private fun NetworkHero(n:Status,live:Live) {
    val t=Category.CONNECTION.tones()
    val scheme=MaterialTheme.motionScheme
    val facts=LocalBoard.current.facts
    var open by rememberSaveable {mutableStateOf(false)}
    val feedback=pulse()
    val icon=when {
        n.offline->D.ic_link_off
        Link.VPN in n.links->D.ic_shield
        Link.WIFI in n.links->D.ic_wifi
        Link.CELL in n.links->D.ic_cell
        Link.ETHERNET in n.links->D.ic_ether
        else->D.ic_link
    }
    val state=when {
        n.offline->S.offline; n.captive==true->S.portal; n.validated==true->S.online
        n.validated==false->S.limited; else->S.unclear
    }
    val db=n.dbm?.takeIf {Fact.SIGNAL in facts && !n.offline}
    val strength=strength(db,n.radio?.rssi!=null)
    val color by animateColorAsState(if(n.offline) cs.surfaceContainerHigh else lerp(t.surface,cs.primary,.055f),
        scheme.fastEffectsSpec(),label="network")
    val angle=animateFloatAsState(if(open)180f else 0f,scheme.fastSpatialSpec(),label="details")
    val accent=legible(t.accent,color)
    val active=live.mode!=Mode.IDLE
    val info=s(S.connection_details)
    val caption=s(if(open) S.show_less else S.show_more)
    val standard=buildList {
        if(Fact.STANDARD in facts) n.radio?.friendly()?.let {add(it)}
        if(Fact.BAND in facts) n.radio?.mhz?.let(::band)?.let {add(num(it,"GHz"))}
        n.technology?.let {add(it)}
    }
    val versions=if(Fact.IP in facts) listOfNotNull("IPv4".takeIf { n.v4==true },"IPv6".takeIf { n.v6==true }) else emptyList()
    val dns=if(Fact.DNS in facts && n.privateDns!=null)
        s(S.private_dns)+" · "+s(if(n.privateDns) S.on_state else S.off_state) else null
    val cost=Fact.METERED in facts && n.metered==true
    val footer=dns!=null || versions.isNotEmpty() || cost
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(color)) {
        BoxWithConstraints(Modifier.fillMaxWidth().testTag("hero")
            .clickable(onClickLabel=caption,role=Role.Button) {feedback();open=!open}
            .padding(start=17.dp,end=15.dp,top=14.dp,bottom=12.dp)) {
            val compact=maxWidth<276.dp || LocalDensity.current.fontScale>1.10f || n.links.size>1
            @Composable fun connectionLabel() {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(47.dp).facetBackground(Facet.GENERAL,accent,!n.offline && !open),
                        contentAlignment=Alignment.Center) {
                        Crossfade(icon,animationSpec=scheme.fastEffectsSpec(),label="transport") {
                            Glyph(it,Modifier.size(27.dp),tint=ink(accent))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        MovingValue(if(n.offline) s(S.network) else n.links.names(),MaterialTheme.typography.titleLarge,t.text)
                        (when(state) {S.online->Outcome.PASS;S.unclear->Outcome.UNAVAILABLE;else->Outcome.ALERT}).Badge(s(state),color)
                    }
                }
            }
            @Composable fun chevron() {
                Glyph(D.ic_expand_more,Modifier.size(22.dp).graphicsLayer {rotationZ=angle.value},label=info,tint=accent)
            }
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        connectionLabel()
                        if(standard.isNotEmpty()) Text(standard.joinToString("  ·  "),style=MaterialTheme.typography.labelLarge,
                            color=legible(t.detail,color))
                    }
                    if(!compact && strength!=null && db!=null) SignalDial(db,strength,accent,t.text,false)
                    if(!footer) chevron()
                }
                if(compact && strength!=null && db!=null) SignalDial(db,strength,accent,t.text,true)
                if(footer) {
                    HorizontalDivider(color=accent.copy(.19f))
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        FlowRow(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(12.dp),
                            verticalArrangement=Arrangement.spacedBy(4.dp),itemVerticalAlignment=Alignment.CenterVertically) {
                            if(versions.isNotEmpty()) Text(versions.joinToString("  "),style=MaterialTheme.typography.labelMedium,color=t.text)
                            if(dns!=null) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                Glyph(D.ic_shield,Modifier.size(15.dp),tint=accent)
                                Text(dns,style=MaterialTheme.typography.labelMedium,color=legible(t.detail,color))
                            }
                            if(cost) Text(s(S.metered),style=MaterialTheme.typography.labelMedium,color=t.text)
                        }
                        chevron()
                    }
                }
                if(active) {
                    val paused=live.mode==Mode.PAUSED
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Glyph(if(paused) D.ic_pause else D.ic_monitor,Modifier.size(18.dp),tint=accent)
                        Text(s(if(paused)S.paused else S.running),Modifier.weight(1f),
                            color=t.text,style=MaterialTheme.typography.labelMedium)
                        Text(num(live.attempts)+" / "+num(live.config?.limit),color=accent,style=MaterialTheme.typography.labelMedium)
                    }
                    LinearProgressIndicator({live.attempts.toFloat()/(live.config?.limit ?: 1)},Modifier.fillMaxWidth(),
                        color=accent,trackColor=accent.copy(.15f))
                }
            }
        }
        AnimatedVisibility(open,enter=expandVertically(scheme.defaultSpatialSpec()),exit=shrinkVertically(scheme.fastSpatialSpec())) {
            Column(Modifier.padding(horizontal=15.dp).padding(bottom=15.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                SplitLine()
                ConnectionRows(n)
                Text(s(S.signal_note),style=detailStyle,color=legible(t.detail,color))
                Details(n,includeConnection=false)
            }
        }
    }
}

@Composable private fun TrafficPair(rt:Runtime,live:Live,config:Options) {
    val passive by rt.passive.collectAsStateWithLifecycle()
    val running=live.mode==Mode.RUNNING
    val data=if(live.mode==Mode.IDLE) passive else live.points
    val last=remember(data){data.takeLast(120).filter {it.traffic!=null || it.issue==Issue.CHANGED || it.issue==Issue.PAUSED || it.issue==Issue.GAP}.takeLast(40)}
    var show by rememberSaveable {mutableStateOf<Metric?>(null)}
    val tap=pulse()
    @Composable fun card(up:Boolean,mod:Modifier) {
        val metric=if(up) Metric.UPLOAD else Metric.DOWNLOAD
        val t=metric.category.tones()
        fun v(row:Traffic?)=if(up) row?.up else row?.down
        val value=v(if(live.mode==Mode.IDLE) passive.lastOrNull()?.traffic else live.traffic)
        val old=v(last.dropLast(1).lastOrNull()?.traffic)
        val (amount,unit)=throughput(value)
        val trend=when {value==null || old==null->null;value>old->S.trend_up;value<old->S.trend_down;else->S.stable}
        val color=metric.paint(t.surface)
        Surface({tap();show=metric},mod.testTag(metric.name),shape=RoundedCornerShape(22.dp),color=t.surface,contentColor=t.text) {
            Column(Modifier.padding(horizontal=13.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Glyph(if(up)D.ic_upload else D.ic_download,Modifier.size(19.dp),tint=t.accent)
                    Text(s(metric.label),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,color=t.accent)
                    Glyph(D.ic_chevron_right,Modifier.size(16.dp),tint=t.detail)
                }
                MetricValue(amount,unit,t.text,t.detail)
                if(value!=null) Spark(last,metric,color,31.dp)
                else Text(s(when {
                    live.mode==Mode.PAUSED->S.paused;last.isNotEmpty()->S.missing
                    running || config.board.passive->S.first_samples;else->S.off_state
                }),style=detailStyle,color=t.detail)
                val volume=if(up) live.tx else live.rx
                if(trend!=null || volume!=null) FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment=Alignment.CenterVertically) {
                    if(trend!=null) {
                        val trendIcon=when(trend) {S.trend_up->D.ic_trend_up;S.trend_down->D.ic_trend_down;else->D.ic_steady}
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            Glyph(trendIcon,Modifier.size(15.dp),tint=t.accent)
                            Text(s(trend),style=detailStyle,color=t.detail)
                        }
                    }
                    if(volume!=null) Text(bytes(volume),style=detailStyle,color=t.detail)
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if(config.board.stacked || maxWidth<276.dp || LocalDensity.current.fontScale>1.18f)
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {card(false,Modifier.fillMaxWidth());card(true,Modifier.fillMaxWidth())}
        else Row(Modifier.height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            card(false,Modifier.weight(1f).fillMaxHeight());card(true,Modifier.weight(1f).fillMaxHeight())
        }
    }
    show?.let { metric->
        Sheet(metric.label,if(metric==Metric.DOWNLOAD) D.ic_download else D.ic_upload,{show=null}) {
            Note(s(S.scope_note))
            KV("Android","TrafficStats")
            if(live.mode!=Mode.IDLE) {KV(S.received,bytes(live.rx));KV(S.sent,bytes(live.tx))}
            val own by produceState<Pair<Long?,Long?>?>(null) {
                value=withContext(Dispatchers.IO) {
                    val uid=android.os.Process.myUid()
                    TrafficStats.getUidRxBytes(uid).takeIf {it>=0} to TrafficStats.getUidTxBytes(uid).takeIf {it>=0}
                }
            }
            Caption(S.own);KV(S.received,bytes(own?.first));KV(S.sent,bytes(own?.second))
            Chart(data,config.protocol,config.dots,true,live.events,initial=metric)
            Note(s(S.traffic_note))
        }
    }
}

@Composable internal fun ConnectionRows(n: Status) {
    KV(S.network,n.links.names()); KV(S.online,bool(n.validated)); KV(S.portal,bool(n.captive))
    KV(S.metered,bool(n.metered)); KV("VPN",bool(Link.VPN in n.links))
    KV("IPv4",bool(n.v4)); KV("IPv6",bool(n.v6)); KV(S.private_dns,bool(n.privateDns))
}
@Composable private fun Details(n: Status,includeConnection:Boolean=true) {
    Fold(S.connection,D.ic_layers,Facet.PALETTE,n.iface) {
        if(includeConnection) ConnectionRows(n)
        KV(S.flight,bool(n.airplane)); KV(S.iface,n.iface); KV("MTU",num(n.mtu,"B"))
        Caption(S.capacity)
        KV(S.download,mbps(n.downstream?.div(1000.0))); KV(S.upload,mbps(n.upstream?.div(1000.0)))
        Note(s(S.internet_speed))
    }
    n.radio?.let { w ->
        Fold(S.wifi,D.ic_network,Facet.GENERAL,listOfNotNull(w.standard,w.mhz?.let { num(it,"MHz") }).joinToString(" · ")) {
            KV("RSSI",num(w.rssi,"dBm")); KV(S.frequency,num(w.mhz,"MHz"))
            KV(S.band,num(w.mhz?.let(::band),"GHz")); KV(S.channel,num(w.mhz?.let(::channel)))
            KV(S.width,w.width?.plus(" MHz")); KV(S.standard,w.standard)
            KV(S.negotiated,mbps(w.speed)); KV("TX",mbps(w.tx)); KV("RX",mbps(w.rx))
            Note(s(S.traffic_note))
        }
    }
    if(Link.CELL in n.links) Fold(S.cell,D.ic_link,Facet.ACCESS,n.technology) {
        KV(S.technology,n.technology); KV(S.signal,num(n.cellDbm,"dBm"))
    }
    Fold(S.routes,D.ic_link,Facet.DATA) {
        KV(S.gateways,n.gateways.joinToString("\n").ifBlank { "—" })
        KV(S.dns_servers,n.servers.joinToString("\n").ifBlank { "—" })
        KV(S.routes,n.routes.joinToString("\n").ifBlank { "—" })
        Note("Android · LinkProperties")
    }
}

@Composable internal fun Destination(p: Options,diagnostic:Boolean=false,open: ()->Unit) {
    val t=p.protocol.category.tones()
    val feedback=pulse()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(
        role=Role.Button,onClickLabel=s(S.test_settings)){feedback();open()}.heightIn(min=50.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Text(p.host+":"+p.port,style=controlTitle)
            if(diagnostic) Note(s(S.deadline)+" "+num(p.timeout,"s"))
            else FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),itemVerticalAlignment=Alignment.CenterVertically) {
                Text(p.protocol.name,style=MaterialTheme.typography.labelMedium,color=t.accent)
                Note(s(S.every)+" "+num(p.interval,"s")+"  ·  "+s(S.deadline)+" "+num(p.timeout,"s"))
            }
        }
        Box(Modifier.size(39.dp).background(cs.surfaceContainerHigh,CircleShape),contentAlignment=Alignment.Center) {
            Glyph(D.ic_tune,Modifier.size(20.dp),s(S.monitoring),cs.primary)
        }
    }
}

@Composable internal fun MonitorPage(rt:Runtime,p:Options) {
    val link by rt.network.state.collectAsStateWithLifecycle()
    val live by rt.monitor.state.collectAsStateWithLifecycle()
    val recent by rt.recent.collectAsStateWithLifecycle()
    val active=live.mode!=Mode.IDLE
    val settings=live.config ?: p
    val board=p.board
    val list=board.order.filterNot {it in board.hidden}
    @Composable fun content(c:CardId) {
        key(c) {
            when(c) {
                CardId.CONNECTION->NetworkHero(link.status,live)
                CardId.CONTROL->Controls(rt,p,live,link.status)
                CardId.TRAFFIC->{
                    CaptionRow(S.traffic)
                    TrafficPair(rt,live,p)
                }
                CardId.CHART->Panel {
                    if(active) {
                        val favorites=if(live.game) settings.gaming.metrics else board.favorites
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            favorites.forEach { m ->
                                Column {
                                    Note(s(m.label))
                                    MovingValue(if(m==Metric.LINK) link.status.links.names() else metricText(m,live,link.status),MaterialTheme.typography.titleLarge,
                                        legible(m.paint(),cs.surfaceContainer))
                                }
                            }
                        }
                        Note(s(S.segment)+" "+(live.segment+1)+"   ·   "+s(S.attempts)+" "+live.attempts+"/"+settings.limit)
                        if(live.stats.last!=Issue.OK) live.stats.last?.let { Note(s(it.label)) }
                    }
                    Chart(live.points,settings.protocol,p.dots,events=live.events,mode=live.mode,ended=!active && recent!=null)
                }
                CardId.STATS->if(active) Fold(S.details,D.ic_monitor,Facet.DIAGNOSTICS,s(S.segment)+" "+(live.segment+1)) {
                    KV(S.quality,live.stats.reliability?.let { num(it,"%") } ?: s(S.insufficient))
                    Statistics(live.stats);KV(S.switched,num(live.segment));Note(s(S.stats_note))
                }
                CardId.NETWORK->Details(link.status)
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape=maxWidth>=662.dp && maxHeight<480.dp && LocalDensity.current.fontScale<=1.18f
        val wide=LocalWide.current
        PageBody {
            if(landscape || wide) Row(horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                // In short windows keep the first two user-selected cards above the fold.
                val groups=if(landscape) List(2){side->list.filterIndexed {index,_->index%2==side}}
                    else listOf(list.take((list.size+1)/2),list.drop((list.size+1)/2))
                groups.filter {it.isNotEmpty()}.forEach {group->
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp)){ group.forEach {content(it)} }
                }
            } else list.forEach {content(it)}
        }
    }
}
