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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup

internal enum class Page(val label: Int,val icon: Int) {
    MONITOR(S.monitor,D.ic_monitor), DIAGNOSTICS(S.diagnostics,D.ic_science),
    HISTORY(S.history,D.ic_clock), SETTINGS(S.settings,D.ic_settings)
}
internal val LocalWide = compositionLocalOf { false }

@Composable fun Navigation(rt: Runtime,p: Options) {
    var page by rememberSaveable { mutableStateOf(Page.MONITOR) }
    var access by rememberSaveable { mutableStateOf(false) }
    var help by rememberSaveable { mutableStateOf(false) }
    var tool by rememberSaveable {mutableStateOf<Tool?>(null)}
    var requested by rememberSaveable {mutableStateOf<Long?>(null)}
    val showFloat by rt.showFloat.collectAsStateWithLifecycle()
    LaunchedEffect(showFloat) {if(showFloat){tool=Tool.FLOAT;rt.showFloat.value=false}}
    val showMonitor by rt.showMonitor.collectAsStateWithLifecycle()
    LaunchedEffect(showMonitor) {
        if(showMonitor) {
            page=Page.MONITOR
            tool=null
            help=false
            access=false
            rt.showMonitor.value=false
        }
    }
    val store=rememberSaveableStateHolder()
    val feedback=pulse()
    val go: (Page)->Unit = { feedback(); page=it }
    val snackbar=remember { SnackbarHostState() }
    val message by rt.message.collectAsStateWithLifecycle()
    val resources=LocalResources.current
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(resources.getString(it)); rt.message.value=null }
    }
    BackHandler(page!=Page.MONITOR) { page=Page.MONITOR }
    BoxWithConstraints(Modifier.fillMaxSize().background(cs.background)) {
        val rail=maxWidth>=600.dp && maxHeight>=270.dp
        val wide=maxWidth>=850.dp && LocalDensity.current.fontScale<1.3f
        Row {
            if(rail) Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical+WindowInsetsSides.Start))
                .width(78.dp).fillMaxHeight().selectableGroup().verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(10.dp,Alignment.CenterVertically),horizontalAlignment=Alignment.CenterHorizontally) {
                Page.entries.forEach { item ->
                    val current=page==item
                    Box(Modifier.size(50.dp).clip(CircleShape).testTag("nav_"+item.name)
                        .background(if(current) cs.primary else cs.surfaceContainerHigh)
                        .selectable(current,role=Role.Tab) { if(!current) go(item) },contentAlignment=Alignment.Center) {
                        Glyph(item.icon,label=s(item.label),tint=if(current) cs.onPrimary else cs.onSurfaceVariant)
                    }
                }
            }
            Scaffold(modifier=Modifier.weight(1f),containerColor=cs.background,
                topBar={
                    FlowRow(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal))
                        .widthIn(max=if(wide)1100.dp else 740.dp).padding(horizontal=16.dp,vertical=4.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                        Row(Modifier.heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically) {
                            if(page==Page.MONITOR) {
                                Glyph(D.brand,tint=Color.Unspecified,modifier=Modifier.size(43.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Nexus",style=MaterialTheme.typography.headlineLarge.copy(fontWeight=FontWeight.Bold,letterSpacing=(-1.5).sp))
                            } else Text(s(page.label),Modifier.semantics { heading() },style=MaterialTheme.typography.headlineMedium.copy(lineBreak=LineBreak.Heading))
                        }
                        Row(Modifier.heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically) {
                            if(page==Page.MONITOR) {
                                val a by rt.access.state.collectAsStateWithLifecycle()
                                val summary=when {
                                    !p.advanced->s(S.basic)
                                    !a.connected->s(S.disconnected)
                                    !a.granted->s(S.not_granted)
                                    else->a.uid?.let { uidLabel(it) } ?: "Shizuku"
                                }
                                val tiny=windowDp.width.value<355 || LocalDensity.current.fontScale>1.04f ||
                                    summary.length>9
                                Surface(onClick={access=true},shape=CircleShape,color=cs.surfaceContainerHigh,
                                    modifier=Modifier.heightIn(min=48.dp).widthIn(min=48.dp).testTag("headerAccess")) {
                                    Row(Modifier.padding(horizontal=if(tiny) 12.dp else 11.dp,vertical=5.dp),
                                        horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally),
                                        verticalAlignment=Alignment.CenterVertically) {
                                        Glyph(if(p.advanced && (!a.connected || !a.granted)) D.ic_link_off else D.ic_link,
                                            label=if(tiny) s(S.access)+" · "+summary else null,tint=cs.secondary,modifier=Modifier.size(20.dp))
                                        if(!tiny) Text(summary,style=MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                            if(page==Page.MONITOR) Action(D.ic_grid,S.personalize) {tool=Tool.BOARD}
                            Action(D.ic_info,S.metrics) { help=true }
                        }
                    }
                },bottomBar={ if(!rail) FloatingNavigation(page,go) },
                snackbarHost={SnackbarHost(snackbar)}) { insets ->
                Box(Modifier.padding(insets).consumeWindowInsets(insets).fillMaxSize(),contentAlignment=Alignment.TopCenter) {
                    CompositionLocalProvider(LocalWide provides wide,
                        LocalTool provides {feedback();tool=it},LocalReport provides {requested=it;go(Page.HISTORY)}) {
                        AnimatedContent(page,modifier=Modifier.widthIn(max=if(wide) 1100.dp else 740.dp).fillMaxSize(),
                            transitionSpec={ fadeIn(tween(if(p.motion)180 else 0)) togetherWith fadeOut(tween(if(p.motion)90 else 0)) }) { route ->
                            store.SaveableStateProvider(route.name) {
                                when(route) {
                                    Page.MONITOR -> MonitorPage(rt,p)
                                    Page.DIAGNOSTICS -> DiagnosticPage(rt,p)
                                    Page.HISTORY -> HistoryPage(rt,p,requested,{requested=null}) {r->
                                        val run=p.copy(host=r.host,port=r.port,timeout=r.timeout.takeIf {it>0} ?: p.timeout,
                                            interval=r.interval.takeIf {it>0} ?: p.interval,protocol=r.method,refresh=r.refresh ?: p.refresh)
                                        if(r.diagnostic) {go(Page.DIAGNOSTICS);rt.diagnostics.run(run,r.method.takeUnless {r.fullTest})}
                                        else {go(Page.MONITOR);rt.monitor.start(run,r.game)}
                                    }
                                    Page.SETTINGS -> SettingsPage(rt,p) { access=true }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    tool?.let { current->
        key(current) { Sheet(current.title,current.icon,{tool=null}) {
            when(current) {
                Tool.BOARD->BoardEditor(rt,p.board)
                Tool.GAME->GameOptions(rt,p,{tool=null;go(Page.MONITOR)},{tool=it})
                Tool.ALERT->AlertOptions(rt,p.alerts)
                Tool.FLOAT->OverlayOptions(rt,p.overlay)
                Tool.WIDGET->WidgetOptions(rt,p.widget)
            }
        }}
    }
    if(access) Sheet(S.compatibility,D.ic_shield,{access=false}) { Compatibility(rt,p) }
    if(help) Sheet(S.metrics,D.ic_info,{help=false}) {
        if(page==Page.DIAGNOSTICS) Text(s(S.destination_note))
        MetricsHelp()
        if(page==Page.DIAGNOSTICS) Note(s(S.privacy_note))
    }
}

@Composable internal fun PageBody(body: @Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start=16.dp,end=16.dp,top=6.dp,bottom=24.dp),
        verticalArrangement=Arrangement.spacedBy(11.dp),content=body)
}
