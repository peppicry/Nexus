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

import androidx.compose.ui.res.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.selection.toggleable

internal val windowDp: DpSize @Composable get() {
    val size=LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { DpSize(size.width.toDp(),size.height.toDp()) }
}
internal val cs @Composable get() = MaterialTheme.colorScheme
@Composable internal fun s(id: Int) = stringResource(id)
@Composable internal fun Glyph(icon: Int,modifier: Modifier=Modifier,label: String?=null,tint: Color=LocalContentColor.current) =
    Icon(painterResource(icon),label,modifier.size(24.dp),tint)
@Composable internal fun pulse(): () -> Unit {
    val h = LocalHapticFeedback.current
    val enabled = LocalOptions.current.haptics
    return { if (enabled) h.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
}
@Composable internal fun Action(icon: Int,label: Int,click: ()->Unit) {
    val feedback = pulse()
    IconButton({ feedback(); click() }) { Glyph(icon,label=s(label)) }
}
@Composable internal fun Primary(label: Int,icon: Int,modifier: Modifier=Modifier,enabled: Boolean=true,click: ()->Unit) {
    val feedback = pulse()
    val press = remember { MutableInteractionSource() }
    Button(onClick={ feedback(); click() },modifier=modifier.heightIn(min=52.dp).pressMotion(press),
        interactionSource=press,enabled=enabled,contentPadding=PaddingValues(horizontal=18.dp,vertical=10.dp)) {
        Glyph(icon,modifier=Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(s(label),style=MaterialTheme.typography.titleSmall,textAlign=TextAlign.Center)
    }
}
@Composable internal fun Sheet(label: Int,icon: Int,close: ()->Unit,body: @Composable ColumnScope.()->Unit) {
    val scroll = rememberScrollState()
    val compact = windowDp.height.value < 420 || LocalDensity.current.fontScale > 1.4f
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberBottomSheetState(initialValue=SheetValue.Hidden,
            enabledValues=setOf(SheetValue.Hidden,SheetValue.Expanded)),contentColor=cs.onSurface,
        dragHandle=null,shape=RoundedCornerShape(topStart=30.dp,topEnd=30.dp),containerColor=cs.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().imePadding().then(if(compact) Modifier.verticalScroll(scroll) else Modifier)) {
            Box(Modifier.padding(top=10.dp,bottom=4.dp).size(34.dp,4.dp).align(Alignment.CenterHorizontally)
                .background(cs.outlineVariant,CircleShape))
            Row(Modifier.fillMaxWidth().padding(start=18.dp,end=10.dp,top=6.dp,bottom=10.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(36.dp).facetBackground(Facet.GENERAL,cs.primaryContainer),contentAlignment=Alignment.Center) {
                    Glyph(icon,Modifier.size(21.dp),tint=cs.onPrimaryContainer)
                }
                Text(s(label),Modifier.weight(1f).semantics { heading() },style=MaterialTheme.typography.titleLarge.copy(
                    fontSize=20.sp,lineHeight=25.sp,textAlign=TextAlign.Start,lineBreak=LineBreak.Heading))
                Action(D.ic_close,S.close,close)
            }
            if(!compact && scroll.canScrollBackward) HorizontalDivider(color=cs.outlineVariant.copy(alpha=.65f))
            Column(Modifier.fillMaxWidth().then(if(compact) Modifier else Modifier.weight(1f,false).verticalScroll(scroll))
                .padding(start=16.dp,end=16.dp,top=4.dp,bottom=24.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=body)
        }
    }
}
@Composable internal fun Confirm(title: Int,close: ()->Unit,accept: ()->Unit) {
    AlertDialog(close,confirmButton={ TextButton({ close(); accept() }) { Text(s(title),color=cs.error) } },
        dismissButton={ TextButton(close) { Text(s(S.cancel)) } },containerColor=lerp(cs.surfaceContainerHigh,tones(Facet.DIAGNOSTICS).surface,.3f),
        icon={ FacetIcon(D.ic_warning,Facet.DIAGNOSTICS) },title={ Text(s(title)) },text={ Text(s(S.confirm)) })
}
@Composable internal fun Panel(modifier: Modifier=Modifier, color: Color=cs.surfaceContainer,body: @Composable ColumnScope.()->Unit) {
    Surface(modifier.fillMaxWidth(),color=color,shape=RoundedCornerShape(22.dp),contentColor=cs.onSurface) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=body)
    }
}
@Composable internal fun Fold(label: Int,icon: Int,facet: Facet=Facet.GENERAL,summary: String?=null,
                             initially: Boolean=false,body: @Composable ColumnScope.()->Unit) {
    var open by rememberSaveable { mutableStateOf(initially) }
    val feedback=pulse()
    val source=remember { MutableInteractionSource() }
    val t=tones(facet)
    val motion=LocalOptions.current.motion
    val angle by animateFloatAsState(if(open) 180f else 0f,if(motion) MaterialTheme.motionScheme.fastSpatialSpec() else snap())
    Surface(Modifier.fillMaxWidth().pressMotion(source),shape=RoundedCornerShape(22.dp),
        color=lerp(cs.surfaceContainer,t.surface,.22f),contentColor=cs.onSurface) {
        Column {
            Row(Modifier.fillMaxWidth().toggleable(open,interactionSource=source,indication=LocalIndication.current,role=Role.Button) {
                feedback(); open=it
            }.padding(horizontal=14.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                FacetIcon(icon,facet,open)
                Column(Modifier.weight(1f)) {
                    Text(s(label),style=controlTitle)
                    if(!summary.isNullOrBlank()) Note(summary)
                }
                Glyph(D.ic_expand_more,modifier=Modifier.rotate(angle))
            }
            AnimatedVisibility(open,enter=expandVertically(if(motion) spring() else snap()) + fadeIn(if(motion) tween(150) else snap()),
                exit=shrinkVertically(if(motion) spring() else snap()) + fadeOut(if(motion) tween(90) else snap())) {
                Column(Modifier.padding(start=16.dp,end=16.dp,bottom=16.dp),verticalArrangement=Arrangement.spacedBy(7.dp),content=body)
            }
        }
    }
}
@Composable internal fun Note(value: String) = Text(value,color=cs.onSurfaceVariant,style=detailStyle)
@Composable internal fun Caption(label: Int) = Text(s(label),Modifier.padding(top=6.dp,start=3.dp).semantics { heading() },
    style=MaterialTheme.typography.titleSmall,color=cs.onSurfaceVariant)
@Composable internal fun KV(k: Int,v: String?) = KV(s(k),v)
@Composable internal fun KV(k: String,v: String?) {
    val value=v?.takeIf { it.isNotBlank() } ?: "—"
    val modifier=Modifier.fillMaxWidth().semantics(mergeDescendants=true) {}
    val style=MaterialTheme.typography.titleSmall.copy(fontFeatureSettings="tnum")
    if(value.length>27 || LocalDensity.current.fontScale>1.45f) {
        Column(modifier) {
            Note(k)
            Text(value,style=style)
        }
    } else Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(k,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,color=cs.onSurfaceVariant)
        Text(value,Modifier.weight(1f),textAlign=TextAlign.End,style=style)
    }
}
@Composable internal fun Toggle(label: Int,value: Boolean,enabled: Boolean=true,change: (Boolean)->Unit) {
    val feedback=pulse()
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).toggleable(value,enabled=enabled,role=Role.Switch) { feedback(); change(it) },
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(s(label),Modifier.weight(1f),style=controlTitle)
        Switch(value,null,enabled=enabled,thumbContent=if(value) ({ Glyph(D.ic_check,modifier=Modifier.size(16.dp)) }) else null)
    }
}
@Composable internal fun Pick(label: Int,values: List<String>,index: Int,change: (Int)->Unit) {
    var menu by remember { mutableStateOf(false) }
    val feedback=pulse()
    Box {
        Row(Modifier.fillMaxWidth().heightIn(min=54.dp).clickable { menu=true; feedback() },verticalAlignment=Alignment.CenterVertically) {
            val value=values.getOrNull(index) ?: "—"
            if(value.length<=14 && LocalDensity.current.fontScale<=1.2f) {
                Text(s(label),Modifier.weight(1f).padding(end=8.dp),style=MaterialTheme.typography.bodyLarge)
                Text(value,style=MaterialTheme.typography.labelLarge,color=cs.primary)
            } else Column(Modifier.weight(1f)) {
                Text(s(label),style=MaterialTheme.typography.bodyLarge)
                Text(value,style=MaterialTheme.typography.labelLarge,color=cs.primary)
            }
            Glyph(D.ic_expand_more,Modifier.padding(start=5.dp).size(20.dp),tint=cs.primary)
        }
        DropdownMenu(menu,{menu=false},shape=RoundedCornerShape(26.dp),containerColor=cs.surfaceContainerHigh) {
            values.forEachIndexed { i,v ->
                DropdownMenuItem(text={ Text(v) },onClick={ feedback(); change(i); menu=false },
                    modifier=Modifier.padding(horizontal=7.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (i==index) cs.primaryContainer else Color.Transparent).semantics { selected=i==index },
                    trailingIcon=if(i==index) ({ Glyph(D.ic_check) }) else null)
            }
        }
    }
}

