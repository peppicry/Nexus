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


import android.content.Intent
import app.nexus.data.export
import kotlinx.coroutines.*
import java.io.StringWriter

@Composable private fun EventInspector(rt:Runtime,r:Record,index:Int,m:Mark,dots:Boolean) {
    var seconds by rememberSaveable {mutableIntStateOf(30)}
    var note by rememberSaveable(m.note) {mutableStateOf(m.note)}
    var kind by rememberSaveable(m.type) {mutableStateOf(m.type)}
    val near=remember(r,m,seconds){r.window(m,seconds)}
    Panel(color=cs.surfaceContainerHigh) {
        Text(s(m.rule?.label ?: m.type.label),style=controlTitle)
        Note(date(m.epoch ?: (r.date+m.at))+" · +"+shortTime(m.at))
        KV(S.connection,r.segments.find {it.id==m.segment}?.links?.names());KV(S.online,bool(m.valid))
        KV(S.signal,num(m.signal,"dBm"));KV(S.frequency,num(m.mhz,"MHz"))
        KV(S.latency,ms(m.latency));KV(S.jitter,ms(m.jitter));KV(S.failure,num(m.failure,"%"))
        KV(S.download,mbps(m.down));KV(S.upload,mbps(m.up))
        if(m.manual) {
            val choices=Event.entries.take(5)
            Pick(S.markers,choices.map {s(it.label)},choices.indexOf(kind)){kind=choices[it]}
            OutlinedTextField(note,{note=it.take(240)},Modifier.fillMaxWidth().testTag("note"),label={Text(s(S.note))})
            FilledTonalButton({rt.rename(r.id,index,note,kind)},Modifier.testTag("saveNote"),enabled=note!=m.note || kind!=m.type){Text(s(S.save))}
        }
        val periods=listOf(10,30,60)
        Pick(S.near,periods.map { "± "+num(it,"s") },periods.indexOf(seconds)){seconds=periods[it]}
        Note(s(S.correlation))
        Chart(near,r.method,dots,true,listOf(m),initial=Metric.LATENCY,
            origin=(m.at-seconds*1000L).coerceAtLeast(0),until=(m.at+seconds*1000L).coerceAtMost(r.duration))
        near.filter {it.issue!=null && it.issue!=Issue.RESET}.forEach {point->
            KV(if(point.at==m.at)"0 s" else num((point.at-m.at)/1000.0,"s",3),
                point.ms?.let(::ms) ?: point.issue?.let {s(it.label)})
        }
    }
}

