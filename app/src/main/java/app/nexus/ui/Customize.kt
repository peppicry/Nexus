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


import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.zIndex

internal enum class Tool(val title:Int,val icon:Int,val facet:Facet) {
    BOARD(S.personalize,D.ic_grid,Facet.PALETTE),GAME(S.games,D.ic_games,Facet.LAB),
    FLOAT(S.overlay,D.ic_float,Facet.GENERAL),ALERT(S.alerts,D.ic_bell,Facet.UPDATES),
    WIDGET(S.widgets,D.ic_layers,Facet.ACCESS)
}
internal val LocalTool=compositionLocalOf<(Tool)->Unit> {{}}
internal val LocalReport=compositionLocalOf<(Long)->Unit> {{}}
internal val CardId.label get()=when(this) {
    CardId.CONNECTION->S.connection;CardId.CONTROL->S.monitoring;CardId.TRAFFIC->S.traffic
    CardId.CHART->S.graphs;CardId.STATS->S.details;CardId.NETWORK->S.network
}
internal val Fact.label get()=when(this) {
    Fact.SIGNAL->S.signal;Fact.BAND->S.band;Fact.STANDARD->S.standard;Fact.IP->S.ip
    Fact.DNS->S.private_dns;Fact.METERED->S.metered
}
@Composable internal fun MetricsPick(label:Int,current:Set<Metric>,metrics:List<Metric> = Metric.entries,
    change:(Set<Metric>)->Unit) {
    Caption(label)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        metrics.forEach { m ->
            val t=m.category.tones()
            Choice(s(m.label),m in current,{change(current.toggleOne(m))},t.accent,t.surface,true)
        }
    }
}
@Composable internal fun Swatches(label:Int,value:Int,select:(Int)->Unit) {
    Caption(label)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        (listOf(0xF1F7FF,0x101D35,0x050607,0x006D78,0x2353A0,0x593D9A,0x00CBE4,
            0x7AB8FF,0x22C589,0xFCAC22,0xDE4250,0xBE83FA,value)).distinct().forEach { code ->
            val fill=rgb(code)
            Box(Modifier.size(48.dp).clip(CircleShape).clickable {select(code)}
                .semantics {selected=code==value;contentDescription="#%06X".format(code)}.padding(5.dp)
                .border(1.dp,cs.outlineVariant,CircleShape).background(fill,CircleShape),contentAlignment=Alignment.Center) {
                if(code==value) Glyph(D.ic_check,tint=ink(fill))
            }
        }
    }
}
@Composable internal fun BoardEditor(rt:Runtime,board:Board) {
    fun edit(f:(Board)->Board) = rt.change { it.copy(board=f(it.board)) }
    val feedback=pulse()
    val order=board.order
    val scheme=MaterialTheme.motionScheme
    val heights=remember {mutableStateMapOf<CardId,Int>()}
    var drag by remember { mutableStateOf<CardId?>(null) }
    var dy by remember {mutableFloatStateOf(0f)}
    val from=order.indexOf(drag)
    fun position(start:Int,distance:Float):Int {
        if(start<0)return -1
        var i=start;var remaining=kotlin.math.abs(distance)
        val step=if(distance<0) -1 else 1
        while(i+step in order.indices) {
            val h=heights[order[i+step]] ?: break
            if(remaining<h*.5f) break
            remaining-=h;i+=step
        }
        return i
    }
    val goal=position(from,dy)
    fun move(a:Int,b:Int) {if(a!=b && b in order.indices){feedback();edit {it.copy(order=it.order.relocate(a,b))}}}
    Note(s(S.drag))
    Column {
        order.forEachIndexed { index,c -> key(c) {
            val offset=when {
                from<0 || c==drag -> 0f
                index>from && index<=goal -> -(heights[drag] ?: 0).toFloat()
                index<from && index>=goal -> (heights[drag] ?: 0).toFloat()
                else -> 0f
            }
            val slide by animateFloatAsState(offset,scheme.fastSpatialSpec())
            val finish by rememberUpdatedState({
                // The last pointer event may arrive before another composition.
                move(index,position(index,dy));drag=null;dy=0f
            })
            val up=s(S.move_up);val down=s(S.move_down);val title=s(c.label);val description=s(S.drag)
            Row(Modifier.fillMaxWidth().onSizeChanged {heights[c]=it.height}.zIndex(if(drag==c)1f else 0f)
                .graphicsLayer {translationY=if(drag==c) dy else slide}
                .padding(vertical=2.dp).background(if(drag==c)cs.primaryContainer else cs.surfaceContainerHigh,RoundedCornerShape(18.dp))
                .padding(end=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).testTag("drag_"+c.name).semantics {
                    contentDescription=description+" · "+title
                    customActions=buildList {
                        if(index>0) add(CustomAccessibilityAction(up){ move(index,index-1);true })
                        if(index<order.lastIndex) add(CustomAccessibilityAction(down){ move(index,index+1);true })
                    }
                }.pointerInput(c) {
                    detectDragGestures(onDragStart={drag=c;dy=0f;feedback()},onDragCancel={drag=null;dy=0f},
                        onDragEnd={finish()}) { change,delta-> change.consume();dy+=delta.y }
                },contentAlignment=Alignment.Center) { Glyph(D.ic_drag) }
                Text(title,Modifier.weight(1f),style=controlTitle,color=if(c in board.hidden) cs.onSurfaceVariant else cs.onSurface)
                if(c!=CardId.CONTROL) Checkbox(c !in board.hidden, {edit { it.copy(hidden=it.hidden.toggle(c)) }},
                    Modifier.semantics { contentDescription=title })
            }
        } }
    }
    Toggle(S.stacked,board.stacked){ v->edit {it.copy(stacked=v)} }
    Toggle(S.tall,board.tall){ v->edit {it.copy(tall=v)} }
    Toggle(S.passive,board.passive){ v->edit {it.copy(passive=v)} }
    Caption(S.connection)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Fact.entries.forEach { f ->
            Choice(s(f.label),f in board.facts,{ edit {it.copy(facts=it.facts.toggle(f))} },check=true)
        }
    }
    MetricsPick(S.favorite,board.favorites,traces){v->edit {it.copy(favorites=v)}}
    Pick(S.primary_plot,traces.map {s(it.label)},traces.indexOf(board.primary)){ i->edit {it.copy(primary=traces[i])} }
    Fold(S.colors,D.ic_palette) {
        var i by rememberSaveable {mutableIntStateOf(0)}
        Pick(S.graphs,traces.map {s(it.label)},i){i=it}
        val m=traces[i]
        Swatches(m.label,board.colors[m] ?: m.category.seed){v->edit {it.copy(colors=it.colors+(m to v))}}
    }
    OutlinedButton({edit {Board()}},Modifier.testTag("restore")) {Text(s(S.restore))}
}