internal fun num(v: Number?,unit: String="",digits: Int=2): String {
    if (v == null) return "—"
    val fmt = NumberFormat.getNumberInstance().apply { maximumFractionDigits=digits }
    return fmt.format(v) + if (unit.isEmpty()) "" else " $unit"
}
internal fun ms(v: Number?) = num(v,"ms")
internal fun mbps(v: Number?) = num(v,"Mbit/s",3)
internal fun span(t: Long) = String.format(Locale.getDefault(),"%02d:%02d:%02d",t/3600000,t/60000%60,t/1000%60)
internal fun date(t: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.MEDIUM).format(java.util.Date(t))
@Composable internal fun bool(v: Boolean?) = when(v) { null -> "—"; true -> s(S.yes); false -> s(S.no) }
@Composable internal fun Link.label() = when(this) {
    Link.WIFI -> s(S.wifi); Link.CELL -> s(S.cell); Link.ETHERNET -> "Ethernet"; Link.VPN -> "VPN"
    Link.OTHER -> s(S.other); Link.OFFLINE -> s(S.offline)
}
@Composable internal fun Set<Link>.names() = map { it.label() }.joinToString(" + ")
@Composable internal fun Protocol.label() = if (this==Protocol.LOCAL) s(S.connection) else name
internal val Protocol.metric get() = when(this) {
    Protocol.DNS -> S.dns_time; Protocol.HTTPS -> S.total; Protocol.TCP -> S.tcp_time; Protocol.LOCAL -> S.connection
}
internal val Issue.label get() = when(this) {
    Issue.OK -> S.ok; Issue.DNS -> S.dns_fail; Issue.TCP -> S.tcp_fail; Issue.REFUSED -> S.refused
    Issue.TIMEOUT -> S.timeout_fail; Issue.CERTIFICATE -> S.cert_fail; Issue.TLS -> S.tls_fail
    Issue.HTTP -> S.http_fail; Issue.OFFLINE -> S.offline; Issue.PORTAL -> S.portal
    Issue.CANCELLED -> S.cancelled; Issue.UNKNOWN -> S.missing; Issue.CHANGED -> S.changed
    Issue.POLICY -> S.policy; Issue.PAUSED -> S.paused; Issue.GAP -> S.gap; Issue.UNVALIDATED -> S.unvalidated
    Issue.NO_ROUTE -> S.no_route; Issue.RESET -> S.reset; Issue.LITERAL -> S.numeric_dns
}
@Composable internal fun MetricsHelp() {
    Text(s(S.method_note)); Text(s(S.stats_note)); Text(s(S.traffic_note))
}