@Composable internal fun Report(rt:Runtime,p:Options,r:Record,repeat:()->Unit,compare:()->Unit,remove:()->Unit) {
    val session by rt.monitor.state.collectAsStateWithLifecycle()
    val diagnostic by rt.diagnostics.state.collectAsStateWithLifecycle()
    val available=session.mode==Mode.IDLE && diagnostic.active==null
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val color=r.method.category.tones()
    Panel(Modifier.testTag("report"),color.surface) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Glyph(if(r.fullTest) D.ic_science else if(r.game) D.ic_games else r.method.icon,Modifier.size(28.dp),tint=color.accent)
            Column(Modifier.weight(1f)) {
                Text(r.title(),style=controlTitle,color=color.accent)
                Note(r.links.names()+"  ·  "+shortTime(r.duration))
            }
        }
        Text(r.mainResult(),style=MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings="tnum"))
        r.outcome().Badge(if(r.interrupted)s(S.interrupted) else s(r.outcome().label),color.surface)
        if(r.method!=Protocol.LOCAL || r.fullTest) Text(r.host+if(r.method==Protocol.DNS) "" else ":"+r.port,style=detailStyle)
        SplitLine(color.accent.copy(.25f))
        if(r.game) Note(s(S.game_note))
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Button(repeat,enabled=available){Glyph(D.ic_restart_alt,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(s(S.repeat_test))}
            FilledTonalButton(compare){Glyph(D.ic_compare,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(s(S.compare))}
        }
    }
    if(r.interrupted) Note(s(S.recovery_note))
    if(r.diagnostic) r.diagnostics.forEach {Result(it)}
    else {
        val stats=remember(r){r.points.summary()}
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
            verticalArrangement=Arrangement.spacedBy(6.dp)) {
            @Composable fun Reading(label:Int,value:String) {
                Column(Modifier.padding(end=8.dp).semantics(mergeDescendants=true){}) {
                    Note(s(label))
                    Text(value,style=controlTitle.copy(fontFeatureSettings="tnum"))
                }
            }
            Reading(S.attempts,num(stats.count))
            Reading(S.jitter,ms(stats.jitter))
            Reading(S.failure,num(stats.failure,"%"))
        }
        Chart(r.points,r.method,p.dots,true,r.events,ended=true)
        Fold(S.details,D.ic_plot,Facet.DIAGNOSTICS,s(S.maximum)+" "+ms(stats.max)+"  ·  P95 "+ms(stats.p95)) {
            Statistics(stats)
            val signal=remember(r){r.points.mapNotNull {it.signal}.average().takeIf {it.isFinite()}}
            KV(S.signal,num(signal,"dBm"));KV(S.switched,num((r.segments.size-1).coerceAtLeast(0)))
            KV(S.alerts,num(r.events.count {it.rule!=null}));KV(S.markers,num(r.events.count {it.manual}))
        }
        val episodes=remember(r){r.points.episodes()}
        if(episodes.isNotEmpty()) Fold(S.episodes,D.ic_monitor,Facet.UPDATES) {
            Note(s(S.episodes_note))
            episodes.forEach {e->KV(shortTime(e.start)+" – "+shortTime(e.end),
                "${e.failures}/${e.n} · "+s(S.maximum)+" "+ms(e.peak))}
        }
        Fold(S.segment,D.ic_layers,Facet.GENERAL) {
            var seg by rememberSaveable(r.id){mutableIntStateOf(0)}
            val labels=r.segments.map { "#${it.id+1} · "+it.links.names()+" "+it.iface.orEmpty() }
            Pick(S.segment,labels,seg){seg=it}
            Statistics(remember(r,seg){r.stats(seg)})
        }
        var mark by rememberSaveable(r.id){mutableIntStateOf(0)}
        if(r.events.isNotEmpty()) {
            Caption(S.markers)
            Pick(S.markers,r.events.map {"+"+shortTime(it.at)+" · "+s(it.rule?.label ?: it.type.label)},mark){mark=it}
            key(mark){EventInspector(rt,r,mark,r.events[mark],p.dots)}
        }
        Fold(S.interruptions,D.ic_clock,Facet.DIAGNOSTICS) {
            val problems=remember(r){r.points.filter {it.issue!=null && it.issue!=Issue.OK}}
            if(problems.isEmpty()) Note(s(S.ok))
            var limit by remember {mutableIntStateOf(30)}
            problems.take(limit).forEach {KV(shortTime(it.at)+" · #"+(it.segment+1),s(it.issue!!.label))}
            if(limit<problems.size) TextButton({limit+=30}){Text(s(S.more))}
        }
    }
    Fold(if(r.diagnostic) S.test_settings else S.session,D.ic_tune,Facet.GENERAL,date(r.date)) {
        KV(S.began,date(r.date));KV(S.ended,date(r.date+r.duration))
        KV(S.elapsed_short,shortTime(r.duration))
        KV(S.protocol,r.title())
        if(r.method!=Protocol.LOCAL || r.fullTest) KV(S.target,r.host+":"+r.port)
        if(r.interval>0) KV(S.interval,num(r.interval,"s"))
        KV(S.timeout,num(r.timeout,"s"))
        r.refresh?.let {KV(S.refresh_interval,num(it,"s"))}
        KV(S.connection,r.links.names());KV(S.online,bool(r.validation))
        KV(S.standard,r.standard);KV(S.frequency,num(r.frequency,"MHz"))
    }
    Fold(S.metrics,D.ic_info){ MetricsHelp() }
    ExportActions(rt,setOf(r.id))
    Note(s(S.privacy_share))
    FilledTonalButton({
        scope.launch {
            val text=withContext(Dispatchers.Default) {StringWriter().apply {export(sequenceOf(r),Options(),false,this)}.toString()}
            val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text)
            runCatching {ctx.startActivity(Intent.createChooser(send,null))}.onFailure {rt.message.value=S.io_error}
        }
    }) {Glyph(D.ic_share,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(s(S.share))}
    TextButton(remove) {
        Glyph(D.ic_delete,Modifier.size(18.dp),tint=cs.error)
        Spacer(Modifier.width(8.dp));Text(s(S.delete),color=cs.error)
    }
}