@Composable internal fun Shortcuts(rt:Runtime,p:Options) {
    val open=LocalTool.current

    Tool.entries.forEach { tool ->
        val desc=when(tool) {
            Tool.BOARD -> s(p.board.primary.label)
            Tool.ALERT -> s(if(p.alerts.enabled) S.on_state else S.off_state)
            Tool.FLOAT -> s(if(p.overlay.enabled) S.on_state else S.off_state)
            Tool.GAME -> p.gaming.protocol.name+" · "+num(p.gaming.interval,"s")
            Tool.WIDGET -> num(p.widget.period,"s")
        }
        val press=remember {MutableInteractionSource()}
        val held by press.collectIsPressedAsState()
        Surface(onClick={open(tool)},modifier=Modifier.fillMaxWidth().pressMotion(press).testTag("tool_"+tool.name),
            interactionSource=press,shape=if(tool==Tool.entries.last())RoundedCornerShape(6.dp,6.dp,22.dp,22.dp) else RoundedCornerShape(6.dp),color=cs.surfaceContainer) {
            Row(Modifier.padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                FacetIcon(tool.icon,tool.facet,!held)
                Column(Modifier.weight(1f)) {Text(s(tool.title),style=controlTitle); Note(desc)}
                Glyph(D.ic_chevron_right)
            }
        }
    }
}
