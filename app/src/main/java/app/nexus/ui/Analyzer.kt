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


import android.Manifest
import android.net.wifi.WifiManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.nexus.net.*
import kotlinx.coroutines.*

@Composable internal fun Analyzer(rt:Runtime,close:()->Unit) {
    var rows by remember { mutableStateOf<List<AccessPoint>?>(null) }
    var busy by remember {mutableStateOf(false)}
    var attempted by remember {mutableStateOf(false)}
    var denied by remember {mutableStateOf(false)}
    var selected by rememberSaveable {mutableIntStateOf(0)}
    var strongest by rememberSaveable {mutableStateOf(true)}
    val scope=rememberCoroutineScope()
    val n by rt.network.state.collectAsStateWithLifecycle()
    val fine=Manifest.permission.ACCESS_FINE_LOCATION
    fun load() {
        busy=true;denied=false
        scope.launch {
            rows=withContext(Dispatchers.IO){survey(rt.app.getSystemService(WifiManager::class.java))}
            attempted=true;busy=false;rt.network.refresh()
        }
    }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){
        denied=it[fine]!=true
        if(!denied) load()
    }
    LaunchedEffect(Unit) {if(rt.network.granted(fine)) load()}
    Sheet(S.wifi_analyzer,D.ic_wifi,close) {
        n.status.radio?.let {w ->
            Panel(color=Category.CONNECTION.tones().surface) {
                CaptionRow(S.network){Glyph(D.ic_wifi,Modifier.size(24.dp),tint=cs.primary)}
                KV(w.friendly() ?: s(S.wifi),num(w.rssi,"dBm"))
                KV(S.frequency,num(w.mhz,"MHz"));KV(S.channel,num(w.mhz?.let(::channel)))
                KV(S.width,w.width?.plus(" MHz"));KV(S.standard,w.standard)
            }
        }
        Note(s(S.scan_note));Note(s(S.private_view))
        if(denied) Outcome.ALERT.Badge(s(S.denied))
        Primary(if(rt.network.granted(fine)) S.refresh else S.permissions,D.ic_refresh,enabled=!busy) {
            if(rt.network.granted(fine)) load()
            else request.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,fine))
        }
        val points=rows.orEmpty()
        if(busy && LocalOptions.current.motion) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(attempted && points.isEmpty() && !busy && !denied)
            Note(s(if(rows==null) S.read_error else S.no_wifi))
        if(points.isNotEmpty()) {
            val bands=listOf(2.4,5.0,6.0,60.0)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                (listOf(s(S.all))+bands.map {num(it,"GHz")}).forEachIndexed {i,v->
                    Choice(v,selected==i,{selected=i},check=true)
                }
            }
            val shown=points.filter {selected==0 || it.radio.mhz?.let(::band)==bands[selected-1]}
            KV(S.detected,num(shown.size))
            for(f in bands) {
                val counts=shown.filter {it.radio.mhz?.let(::band)==f}.mapNotNull {it.radio.mhz?.let(::channel)}
                    .groupingBy {it}.eachCount().toSortedMap()
                if(counts.isEmpty()) continue
                CaptionRow(S.channel){Text(num(f,"GHz"),style=controlTitle,color=cs.primary)}
                val peak=counts.values.max()
                Row(Modifier.horizontalScroll(rememberScrollState()).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),
                    verticalAlignment=Alignment.Bottom) {
                    counts.forEach { (ch,count)->
                        Column(Modifier.widthIn(min=36.dp).semantics(mergeDescendants=true){},horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(num(count),style=controlTitle)
                            Box(Modifier.width(24.dp).height((82f*count/peak).dp)
                                .background(Category.DNS.tones().accent,RoundedCornerShape(8.dp)))
                            Note("#"+ch)
                        }
                    }
                }
            }
            Toggle(S.by_signal,strongest){strongest=it}
            val sorted=if(strongest) shown.sortedByDescending {it.radio.rssi} else shown.sortedBy {it.radio.mhz}
            var max by remember(selected) {mutableIntStateOf(16)}
            sorted.take(max).forEach { ap->
                val w=ap.radio
                Panel {
                    Text(ap.name ?: s(S.unknown_host),style=controlTitle,color=cs.primary)
                    Text(listOfNotNull(num(w.rssi,"dBm"),w.mhz?.let{num(it,"MHz")},w.mhz?.let(::band)?.let{num(it,"GHz")},w.friendly()).joinToString(" · "),style=detailStyle)
                    SplitLine()
                    KV(S.channel,num(w.mhz?.let(::channel)));KV(S.width,w.width?.plus(" MHz"))
                    KV(S.security,ap.security);KV(S.standard,w.standard)
                    KV(S.age,ap.at.takeIf {it>=0}?.let {num(it/1000,"s")})
                    val known=points.filter {it!==ap}.map {ap.overlaps(it)}
                    KV(S.overlap,when {
                        ap.width==null || ap.centers.isEmpty()->null
                        else->num(known.count {it==true})+if(null in known) " · "+s(S.partial) else ""
                    })
                }
            }
            if(sorted.size>max) OutlinedButton({max+=16}){Text(s(S.more))}
        }
    }
}
