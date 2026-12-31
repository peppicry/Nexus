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


import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.*

private fun DrawScope.curve(rows:List<Sample>,color:Color,left:Long,range:Long,low:Double,high:Double,
                            dots:Boolean,chosen:Long?,fill:Boolean,alpha:Float,thin:Boolean) {
    val width=if(thin) 1.8.dp.toPx() else 2.4.dp.toPx()
    var last:Offset?=null
    var prev=-1
    val gradient=Brush.verticalGradient(listOf(color.copy(alpha=.21f),color.copy(alpha=.015f)))
    var path=Path()
    var start=0f
    fun finish() {
        val p=last ?: return
        drawPath(path,color,style=Stroke(width,cap=StrokeCap.Round,join=StrokeJoin.Round,
            pathEffect=if(fill) null else PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(),5.dp.toPx()))))
        if(!fill && !thin) { drawRect(color,Offset(p.x-width,p.y-width),androidx.compose.ui.geometry.Size(width*2,width*2)) }
        if(fill) {
            path.lineTo(p.x,size.height);path.lineTo(start,size.height);path.close()
            drawPath(path,gradient)
        }
        last=null;path=Path()
    }
    for((i,r) in rows.withIndex()) {
        val value=r.value
        if(value==null || r.segment!=prev) finish()
        prev=r.segment
        if(value==null) continue
        val xy=Offset((r.at-left).toFloat()/range*size.width,((high-value)/(high-low)).toFloat()*size.height)
        if(last==null) { start=xy.x;path.moveTo(xy.x,xy.y) }
        else path.lineTo(xy.x,xy.y)
        if(last==null || (!thin && ((dots && rows.size<180) || r.at==chosen || value==high))) {
            drawCircle(color,when {r.at==chosen->5.dp.toPx();thin->width;else->2.8.dp.toPx()},xy)
        }
        if(i==rows.lastIndex) {
            drawCircle(color,width*(1.4f+alpha),xy,alpha=.16f)
            drawCircle(color,width*1.35f,xy)
        }
        last=xy
    }
    finish()
}

@Composable internal fun Spark(data:List<Point>,metric:Metric,color:Color,height:Dp=38.dp) {
    val rows=remember(data,metric){series(data,metric)}
    val last=rows.lastOrNull()?.at
    val high=rows.maxOfOrNull { it.value ?: 0.0 }?.coerceAtLeast(.000001) ?: return
    val first=rows.first().at
    Canvas(Modifier.fillMaxWidth().height(height).padding(4.dp)) {
        curve(rows,color,first,((last ?: first)-first).coerceAtLeast(1),0.0,high,false,null,true,0f,true)
    }
}
@Composable private fun TraceLabel(label:String,tone:Color,secondary:Boolean=false) {
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
        Canvas(Modifier.size(20.dp,10.dp)) {
            drawLine(tone,Offset(0f,center.y),Offset(size.width,center.y),2.dp.toPx(),
                pathEffect=if(secondary) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),3.dp.toPx())) else null)
            if(secondary) rotate(45f) {
                val r=3.dp.toPx()
                drawRect(tone,center-Offset(r,r),androidx.compose.ui.geometry.Size(2*r,2*r))
            } else drawCircle(tone,3.dp.toPx())
        }
        Text(label,style=MaterialTheme.typography.labelLarge,color=tone)
    }
}