@Composable internal fun CaptionRow(title:Int, modifier:Modifier=Modifier,content:@Composable RowScope.()->Unit={}) {
    Row(modifier.fillMaxWidth().padding(start=2.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(s(title),Modifier.weight(1f).semantics {heading()},style=controlTitle)
        content()
    }
}

@Composable internal fun MetricValue(value:String,unit:String, tint:Color=cs.onSurface,
    unitTint:Color=cs.onSurfaceVariant, style:androidx.compose.ui.text.TextStyle=MaterialTheme.typography.headlineSmall) {
    FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp),itemVerticalAlignment=Alignment.CenterVertically) {
        MovingValue(value,style,tint)
        if(unit.isNotBlank() && value!="—") Text(unit,style=MaterialTheme.typography.labelMedium,color=unitTint)
    }
}

@Composable internal fun SplitLine(color:Color=cs.outlineVariant) =
    HorizontalDivider(color=color.copy(alpha=color.alpha*.60f),thickness=1.dp)

@Composable internal fun Choice(text:String,selected:Boolean,onClick:()->Unit,
    tint:Color=cs.primary,surface:Color=cs.primaryContainer,check:Boolean=false) {
    val tap=pulse()
    val scheme=MaterialTheme.motionScheme
    val fill by animateColorAsState(if(selected)surface else cs.surfaceContainerHigh,scheme.fastEffectsSpec())
    val color=if(selected)legible(tint,surface) else cs.onSurfaceVariant
    Box(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(18.dp))
        .toggleable(selected,role=Role.Checkbox){tap();onClick()},contentAlignment=Alignment.Center) {
        Row(Modifier.background(fill,RoundedCornerShape(16.dp)).padding(horizontal=13.dp,vertical=8.dp),
            horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically) {
            if(selected && check) Glyph(D.ic_check,Modifier.size(16.dp),tint=color)
            Text(text,style=MaterialTheme.typography.labelLarge,color=color)
        }
    }
}

@Composable internal fun ProtocolIcon(method:Protocol,icon:Int=method.icon,size:Dp=38.dp) {
    val t=method.category.tones()
    Box(Modifier.size(size).facetBackground(method.facet,t.surface),contentAlignment=Alignment.Center) {
        Glyph(icon,Modifier.size(size*.55f),tint=t.accent)
    }
}
