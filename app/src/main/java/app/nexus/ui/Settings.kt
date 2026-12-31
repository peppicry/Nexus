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

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import app.nexus.net.counters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable internal fun MonitoringSheet(rt: Runtime,p: Options,close: ()->Unit) {
    val live by rt.monitor.state.collectAsStateWithLifecycle()
    val tests by rt.diagnostics.state.collectAsStateWithLifecycle()
    var host by rememberSaveable { mutableStateOf(p.host) }
    var port by rememberSaveable { mutableStateOf(p.port.toString()) }
    val valid=normalizeHost(host)!=null && port.toIntOrNull() in 1..65535
    val notifications=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        rt.change { it.copy(background=allowed) }
        if(!allowed) rt.message.value=S.bg_unavailable
    }
    Sheet(S.monitoring,D.ic_tune,close) {
        if(live.mode!=Mode.IDLE || tests.active!=null) {
            val current=if(live.mode==Mode.IDLE) tests.config ?: p else live.config ?: p
            Note(s(S.session_lock))
            KV(S.target,current.host+":"+current.port)
            KV(S.protocol,tests.active?.takeIf {live.mode==Mode.IDLE}?.label() ?: current.protocol.label())
            if(tests.active==null) KV(S.interval,num(current.interval,"s"))
            KV(S.timeout,num(current.timeout,"s"))
        } else {
            Caption(S.target)
            OutlinedTextField(host,{host=it},Modifier.fillMaxWidth().testTag("host"),singleLine=true,label={Text(s(S.host))})
            OutlinedTextField(port,{port=it},Modifier.fillMaxWidth(),singleLine=true,label={Text(s(S.port))})
            if(!valid) Text(s(S.error_input),color=cs.error)
            Primary(S.save,D.ic_check,Modifier.fillMaxWidth(),enabled=valid) {
                val name=normalizeHost(host) ?: return@Primary
                val value=port.toIntOrNull() ?: return@Primary
                rt.change { it.copy(host=name,port=value) }
                close()
            }
            Note(s(S.destination_note))
            SplitLine()
            val protocols=Protocol.entries.filterNot { it==Protocol.LOCAL }
            Pick(S.protocol,protocols.map { it.label() },protocols.indexOf(p.protocol)) { i -> rt.change { it.copy(protocol=protocols[i]) } }
            NumberPick(S.interval,p.interval,listOf(1,2,5,10,15,30,60,120),"s") { v -> rt.change { it.copy(interval=v) } }
            NumberPick(S.refresh_interval,p.refresh,listOf(1,2,5,10),"s") { v -> rt.change { it.copy(refresh=v) } }
            NumberPick(S.timeout,p.timeout,listOf(1,2,3,5,10,15,30),"s") { v -> rt.change { it.copy(timeout=v) } }
            SplitLine()
            NumberPick(S.duration,p.duration,listOf(1,5,10,15,30,60,120),"min") { v -> rt.change { it.copy(duration=v) } }
            NumberPick(S.limit,p.limit,listOf(5,10,20,60,100,360,600,1200,3600),"") { v -> rt.change { it.copy(limit=v) } }
            Note(s(S.duration_paused)+" "+s(S.limit_note))
            SplitLine()
            Toggle(S.mobile,p.mobile) { v -> rt.change { it.copy(mobile=v) } }
            Toggle(S.background,p.background) { v ->
                if(v && !NotificationManagerCompat.from(rt.app).areNotificationsEnabled())
                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                else rt.change { it.copy(background=v) }
            }
            Note(s(S.bg_note))
        }
    }
}

@Composable internal fun NumberPick(label: Int,value: Int,list: List<Int>,unit: String,save: (Int)->Unit) =
    Pick(label,list.map { num(it,unit) },list.indexOf(value)) { save(list[it]) }

