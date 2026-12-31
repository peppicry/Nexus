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

@Composable internal fun Result(probe: Probe) {
    val issue=probe.issue
    val title=probe.method.metric
    Panel(color=probe.method.category.tones().surface) {
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
            ProtocolIcon(probe.method)
            Column { Text(s(title),style=controlTitle); issue.outcome.Badge(s(issue.label),probe.method.category.tones().surface) }
        }
        with(probe) {
            status?.let { ConnectionRows(it) }
            resolver?.let { KV("DNS",it) }
            dns?.let { KV(S.dns_time,ms(it)) }
            if(method==Protocol.DNS) {
                KV("IPv4",num(v4)); KV("IPv6",num(v6))
                answers.forEach { Text(it,style=MaterialTheme.typography.bodyMedium) }
            }
            tcp?.let { KV(S.tcp_time,ms(it)) }
            tls?.let { KV(S.tls_time,ms(it)) }
            first?.let { KV(S.first,ms(it)) }
            total?.let { KV(S.total,ms(it)) }
            code?.let { KV(S.http_code,it.toString()) }
        }
        val hint=when(issue) {
            Issue.DNS -> S.dns_hint
            Issue.TCP,Issue.REFUSED,Issue.NO_ROUTE,Issue.TIMEOUT -> S.host_hint
            Issue.CERTIFICATE,Issue.TLS -> S.ssl_hint
            Issue.HTTP -> S.http_hint
            else -> null
        }
        if(hint!=null) { Caption(S.hypothesis); Note(s(hint)) }
    }
}

@Composable internal fun Probe.brief()=when {
    latency!=null->ms(latency)
    issue==Issue.OK && method==Protocol.LOCAL->s(S.online)
    else->s(issue.label)
}
internal fun clock(t:Long)=DateFormat.getTimeInstance(DateFormat.MEDIUM).format(java.util.Date(t))

@Composable private fun TestCard(method:Protocol,test:Diagnostic,modifier:Modifier,run:()->Unit,detail:(Probe)->Unit) {
    val result=test.latest[method]
    val active=test.active==method
    val scheme=MaterialTheme.motionScheme
    val colors=method.category.tones()
    val radius by animateDpAsState(if(active) 30.dp else 22.dp,scheme.fastSpatialSpec())
    val fill by animateColorAsState(if(active) lerp(colors.surface,colors.accent,.20f) else colors.surface,scheme.fastEffectsSpec())
    val press=remember {MutableInteractionSource()}
    val feedback=pulse()
    val action:()->Unit={feedback();if(!active && result!=null) detail(result.second) else if(test.active==null) run()}
    Surface(onClick=action,enabled=!active && (result!=null || test.active==null),interactionSource=press,
        modifier=modifier.pressMotion(press).testTag("card_"+method.name),shape=RoundedCornerShape(radius),color=fill,contentColor=colors.text) {
        Column(Modifier.padding(start=14.dp,end=12.dp,top=11.dp,bottom=14.dp),
            verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom=4.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.SpaceBetween) {
                Box(Modifier.size(44.dp).facetBackground(method.facet,colors.accent,!active),contentAlignment=Alignment.Center) {
                    if(active && LocalOptions.current.motion) LoadingIndicator(Modifier.size(29.dp),color=ink(colors.accent))
                    else Glyph(method.icon,Modifier.size(24.dp),tint=ink(colors.accent))
                }
                FilledTonalIconButton({feedback();run()},Modifier.testTag("run_"+method.name),enabled=test.active==null,
                    colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=colors.accent.copy(.14f),contentColor=colors.accent)) {
                    Glyph(D.ic_play,label=s(S.run)+" · "+method.label())
                }
            }
            Text(method.label(),style=controlTitle,color=colors.accent)
            when {
                active->{
                    Text(s(S.testing),style=MaterialTheme.typography.bodyMedium,color=colors.text)
                    if(LocalOptions.current.motion) LinearWavyProgressIndicator(Modifier.fillMaxWidth(),color=colors.accent)
                }
                result==null->Text(s(S.not_run),style=MaterialTheme.typography.bodyMedium,color=colors.detail)
                else->{
                    val probe=result.second
                    val outcome=probe.issue.outcome
                    if(probe.latency!=null) MetricValue(num(probe.latency),"ms",colors.text,colors.detail,
                        MaterialTheme.typography.titleLarge)
                    else MovingValue(probe.brief(),if(probe.issue==Issue.OK) MaterialTheme.typography.titleLarge
                        else MaterialTheme.typography.bodyMedium,colors.text)
                    Row(Modifier.fillMaxWidth().padding(top=3.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        Glyph(outcome.icon,Modifier.size(17.dp),s(outcome.label),outcome.foreground(fill,cs.error,colors.detail))
                        Text(clock(result.first),Modifier.weight(1f),style=detailStyle.copy(fontFeatureSettings="tnum"),color=colors.detail)
                        Glyph(D.ic_chevron_right,Modifier.size(17.dp),s(S.info),colors.accent)
                    }
                }
            }
        }
    }
}

