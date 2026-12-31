@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package app.nexus.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nexus.Runtime
import app.nexus.core.*
import app.nexus.session.*
import app.nexus.R.string as S
import app.nexus.R.drawable as D

/** One target for the entire header, including the tuning icon. */
@Composable private fun ProbeHeading(options:Options, active:Boolean, open:()->Unit) {
    val feedback=pulse()
    val tone=options.protocol.category.tones()
    val press=remember {MutableInteractionSource()}
    val held by press.collectIsPressedAsState()
    val title=buildAnnotatedString {
        append(options.host)
        if(options.protocol!=Protocol.DNS) withStyle(SpanStyle(color=cs.onSurfaceVariant,fontWeight=FontWeight.Medium)){
            append(":"+options.port)
        }
    }
    Row(Modifier.fillMaxWidth().testTag("probeSettings").pressMotion(press)
        .clip(RoundedCornerShape(18.dp))
        .clickable(interactionSource=press,indication=LocalIndication.current,role=Role.Button,
            onClickLabel=s(S.test_settings)){feedback();open()}
        .heightIn(min=52.dp).padding(horizontal=3.dp,vertical=2.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            FlowRow(horizontalArrangement=Arrangement.spacedBy(9.dp),verticalArrangement=Arrangement.spacedBy(4.dp),
                itemVerticalAlignment=Alignment.CenterVertically) {
                Text(options.protocol.label(),Modifier.background(tone.surface,RoundedCornerShape(9.dp))
                    .padding(horizontal=9.dp,vertical=4.dp),style=MaterialTheme.typography.labelMedium,
                    fontWeight=FontWeight.Bold,color=tone.accent)
                Text(title,style=MaterialTheme.typography.titleMedium.copy(fontWeight=FontWeight.SemiBold,
                    fontSize=17.sp,lineHeight=22.sp,letterSpacing=0.sp),color=cs.onSurface)
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(16.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                @Composable fun timing(icon:Int,label:Int,value:Int) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        Glyph(icon,Modifier.size(15.dp),tint=cs.onSurfaceVariant)
                        Text(s(label)+" "+num(value,"s"),style=detailStyle,color=cs.onSurfaceVariant)
                    }
                }
                timing(D.ic_clock,S.every,options.interval)
                timing(D.ic_timer,S.deadline,options.timeout)
            }
        }
        Box(Modifier.size(42.dp).facetBackground(Facet.GENERAL,cs.surfaceContainerHigh,held),contentAlignment=Alignment.Center) {
            Glyph(if(active) D.ic_info else D.ic_tune,Modifier.size(22.dp),s(S.test_settings),cs.primary)
        }
    }
}

@Composable private fun SessionShortcut(tool:Tool,modifier:Modifier,open:(Tool)->Unit) {
    val game=tool==Tool.GAME
    val scheme=MaterialTheme.motionScheme
    val press=remember {MutableInteractionSource()}
    val down by press.collectIsPressedAsState()
    val t=tones(tool.facet)
    val color by animateColorAsState(lerp(cs.surfaceContainer,t.surface,if(down) 1f else .72f),scheme.fastEffectsSpec())
    val corner by animateDpAsState(if(down)14.dp else 24.dp,scheme.fastSpatialSpec())
    val shape=if(game) RoundedCornerShape(6.dp,6.dp,6.dp,corner) else RoundedCornerShape(6.dp,6.dp,corner,6.dp)
    val fullName=s(tool.title)
    Surface(onClick={open(tool)},modifier=modifier.pressMotion(press).testTag(if(game)"games" else "floating")
        .semantics {contentDescription=fullName},interactionSource=press,color=color,shape=shape) {
        Row(Modifier.heightIn(min=52.dp).padding(horizontal=9.dp,vertical=9.dp),
            horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterHorizontally),
            verticalAlignment=Alignment.CenterVertically) {
            Glyph(tool.icon,Modifier.size(22.dp),tint=legible(t.accent,color))
            Text(if(game) fullName else s(S.floating_short),Modifier.clearAndSetSemantics {},
                style=MaterialTheme.typography.labelLarge,color=legible(t.text,color),textAlign=TextAlign.Center)
        }
    }
}