private val Availability.label get() = when(this) {
    Availability.READY -> S.ready; Availability.PARTIAL -> S.partial; Availability.MISSING -> S.missing
    Availability.DENIED -> S.denied; Availability.UNTESTED -> S.untested; Availability.UNCLEAR -> S.unclear
    Availability.DISCONNECTED -> S.disconnected; Availability.TIMEOUT -> S.timeout_fail
}
@Composable internal fun Compatibility(rt: Runtime,p: Options) {
    val access by rt.access.state.collectAsStateWithLifecycle()
    val c by rt.network.state.collectAsStateWithLifecycle()
    val n=c.status
    var tick by remember { mutableIntStateOf(0) }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        tick++; rt.network.refresh()
    }
    val count by produceState<Counter?>(null,tick) {value=withContext(Dispatchers.IO){counters()}}
    fun has(permission: String)=rt.network.granted(permission)
    KV("Android",Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT)
    KV(Build.MANUFACTURER,Build.MODEL)
    val advanced=p.advanced && access.connected && access.granted
    KV(S.access,if(advanced) "Shizuku" else s(S.basic))
    KV("Nexus · UID",android.os.Process.myUid().toString())
    Toggle(S.enable_shizuku,p.advanced) { value -> rt.change { it.copy(advanced=value) } }
    KV("Shizuku",s(if(!access.installed && !access.connected) S.missing else if(!access.connected) S.disconnected
        else if(!access.granted) S.not_granted else S.authorized))
    KV(S.installed,bool(access.installed))
    KV(S.connected,bool(access.connected))
    access.uid?.let { KV("Shizuku · UID","$it · "+uidLabel(it)) }
    access.readerUid?.let { KV("UserService · UID","$it · "+uidLabel(it)) }
    if(p.advanced && access.connected && !access.granted)
        Primary(S.authorize,D.ic_shield) {rt.access.authorize()}
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton({rt.network.refresh(); rt.access.refresh(); tick++}) {Text(s(S.refresh))}
        if(p.advanced) OutlinedButton({rt.access.refresh(true)}) {Text(s(S.reconnect))}
    }
    Caption(S.public_api)
    @Composable fun field(name: String,available: Boolean,partial: Boolean=false) =
        KV(name,s(if(partial) S.partial else if(available) S.ready else S.missing))
    field("ConnectivityManager",c.network!=null)
    field("NetworkCapabilities",n.validated!=null)
    field("LinkProperties",n.iface!=null)
    field("WifiInfo",n.radio!=null,n.radio!=null && n.radio.width==null)
    count?.let {field("TrafficStats",it.rx>=0 && it.tx>=0)} ?: KV("TrafficStats","—")
    field("SignalStrength",n.cellDbm!=null)
    val fine=Manifest.permission.ACCESS_FINE_LOCATION
    val phone=Manifest.permission.READ_PHONE_STATE
    KV("ScanResult",s(if(!has(fine)) S.not_granted else if(n.radio?.width==null) S.unclear else S.ready))
    KV("TelephonyManager",s(if(!has(phone)) S.not_granted else if(n.technology==null) S.unclear else S.ready))
    Caption(S.permissions)
    if(!has(fine)) {
        Note(s(S.location_note))
        OutlinedButton({request.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,fine))}) {Text(s(S.allow_width))}
    }
    if(!has(phone)) {
        Note(s(S.phone_note))
        OutlinedButton({request.launch(arrayOf(phone))}) {Text(s(S.allow_radio))}
    }
    Caption(S.advanced)
    Note(s(S.advanced_note))
    Note(s(S.advanced_fields))
    access.checkedAt?.let { KV(S.sample_time,date(it)) }
    if(advanced) Primary(if(access.busy) S.cancel else S.check,D.ic_refresh) {
        if(access.busy) rt.access.invalidate() else rt.access.inspect()
    }
    if(access.busy && p.motion) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    access.error?.let { Note(s(it.label)) }
    Operation.entries.forEach { op ->
        val item=access.results[op]
        val status=when {
            !p.advanced -> Availability.UNTESTED
            !access.connected -> Availability.DISCONNECTED
            !access.granted -> Availability.DENIED
            else -> item?.state ?: Availability.UNTESTED
        }
        HorizontalDivider()
        KV(op.command,s(status.label)+(item?.code?.let { " · rc $it" } ?: ""))
        if(advanced && item?.fields?.isNotEmpty()==true) {
            var show by rememberSaveable(op.name) { mutableStateOf(false) }
            TextButton({show=!show}) {Text(s(S.info)+" · "+item.fields.size)}
            if(show) item.fields.forEach { (k,v) ->
                val key = when(k) {
                    "Frequency" -> s(S.frequency)
                    "Link speed" -> s(S.negotiated)
                    "Wi-Fi standard" -> s(S.standard)
                    "Tx Link speed" -> "TX"
                    "Rx Link speed" -> "RX"
                    else -> k
                }
                KV(key,v.replace("stacked",s(S.wifi_virtual)))
            }
        }
    }
}

@Composable internal fun ExportActions(rt: Runtime,ids: Set<Long> = emptySet()) {
    val json=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if(it!=null) rt.write(it,false,ids)
    }
    val csv=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        if(it!=null) rt.write(it,true,ids)
    }
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton({json.launch("Nexus.json")}) {Text(s(S.export_json))}
        OutlinedButton({csv.launch("Nexus.csv")}) {Text(s(S.export_csv))}
    }
}