@Composable internal fun DiagnosticPage(rt:Runtime,p:Options) {
    val test by rt.diagnostics.state.collectAsStateWithLifecycle()
    val link by rt.network.state.collectAsStateWithLifecycle()
    var edit by rememberSaveable {mutableStateOf(false)}
    var scan by rememberSaveable {mutableStateOf(false)}
    var detail by remember {mutableStateOf<Probe?>(null)}
    val current=test.active
    val busy=current!=null
    val methods=listOf(Protocol.LOCAL,Protocol.DNS,Protocol.TCP,Protocol.HTTPS)
    PageBody {
        Panel {
            Destination(if(busy)test.config ?: p else p,diagnostic=true){edit=true}
            link.status.block(p.mobile)?.let {Note(s(it.label))}
            if(!busy) Primary(S.full,D.ic_science,Modifier.fillMaxWidth().testTag("full")) { rt.diagnostics.run(p,null) }
            else {
                val total=if(test.full) 4 else 1
                Text(requireNotNull(current).label()+" · "+(test.results.size+1).coerceAtMost(total)+"/"+total,style=controlTitle)
                LinearProgressIndicator({test.results.size.toFloat()/total},Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    OutlinedButton({rt.diagnostics.cancel(false)}) {Text(s(if(test.full) S.skip else S.cancel))}
                    if(test.full) TextButton({rt.diagnostics.cancel(true)}) {Text(s(S.cancel_all))}
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cols=when {maxWidth>800.dp && LocalDensity.current.fontScale<=1.2f->4
                maxWidth>=282.dp && LocalDensity.current.fontScale<=1.15f->2;else->1}
            Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
                methods.chunked(cols).forEach { group->
                    Row(Modifier.height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                        group.forEach { method->
                            TestCard(method,test,Modifier.weight(1f).fillMaxHeight(),{rt.diagnostics.run(p,method)}){detail=it}
                        }
                    }
                }
            }
        }
        if(!busy && test.results.isNotEmpty()) {
            val problems=test.results.any {it.issue!=Issue.OK}
            val summary=test.results.count {it.issue==Issue.OK}.toString()+" / "+(if(test.full)4 else 1)+
                "  ·  "+(test.config?.host ?: p.host)
            key(test.results) {
                Fold(S.observations,if(problems) D.ic_warning else D.ic_check,
                    if(problems) Facet.UPDATES else Facet.GENERAL,summary,initially=problems) {
                    test.results.forEach { r->
                        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable {detail=r},
                            horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(r.method.label(),Modifier.weight(1f),style=controlTitle,color=r.method.category.tones().accent)
                            Box(Modifier.weight(1.7f)){r.issue.outcome.Badge(r.brief())}
                            Glyph(D.ic_chevron_right)
                        }
                    }
                }
            }
        }
        Surface(onClick={scan=true},modifier=Modifier.fillMaxWidth().testTag("wifiSurvey"),
            color=cs.surfaceContainer,shape=RoundedCornerShape(22.dp)) {
            Row(Modifier.padding(horizontal=14.dp,vertical=11.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),
                verticalAlignment=Alignment.CenterVertically) {
                FacetIcon(D.ic_wifi,Facet.PALETTE)
                Text(s(S.wifi_analyzer),Modifier.weight(1f),style=controlTitle)
                Glyph(D.ic_chevron_right,tint=cs.primary)
            }
        }
    }
    if(scan) Analyzer(rt){scan=false}
    if(edit) MonitoringSheet(rt,p){edit=false}
    detail?.let {r->Sheet(S.info,r.method.icon,{detail=null}){Result(r);Note(s(S.destination_note))}}
}