@Composable private fun SessionTimer(live:Live,discard:()->Unit) {
    val paused=live.mode==Mode.PAUSED
    val elapsed=span(live.elapsed)
    val spoken=listOfNotNull(s(S.elapsed),elapsed,if(paused) s(S.paused) else null,if(live.game)s(S.games) else null).joinToString(" · ")
    val color=if(paused) Category.JITTER.tones().accent else cs.primary
    Row(Modifier.fillMaxWidth().padding(start=3.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        Glyph(if(live.game) D.ic_games else if(paused) D.ic_pause else D.ic_timer,Modifier.size(21.dp),tint=color)
        FlowRow(Modifier.weight(1f).clearAndSetSemantics {contentDescription=spoken},
            horizontalArrangement=Arrangement.spacedBy(10.dp),itemVerticalAlignment=Alignment.CenterVertically) {
            Text(elapsed,style=MaterialTheme.typography.titleLarge.copy(fontFeatureSettings="tnum"),color=cs.onSurface)
            Note(s(if(paused) S.paused else if(live.game) S.games else S.elapsed_short))
        }
        Action(D.ic_delete,S.clear,discard)
    }
}

@Composable private fun SessionButtons(rt:Runtime,mode:Mode) {
    val feedback=pulse()
    val paused=mode==Mode.PAUSED
    @Composable fun pauseOrResume(modifier:Modifier) {
        if(paused) Primary(S.resume,D.ic_play,modifier.testTag("resume")) {rt.monitor.resume()}
        else Primary(S.pause,D.ic_pause,modifier.testTag("pause")) {rt.monitor.pause()}
    }
    @Composable fun stop(modifier:Modifier) {
        FilledTonalButton({feedback();rt.monitor.stop()},modifier.heightIn(min=52.dp).testTag("stop"),
            contentPadding=PaddingValues(horizontal=12.dp,vertical=10.dp),
            colors=ButtonDefaults.filledTonalButtonColors(containerColor=cs.surfaceContainerHigh,contentColor=cs.onSurface)){
            Glyph(D.ic_stop,Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(s(S.stop),style=MaterialTheme.typography.titleSmall)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if(maxWidth<270.dp || LocalDensity.current.fontScale>1.18f)
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                pauseOrResume(Modifier.fillMaxWidth())
                stop(Modifier.fillMaxWidth())
            }
        else Row(Modifier.height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            pauseOrResume(Modifier.weight(1f).fillMaxHeight())
            stop(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable private fun EventStrip(rt:Runtime,live:Live) {
    val feedback=pulse()
    var menu by remember {mutableStateOf(false)}
    val count=live.events.count {it.manual}
    fun mark(type:Event?=null) {
        feedback()
        if(live.events.size<1000) {
            if(type==null) rt.monitor.mark() else rt.monitor.mark(type)
            rt.message.value=S.marked
        } else rt.message.value=S.save_limit
        menu=false
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
        Surface(onClick={mark()},modifier=Modifier.weight(1f).fillMaxHeight().testTag("mark"),
            color=cs.surfaceContainerHigh,shape=RoundedCornerShape(6.dp,6.dp,6.dp,24.dp)) {
            Row(Modifier.heightIn(min=50.dp).padding(horizontal=12.dp,vertical=8.dp),
                horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterHorizontally),
                verticalAlignment=Alignment.CenterVertically) {
                Glyph(D.ic_flag,Modifier.size(19.dp),tint=cs.primary)
                Text(s(S.mark),Modifier.weight(1f,false),style=MaterialTheme.typography.labelLarge,color=cs.onSurface)
                if(count>0) Text(num(count),Modifier.background(cs.primaryContainer,CircleShape).padding(horizontal=8.dp,vertical=2.dp),
                    style=MaterialTheme.typography.labelMedium,color=cs.onPrimaryContainer)
            }
        }
        Box(Modifier.fillMaxHeight()) {
            Surface(onClick={feedback();menu=true},modifier=Modifier.width(58.dp).fillMaxHeight(),
                color=cs.surfaceContainerHigh,shape=RoundedCornerShape(6.dp,6.dp,24.dp,6.dp)) {
                Box(contentAlignment=Alignment.Center){Glyph(D.ic_expand_more,Modifier.size(23.dp),s(S.markers),cs.primary)}
            }
            DropdownMenu(menu,{menu=false},shape=RoundedCornerShape(22.dp),containerColor=cs.surfaceContainerHigh) {
                Event.entries.take(5).forEach { type->
                    DropdownMenuItem({Text(s(type.label))},{mark(type)})
                }
            }
        }
    }
}

@Composable internal fun Controls(rt:Runtime,p:Options,live:Live,status:Status) {
    val active=live.mode!=Mode.IDLE
    val settings=if(active) live.config ?: p else p
    val open=LocalTool.current
    val report=LocalReport.current
    val last by rt.recent.collectAsStateWithLifecycle()
    val records by rt.records.collectAsStateWithLifecycle()
    var edit by rememberSaveable {mutableStateOf(false)}
    var clear by rememberSaveable {mutableStateOf(false)}
    val scheme=MaterialTheme.motionScheme
    val bottom by animateDpAsState(if(live.mode==Mode.PAUSED) 24.dp else 6.dp,scheme.fastSpatialSpec())
    val feedback=pulse()
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Surface(shape=RoundedCornerShape(24.dp,24.dp,bottom,bottom),color=cs.surfaceContainer,contentColor=cs.onSurface) {
            Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=13.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                ProbeHeading(settings,active){edit=true}
                status.block(settings.mobile)?.let {Outcome.ALERT.Badge(s(it.label))}
                AnimatedContent(live.mode,transitionSpec={
                    fadeIn(scheme.fastEffectsSpec()).togetherWith(fadeOut(scheme.fastEffectsSpec()))
                        .using(SizeTransform(clip=true){_,_->scheme.fastSpatialSpec()})
                },label="sessionControls") {mode->
                    if(mode==Mode.IDLE) {
                        Primary(S.start,D.ic_play,Modifier.fillMaxWidth().testTag("start")) {rt.monitor.start(p)}
                    } else Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        SplitLine()
                        SessionTimer(live){clear=true}
                        SessionButtons(rt,mode)
                    }
                }
            }
        }
        AnimatedContent(live.mode,transitionSpec={
            fadeIn(scheme.fastEffectsSpec()).togetherWith(fadeOut(scheme.fastEffectsSpec()))
                .using(SizeTransform(clip=true){_,_->scheme.fastSpatialSpec()})
        },label="sessionTools") {mode->
            when(mode) {
                Mode.IDLE->Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    SessionShortcut(Tool.GAME,Modifier.weight(1f).fillMaxHeight(),open)
                    SessionShortcut(Tool.FLOAT,Modifier.weight(1f).fillMaxHeight(),open)
                }
                Mode.RUNNING->EventStrip(rt,live)
                Mode.PAUSED->Spacer(Modifier.fillMaxWidth())
            }
        }
        if(!active) last?.takeIf { id->records.any {it.id==id} }?.let {id->
            Surface(onClick={feedback();report(id)},modifier=Modifier.fillMaxWidth().padding(top=5.dp).testTag("latest"),
                shape=RoundedCornerShape(20.dp),color=cs.secondaryContainer,contentColor=cs.onSecondaryContainer) {
                Row(Modifier.padding(horizontal=15.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Glyph(D.ic_plot,Modifier.size(21.dp))
                    Text(s(S.report),Modifier.weight(1f),style=controlTitle)
                    Glyph(D.ic_chevron_right,Modifier.size(20.dp))
                }
            }
        }
    }
    if(clear) Confirm(S.clear,{clear=false}) {rt.monitor.stop(true)}
    if(edit) MonitoringSheet(rt,p){edit=false}
}