@Composable private fun Shortcut(label:Int,icon:Int,on:Boolean,modifier:Modifier,state:String?=null,enabled:Boolean=true,click:()->Unit) {
    val tap=pulse()
    val press=remember {MutableInteractionSource()}
    val down by press.collectIsPressedAsState()
    val scheme=MaterialTheme.motionScheme
    val active=on && state==null
    val radius by animateDpAsState(if(active) 25.dp else 19.dp,scheme.fastSpatialSpec())
    val fill by animateColorAsState(if(active)cs.primaryContainer else cs.surfaceContainer,scheme.fastEffectsSpec())
    val tint by animateColorAsState(if(!enabled)cs.onSurfaceVariant else if(active)cs.onPrimaryContainer else cs.primary,scheme.fastEffectsSpec())
    val behavior=if(state!=null) Modifier.clickable(press,ripple(),role=Role.Button){tap();click()}
        else Modifier.toggleable(on,press,ripple(),enabled,Role.Switch){tap();click()}
    val facet=when(label){ S.theme->Facet.PALETTE; S.dynamic->Facet.ACCESS; S.motion->Facet.GENERAL; else->Facet.LAB }
    Column(modifier.heightIn(min=100.dp).pressMotion(press).clip(RoundedCornerShape(radius)).background(fill)
        .then(behavior).padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom=4.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.SpaceBetween) {
            Box(Modifier.size(33.dp).facetBackground(facet,if(active)cs.primary else cs.surfaceContainerHigh,on!=down || state!=null && !down),
                contentAlignment=Alignment.Center) { Glyph(icon,Modifier.size(19.dp),tint=if(active)cs.onPrimary else tint) }
            if(state!=null) Row(verticalAlignment=Alignment.CenterVertically) {
                listOf(cs.primary,cs.secondary,cs.onSurface).forEach {
                    Box(Modifier.size(14.dp).background(it,CircleShape).border(1.dp,fill,CircleShape))
                }
                Glyph(D.ic_chevron_right,Modifier.size(18.dp),tint=tint)
            } else {
                val pos=animateDpAsState(if(active)17.dp else 2.dp,scheme.fastSpatialSpec())
                Box(Modifier.size(37.dp,22.dp).background(if(active)cs.primary else cs.outline,CircleShape)) {
                    Box(Modifier.offset {IntOffset(pos.value.roundToPx(),2.dp.roundToPx())}.size(18.dp)
                        .background(if(active)cs.onPrimary else cs.surface,CircleShape),contentAlignment=Alignment.Center) {
                        if(active) Glyph(D.ic_check,Modifier.size(13.dp),tint=cs.primary)
                    }
                }
            }
        }
        Text(s(label),Modifier.weight(1f,false),style=MaterialTheme.typography.titleSmall)
        Text(state ?: s(if(!enabled) S.missing else if(on) S.on_state else S.off_state),
            color=if(active)tint else cs.onSurfaceVariant,style=detailStyle)
    }
}
@Composable internal fun SettingsPage(rt: Runtime,p: Options,access: ()->Unit) {
    var monitor by rememberSaveable { mutableStateOf(false) }
    var clear by rememberSaveable { mutableStateOf(false) }
    var licenses by rememberSaveable { mutableStateOf(false) }
    var hex by rememberSaveable(p.accent) { mutableStateOf("%06X".format(p.accent)) }
    val themes=listOf(s(S.system_theme),s(S.light),s(S.dark),"AMOLED")
    val dynamic=supportsDynamic(LocalContext.current)
    PageBody {
        CaptionRow(S.quick)
        val columns=if(LocalWide.current)4 else if(LocalDensity.current.fontScale>1.32f || windowDp.width.value<320)1 else 2
        for(i in 0..3 step columns) Row(Modifier.height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            repeat(columns) { j ->
                val m=Modifier.weight(1f).fillMaxHeight()
                when(i+j) {
                    0 -> Shortcut(S.theme,D.ic_contrast,p.theme!=Theme.SYSTEM,m.testTag("theme"),themes[p.theme.ordinal]) {
                        rt.change { it.copy(theme=Theme.entries[(it.theme.ordinal+1)%4]) }
                    }
                    1 -> Shortcut(S.dynamic,D.ic_dynamic,p.dynamic && dynamic,m.testTag("dynamic"),enabled=dynamic) {
                        if(dynamic) rt.change { it.copy(dynamic=!it.dynamic) } else rt.message.value=S.missing
                    }
                    2 -> Shortcut(S.motion,D.ic_motion,p.motion,m.testTag("motion")) { rt.change { it.copy(motion=!it.motion) } }
                    3 -> Shortcut(S.haptics,D.ic_haptic,p.haptics,m) { rt.change { it.copy(haptics=!it.haptics) } }
                }
            }
        }
        Fold(S.appearance,D.ic_palette,Facet.PALETTE,themes[p.theme.ordinal]) {
            Pick(S.theme,themes,p.theme.ordinal) { i -> rt.change { it.copy(theme=Theme.entries[i]) } }
            Toggle(S.dynamic,p.dynamic && dynamic,dynamic) { v -> rt.change { it.copy(dynamic=v) } }
            Caption(S.palette)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf(BLUE,0x027E99,0x7C44D6,0x008453,0xBD3F62,0xD85200).forEach { color ->
                    val fill=rgb(color)
                    Box(Modifier.size(48.dp).clip(CircleShape).background(fill).clickable {
                        rt.change { it.copy(accent=color,dynamic=false) }
                    }.semantics {contentDescription="#%06X".format(color);selected=p.accent==color && !p.dynamic},
                        contentAlignment=Alignment.Center) { if(p.accent==color && !p.dynamic) Glyph(D.ic_check,tint=ink(fill)) }
                }
            }
            OutlinedTextField(hex,{hex=it.removePrefix("#").take(6)},singleLine=true,label={Text("HEX")},
                trailingIcon={Action(D.ic_check,S.save) {
                    if(hex.matches(Regex("[A-Fa-f0-9]{6}"))) { val color=hex.toInt(16);rt.change { it.copy(accent=color,dynamic=false) } }
                    else rt.message.value=S.error_input
                }})
            Toggle(S.dots,p.dots) {v->rt.change { it.copy(dots=v) }}
        }
        CaptionRow(S.monitoring,Modifier.padding(top=10.dp))
        Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Surface(shape=RoundedCornerShape(22.dp,22.dp,6.dp,6.dp),color=cs.surfaceContainer) {
                Box(Modifier.padding(horizontal=14.dp,vertical=9.dp)) {Destination(p) {monitor=true}}
            }
            Shortcuts(rt,p)
        }
        val a by rt.access.state.collectAsStateWithLifecycle()
        Surface(onClick=access,shape=RoundedCornerShape(28.dp),color=tones(Facet.ACCESS).surface,
            modifier=Modifier.fillMaxWidth().testTag("access")) {
            Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                FacetIcon(D.ic_shield,Facet.ACCESS)
                Column(Modifier.weight(1f)) { Text(s(S.compatibility),style=controlTitle); Note(if(!p.advanced || !a.granted) s(S.basic)+" · Android" else "Shizuku · UID "+(a.readerUid ?: a.uid ?: "—"))
                    Note(s(when { !p.advanced -> S.ready; !a.connected -> S.disconnected; !a.granted -> S.not_granted
                        a.results.isEmpty()->S.authorized; a.results.values.all {it.state==Availability.READY}->S.ready;else->S.partial })) }
                Glyph(D.ic_chevron_right)
            }
        }
        Fold(S.privacy,D.ic_layers,Facet.DATA,num(p.retention,s(S.days))) {
            Note(s(S.privacy_note)); Note(s(S.destination_note)); KV(S.target,p.host+":"+p.port)
            NumberPick(S.retention,p.retention,listOf(1,7,14,30,60,90,365),s(S.days)) {v->rt.change { it.copy(retention=v) }}
            Toggle(S.include_host,p.exportTarget) {v->rt.change { it.copy(exportTarget=v) }}
            Toggle(S.include_samples,p.exportSamples) {v->rt.change { it.copy(exportSamples=v) }}
            ExportActions(rt)
            TextButton({clear=true}) { Text(s(S.delete_all),color=cs.error) }
        }
        Updates(rt,p)
        Fold(S.about,D.ic_menu_book,Facet.ABOUT,"Nexus "+BuildConfig.VERSION_NAME) {
            Text("peppicry · Nexus "+BuildConfig.VERSION_NAME)
            Note(s(S.source))
            Caption(S.metrics); MetricsHelp()
            TextButton({licenses=true}) {Text(s(S.licenses))}
        }
    }
    if(monitor) MonitoringSheet(rt,p) {monitor=false}
    if(clear) Confirm(S.delete_all,{clear=false}) {rt.delete(null)}
    if(licenses) Sheet(S.licenses,D.ic_menu_book,{licenses=false}) {
        val text by produceState("") { value=withContext(Dispatchers.IO) {
            rt.app.assets.open("Apache-2.0.txt").bufferedReader().use {it.readText()}
        }}
        Text("Spectra · peppicry\nAndroidX · Kotlin · Shizuku API\nApache License 2.0")
        Note(text)
    }
}