private data class Side(val stats:Stats,val method:Protocol,val signal:Double?,val links:Set<Link>)
@Composable private fun side(item:Record,prefix:String,color:Color):Side {
    var i by rememberSaveable(item.id){ mutableIntStateOf(0) }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(38.dp).background(color.copy(.14f),CircleShape),contentAlignment=Alignment.Center){
            Text(prefix,style=controlTitle,color=color)
        }
        Column(Modifier.weight(1f)){
            Text(item.title(),style=controlTitle,color=color)
            Note(date(item.date)+"  ·  "+shortTime(item.duration))
        }
    }
    Note(item.host+":"+item.port+" · "+item.links.names())
    Note(s(S.interval)+" "+(if(item.interval==0)"—" else num(item.interval,"s"))+" · "+s(S.timeout)+" "+num(item.timeout,"s"))
    if(item.diagnostic) {
        if(item.diagnostics.size>1) Pick(S.choose_test,item.diagnostics.map {it.method.label()},i){i=it}
        val probe=item.diagnostics[i]
        probe.issue.outcome.Badge(probe.brief())
        val points=if(probe.method==Protocol.LOCAL) emptyList() else listOf(Point(0,0,probe.issue,probe.latency))
        return Side(points.summary(),probe.method,null,item.links)
    }
    val sections=listOf(s(S.all))+item.segments.map { "#${it.id+1} · "+it.links.names()+" "+it.iface.orEmpty() }
    Pick(S.segment,sections,i){i=it}
    val points=remember(item,i){if(i==0)item.points else item.points.filter {it.segment==item.segments[i-1].id}}
    return remember(item,i) {
        Side(points.summary(),item.method,points.mapNotNull {it.signal}.average().takeIf {it.isFinite()},
            if(i==0)item.links else item.segments[i-1].links)
    }
}
@Composable internal fun Comparison(a:Record,b:Record) {
    val ca=Category.CONNECTION.tones().accent
    val cb=Category.UPLOAD.tones().accent
    val left=side(a,"A",ca)
    SplitLine()
    val right=side(b,"B",cb)
    val x=left.stats;val y=right.stats
    val mismatch=left.method!=right.method || a.diagnostic!=b.diagnostic || a.host!=b.host || a.port!=b.port ||
        a.interval!=b.interval || a.timeout!=b.timeout || x.count!=y.count || a.duration!=b.duration || left.links!=right.links ||
        a.interrupted || b.interrupted || minOf(x.count,y.count)<5
    if(mismatch) Outcome.ALERT.Badge(s(S.compare_hint))
    Caption(S.difference)
    Note("A → B    ·    Δ = B − A")
    @Composable fun diff(label:String,l:Number?,r:Number?,unit:String,percent:Boolean=true) {
        val d=if(l!=null && r!=null) r.toDouble()-l.toDouble() else null
        val ratio=if(percent) relative(l?.toDouble(),r?.toDouble()) else null
        val max=maxOf(kotlin.math.abs(l?.toDouble() ?: 0.0),kotlin.math.abs(r?.toDouble() ?: 0.0),.00001)
        SplitLine()
        Text(label,style=controlTitle)
        listOf(l,r).forEachIndexed { index,v->
            val color=if(index==0)ca else cb
            val tag=if(index==0)"A" else "B"
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(tag,color=color,style=controlTitle)
                Box(Modifier.weight(1f)) {
                    if(v!=null && unit!="dBm") Box(Modifier.fillMaxWidth((kotlin.math.abs(v.toDouble())/max).toFloat())
                        .height(9.dp).background(color,CircleShape))
                }
                Text(num(v,unit),style=MaterialTheme.typography.titleSmall)
            }
        }
        Note("Δ "+num(d,if(unit=="%")"pp" else unit)+(ratio?.let {" · "+num(it,"%")} ?: ""))
    }
    diff(s(S.average),x.mean,y.mean,"ms");diff(s(S.minimum),x.min,y.min,"ms");diff(s(S.maximum),x.max,y.max,"ms")
    diff(s(S.median),x.median,y.median,"ms");diff("P95",x.p95,y.p95,"ms");diff(s(S.jitter),x.jitter,y.jitter,"ms")
    diff(s(S.failure),x.failure,y.failure,"%");diff(s(S.attempts),x.count,y.count,"")
    diff(s(S.interruptions),x.interruptions.takeUnless {a.diagnostic},y.interruptions.takeUnless {b.diagnostic},"")
    diff(s(S.signal),left.signal,right.signal,"dBm",false)
    diff(s(S.received),x.rx,y.rx,"B");diff(s(S.sent),x.tx,y.tx,"B");diff(s(S.elapsed_short),a.duration,b.duration,"ms")
}