@Composable internal fun Chart(points:List<Point>,method:Protocol,dots:Boolean,large:Boolean=false,
    events:List<Mark> = emptyList(),mode:Mode?=null,initial:Metric=LocalBoard.current.primary,
    screen:Boolean=false,ended:Boolean=false,origin:Long=0,until:Long?=null) {
    var metric by rememberSaveable(initial) { mutableStateOf(initial) }
    var both by rememberSaveable {mutableStateOf(false)}
    val second=if(both) metric.partner() else null
    var full by rememberSaveable { mutableStateOf(false) }
    var period by rememberSaveable { mutableLongStateOf(if(large) 0L else 60000L) }
    var back by rememberSaveable { mutableLongStateOf(0L) }
    var picked by remember { mutableStateOf<Sample?>(null) }
    val last=maxOf(points.lastOrNull()?.at ?: 0L,events.lastOrNull()?.at ?: 0L,origin+1,until ?: 0L)
    val duration=last-origin
    val range=(if(period==0L) duration else min(period,duration)).coerceAtLeast(1L)
    val left=(last-back-range).coerceIn(origin,last-range)
    val right=left+range
    val motion=LocalOptions.current.motion
    val mainColor=metric.paint()
    val other=second?.paint()
    val guide=cs.onSurfaceVariant.copy(.17f)
    val warning=cs.error
    val marker=cs.onSurface
    val unit=metric.unit
    val label=when(metric){Metric.LATENCY->s(method.metric);Metric.FAILURE->s(S.single_fail)
        Metric.LINK->s(S.changes);else->s(metric.label)}
    fun zoom(factor:Float) {
        val new=(range/factor).toLong().coerceIn(min(1000L,duration),duration)
        back=(last-right+(range-new)/2).coerceIn(0,duration-new)
        period=if(new==duration) 0 else new
        picked=null
    }
    fun pan(amount:Float) {
        back=(last-right+(range*amount).toLong()).coerceIn(0,duration-range)
        picked=null
    }
    var width by remember { mutableIntStateOf(1) }
    val transform=rememberTransformableState { _,factor,offset,_ ->
        if(factor!=1f) zoom(factor) else if(offset.x!=0f) pan(offset.x/width)
    }
    val all=remember(points,metric,second) {
        val start=if(!large && points.size>1000) points.takeLast(1000) else points
        series(start,metric) to second?.let {series(start,it)}.orEmpty()
    }
    val values=remember(all,left,right) {all.first.filter {it.at in left..right} }
    val alt=remember(all,left,right) {all.second.filter {it.at in left..right} }
    val rows=remember(values){values.envelope(480)}
    val otherRows=remember(alt){alt.envelope(480)}
    val bounds=remember(rows,otherRows) {
        val nums=(rows+otherRows).mapNotNull {it.value}
        nums.minOrNull() to nums.maxOrNull()
    }
    val peak=bounds.second
    val high=when(metric) {
        Metric.FAILURE->1.0;Metric.SIGNAL->(peak ?: -20.0)+1.0
        else->max(peak ?: 0.0,.000001)
    }
    val low=if(metric==Metric.SIGNAL) (bounds.first ?: -120.0)-1.0 else 0.0
    val accent=remember { Animatable(0f) }
    LaunchedEffect(last,motion) {
        if(motion && peak!=null && mode==Mode.RUNNING) {
            accent.snapTo(1f);accent.animateTo(0f,tween(280))
        }
    }
    val selected=picked?.takeIf {it.at in left..right}
    val favorites=LocalBoard.current.favorites
    val choices=traces.filter {large || it==initial || it in favorites}
    val inline=!large && choices.size<=3 && windowDp.width>=394.dp && LocalDensity.current.fontScale<=1.12f
    val feedback=pulse()
    var menu by remember { mutableStateOf(false) }
    fun select(m:Metric){metric=m;both=false;picked=null;menu=false}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        FlowRow(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(6.dp),
            itemVerticalAlignment=Alignment.CenterVertically) {
            if(inline) choices.forEach {m->
                val t=m.category.tones()
                Choice(s(m.label),m==metric,{select(m)},t.accent,t.surface,true)
            } else Box {
                val t=metric.category.tones()
                Surface(onClick={feedback();menu=true},shape=RoundedCornerShape(18.dp),color=t.surface,
                    modifier=Modifier.heightIn(min=48.dp).testTag("metricMenu")) {
                    Row(Modifier.padding(horizontal=13.dp,vertical=8.dp),
                        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.size(9.dp).background(mainColor,CircleShape))
                        Text(s(metric.label),style=MaterialTheme.typography.labelLarge,color=t.accent,
                            modifier=Modifier.weight(1f,false))
                        Glyph(D.ic_expand_more,Modifier.size(18.dp),tint=t.accent)
                    }
                }
                DropdownMenu(menu,{menu=false},shape=RoundedCornerShape(23.dp),containerColor=cs.surfaceContainerHigh) {
                    choices.forEach {m->
                        DropdownMenuItem(text={Text(s(m.label))},onClick={feedback();select(m)},
                            modifier=Modifier.padding(horizontal=6.dp).clip(RoundedCornerShape(16.dp))
                                .background(if(m==metric)cs.primaryContainer else Color.Transparent)
                                .testTag("trace_"+m.name).semantics {this.selected=m==metric},
                            leadingIcon={Box(Modifier.size(12.dp).background(m.paint(cs.surfaceContainerHigh),CircleShape))},
                            trailingIcon=if(m==metric) ({Glyph(D.ic_check)}) else null)
                    }
                }
            }
            if(!inline && (large || metric.partner() in favorites)) metric.partner()?.let { partner->
                val tone=partner.category.tones()
                Choice((if(both) "" else "+ ")+s(partner.label),both,{both=!both},tone.accent,tone.surface,true)
            }
        }
        if(!screen) Action(D.ic_fullscreen,S.expand) {full=true}
    }
    val status=when {
        mode==Mode.PAUSED -> S.paused
        ended && (points.isEmpty() || peak!=null) -> S.finished
        mode==Mode.IDLE -> S.new_session
        points.isEmpty() && mode==Mode.RUNNING -> S.first_samples
        points.any {it.issue?.outcome==Outcome.FAIL} && peak==null && metric==Metric.LATENCY -> S.read_error
        peak==null && metric==Metric.JITTER -> S.insufficient
        peak==null -> S.missing
        else -> null
    }
    if(status!=null && peak!=null && status!=S.finished) Note(s(status))
    if(peak==null) {
        Box(Modifier.fillMaxWidth().background(cs.surfaceContainerHigh,RoundedCornerShape(22.dp)).padding(16.dp),
            contentAlignment=Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                repeat(4) { i->
                    val y=size.height*i/3
                    drawLine(guide,Offset(0f,y),Offset(size.width,y),1.dp.toPx(),
                        pathEffect=PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),6.dp.toPx())))
                }
            }
            Column(Modifier.background(cs.surfaceContainerHigh,RoundedCornerShape(14.dp)).padding(8.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Glyph(D.ic_plot,Modifier.size(28.dp),tint=cs.primary)
                Text(s(status ?: S.insufficient),style=detailStyle,color=cs.onSurfaceVariant,textAlign=TextAlign.Center)
            }
        }
    } else {
        FlowRow(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            TraceLabel(label,mainColor)
            if(second!=null) TraceLabel(s(second.label),other!!,true)
            Note(s(S.maximum)+" "+num(peak,unit,3))
        }
        val desc=label+" · "+num(bounds.first,unit,3)+" – "+num(peak,unit,3)
        val height=if(screen) (windowDp.height.value*.42f).coerceIn(145f,360f).dp else if(large || LocalBoard.current.tall) 210.dp else 128.dp
        val scale by key(metric){animateFloatAsState(high.toFloat(),if(motion) tween(180) else snap())}
        val visibleMarks=remember(events,left,right){events.filter {it.at in left..right}}
        key(metric) {
            val reveal=remember { Animatable(if(motion) 0f else 1f) }
            LaunchedEffect(motion) { if(motion) reveal.animateTo(1f,tween(200)) else reveal.snapTo(1f) }
            Canvas(Modifier.fillMaxWidth().height(height).onSizeChanged {width=it.width.coerceAtLeast(1)}.testTag("chart").semantics {contentDescription=desc}
                .then(if(large) Modifier.transformable(transform,canPan={ abs(it.x)>abs(it.y) && range<duration }) else Modifier)
                .pointerInput(values,left,right) {
                    detectTapGestures { pos ->
                        val time=left+range*(pos.x/size.width).coerceIn(0f,1f)
                        picked=values.minByOrNull { abs(it.at-time) }
                    }
                }.padding(7.dp)) {
                repeat(4) { val y=size.height*it/3;drawLine(guide,Offset(0f,y),Offset(size.width,y),1.dp.toPx()) }
                fun x(at:Long)=(at-left).toFloat()/range*size.width
                val top=if(metric==Metric.SIGNAL) high else max(high,scale.toDouble())
                clipRect(-8f,-12f,(size.width+9f)*reveal.value,size.height+12f) {
                    curve(rows,mainColor,left,range,low,top,dots,selected?.at,true,accent.value,false)
                    if(other!=null) curve(otherRows,other,left,range,low,top,dots,selected?.at,false,0f,false)
                }
                for(r in rows) {
                    val pos=x(r.at)
                    if(r.reason==Issue.CHANGED || r.at==selected?.at)
                        drawLine(marker,Offset(pos,0f),Offset(pos,size.height),1.dp.toPx())
                    if(r.reason?.outcome==Outcome.FAIL || r.reason==Issue.OFFLINE)
                        drawCircle(warning,3.dp.toPx(),Offset(pos,size.height))
                }
                visibleMarks.forEach {
                    val pos=x(it.at)
                    drawLine(marker.copy(.6f),Offset(pos,0f),Offset(pos,size.height),1.dp.toPx(),
                        pathEffect=PathEffect.dashPathEffect(floatArrayOf(6f,6f)))
                    drawCircle(marker,4.dp.toPx(),Offset(pos,0f))
                }
            }
        }
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Note(span(left));Note(num(low,unit,2)+" – "+num(high,unit,3));Note(span(right))
        }
    }
    if(selected!=null) {
        val b=alt.firstOrNull {it.at==selected.at}
        Box(Modifier.fillMaxWidth().background(cs.surfaceContainerHigh,RoundedCornerShape(16.dp)).padding(12.dp)) {
            KV((if(selected.at==0L) "0 s" else shortTime(selected.at))+" · #"+(selected.segment+1), (selected.value?.let {num(it,unit,3)}
            ?: selected.reason?.let {s(it.label)} ?: "—") + if(second!=null) " / "+num(b?.value,unit,3) else "")
        }
    }
    if(large) {
        val periods=listOf(10,30,60,300,900,0)
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            periods.forEach { seconds ->
                val title=when { seconds==0->s(S.all);seconds<60->num(seconds,"s");else->num(seconds/60,"min") }
                Choice(title,period==seconds*1000L,{period=seconds*1000L;back=0;picked=null})
            }
        }
        if(points.isNotEmpty()) FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            OutlinedButton({zoom(2f)},enabled=range>1000){ Glyph(D.ic_zoom_in,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(s(S.zoom_in)) }
            OutlinedButton({zoom(.5f)},enabled=range<duration){ Glyph(D.ic_zoom_out,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(s(S.zoom_out)) }
            if(range<duration) {
                TextButton({pan(.75f)},enabled=left>origin){Text("← "+s(S.previous))}
                TextButton({pan(-.75f)},enabled=right<last){Text(s(S.next)+" →")}
            }
            if(values.isNotEmpty()) {
                val at=values.indexOf(selected)
                TextButton({ picked=values[if(at<0) values.lastIndex else (at-1).coerceAtLeast(0)] }) { Text("‹ "+s(S.previous)) }
                TextButton({ picked=values[(at+1).coerceAtMost(values.lastIndex)] }) { Text(s(S.next)+" ›") }
            }
        }
        if(events.isNotEmpty()) {
            val visible=events.filter {it.at in left..right}
            Note(s(S.markers)+" · "+visible.size)
            if(visible.isNotEmpty()) {
                var idx by remember(visible) {mutableIntStateOf(0)}
                Pick(S.markers,visible.map {shortTime(it.at)+" · "+s(it.rule?.label ?: it.type.label)},idx) {
                    idx=it
                    picked=values.minByOrNull {row->abs(row.at-visible[it].at)}
                }
            }
        }
        Note(s(S.zoom_note))
        Note(s(S.chart_note))
    }
    if(full) Dialog({full=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=cs.background) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(s(S.graphs),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    Action(D.ic_close,S.close){full=false}
                }
                Chart(points,method,dots,true,events,mode,metric,true,ended,origin,until)
            }
        }
    }
}
@Composable internal fun Statistics(stats: Stats) = with(stats) {
    KV(S.attempts,num(count)); KV(S.successful,num(success)); KV(S.timeouts,num(timeouts))
    KV(S.failure,num(failure,"%")); KV(S.minimum,ms(min)); KV(S.average,ms(mean)); KV(S.maximum,ms(max))
    KV(S.median,ms(median)); KV("P95",p95?.let { ms(it) } ?: s(S.insufficient))
    KV("Jitter",jitter?.let { ms(it) } ?: s(S.insufficient))
    KV(S.spikes,num(spikes)); KV(S.interruptions,num(interruptions))
    KV(S.received,num(rx,"B")); KV(S.sent,num(tx,"B"))
    if(partial) Note(s(S.partial_total))
}
