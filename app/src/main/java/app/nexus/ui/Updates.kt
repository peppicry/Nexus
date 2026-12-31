@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package app.nexus.ui

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.nexus.BuildConfig
import app.nexus.Runtime
import app.nexus.core.Options
import app.nexus.net.*
import app.nexus.R.drawable as D
import app.nexus.R.string as S
import kotlinx.coroutines.launch

@Composable internal fun Updates(rt:Runtime, p:Options) {
    var result by remember { mutableStateOf<ReleaseResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    val ctx=LocalContext.current
    val scheme=MaterialTheme.motionScheme
    val feedback=pulse()
    val installed=BuildConfig.VERSION_NAME
    val reveal=remember {BringIntoViewRequester()}
    Surface(color=cs.surfaceContainer,shape=RoundedCornerShape(22.dp),modifier=Modifier.bringIntoViewRequester(reveal)) {
        Column {
            Surface(onClick={
                if(!busy) {
                    busy=true
                    result=null
                    feedback()
                    scope.launch {
                        try { result=checkRelease(rt.network,p.mobile,installed) }
                        finally { busy=false }
                    }
                }
            },color=cs.surfaceContainer,enabled=!busy,modifier=Modifier.fillMaxWidth().testTag("update")) {
                Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    FacetIcon(D.ic_download,Facet.UPDATES,!busy)
                    Column(Modifier.weight(1f)) {
                        Text(s(if(busy) S.update_checking else S.update_check),style=controlTitle)
                        Note("Nexus $installed  ·  GitHub")
                    }
                    if(busy && p.motion) LoadingIndicator(Modifier.size(28.dp))
                    else Glyph(D.ic_refresh,tint=cs.primary)
                }
            }
            AnimatedVisibility(result!=null,enter=expandVertically(scheme.fastSpatialSpec()),exit=shrinkVertically(scheme.fastSpatialSpec())) {
                val visible=transition.currentState==EnterExitState.Visible
                LaunchedEffect(visible,result) {
                    if(visible && result!=null) reveal.bringIntoView()
                }
                result?.let { r->
                    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp).padding(bottom=12.dp)
                        .testTag("updateResult").semantics {liveRegion=LiveRegionMode.Polite},
                        verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        SplitLine()
                        val text=r.blocked?.label ?: when(r.state) {
                            ReleaseState.CURRENT->S.update_current
                            ReleaseState.NEWER->S.update_new
                            ReleaseState.AHEAD->S.update_ahead
                            ReleaseState.UNPUBLISHED->S.update_unpublished
                            ReleaseState.UNKNOWN->S.update_unknown
                            ReleaseState.BUSY->S.update_busy
                            ReleaseState.ERROR->S.update_error
                        }
                        val outcome=when(r.state){
                            ReleaseState.CURRENT,ReleaseState.NEWER->Outcome.PASS
                            ReleaseState.BUSY,ReleaseState.ERROR->Outcome.ALERT
                            else->Outcome.UNAVAILABLE
                        }
                        outcome.Badge(s(text)+if(r.state==ReleaseState.NEWER)"  "+r.version else "")
                        if(r.state==ReleaseState.NEWER || r.state==ReleaseState.UNKNOWN) {
                            FilledTonalButton({
                                val url=if(r.version==null) RELEASES else "$RELEASES/latest"
                                runCatching {ctx.startActivity(Intent(Intent.ACTION_VIEW,url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))}
                                    .onFailure {rt.message.value=S.no_browser}
                            },Modifier.testTag("viewRelease")) {Text(s(S.update_view))}
                        }
                    }
                }
            }
        }
    }
}
