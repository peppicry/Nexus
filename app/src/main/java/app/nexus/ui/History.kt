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


import androidx.compose.foundation.lazy.*
import androidx.activity.compose.BackHandler
import java.util.Calendar

internal fun Record.outcome():Outcome {
    if(interrupted) return Outcome.ALERT
    if(diagnostic) {
        val states=diagnostics.map { it.issue.outcome }
        return listOf(Outcome.FAIL,Outcome.CANCEL,Outcome.ALERT,Outcome.UNAVAILABLE,Outcome.PASS)
            .firstOrNull {it in states} ?: Outcome.UNAVAILABLE
    }
    val p=preview ?: makePreview()
    return when {
        p.attempts==0->Outcome.UNAVAILABLE
        p.success==0->Outcome.FAIL
        p.interruptions>0 || p.success<p.attempts || segments.size>1->Outcome.ALERT
        else->Outcome.PASS
    }
}
@Composable internal fun Record.title()=when {fullTest->s(S.full);game->s(S.games)+" · "+method.label();else->method.label()}
@Composable internal fun Record.mainResult():String {
    if(diagnostic) return if(fullTest) {
        val counts=diagnostics.count {it.issue==Issue.OK}.toString()+"/4"
        counts+(diagnostics.lastOrNull {it.latency!=null}?.let {" · "+it.method.name+" "+ms(it.latency)} ?: "")
    } else diagnostics.firstOrNull()?.brief() ?: s(S.missing)
    val st=preview ?: makePreview()
    return st.mean?.let {ms(it)+" · "+s(S.average)} ?: st.last?.let {s(it.label)} ?: s(S.insufficient)
}
private fun startDay(t:Long,shift:Int=0)=Calendar.getInstance().run {
    timeInMillis=t;add(Calendar.DATE,shift);set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0)
    set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0);timeInMillis
}
@Composable private fun HistoryCard(r:Record,selecting:Boolean,checked:Boolean,select:()->Unit,view:()->Unit) {
    val t=r.method.category.tones()
    val scheme=MaterialTheme.motionScheme
    val fill by animateColorAsState(if(checked) cs.primaryContainer else cs.surfaceContainer,scheme.fastEffectsSpec())
    val feedback=pulse()
    val title=r.title()
    val status=r.outcome()
    val press=remember { MutableInteractionSource() }
    val preview=r.preview
    val accent=legible(t.accent,fill)
    val canPlot=preview!=null && preview.samples.count {it.ms!=null}>=3
    val scaled=LocalDensity.current.fontScale>1.18f || windowDp.width.value<350
    val selection=if(selecting) Modifier.semantics { selected=checked } else Modifier
    Column(Modifier.fillMaxWidth().testTag("record").then(selection).pressMotion(press)
        .clip(RoundedCornerShape(20.dp)).background(fill)
        .combinedClickable(interactionSource=press,indication=LocalIndication.current,
            onLongClickLabel=s(S.select),onLongClick={feedback();select()},onClick={feedback();if(selecting)select() else view()})
        .padding(horizontal=15.dp,vertical=13.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            AnimatedContent(selecting,transitionSpec={fadeIn(scheme.fastEffectsSpec()) togetherWith fadeOut(scheme.fastEffectsSpec())}) {
                if(it) Box(Modifier.size(38.dp),contentAlignment=Alignment.Center){Checkbox(checked,null)}
                else ProtocolIcon(r.method,if(r.fullTest)D.ic_science else if(r.game) D.ic_games else r.method.icon)
            }
            Column(Modifier.weight(1f)) {
                Text(title,style=controlTitle,color=accent)
                if(r.method!=Protocol.LOCAL || r.fullTest) Note(r.host+if(r.method==Protocol.DNS) "" else ":"+r.port)
            }
            if(!scaled) Text(clock(r.date),style=detailStyle.copy(fontFeatureSettings="tnum"),color=cs.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(r.mainResult(),style=MaterialTheme.typography.titleLarge.copy(fontFeatureSettings="tnum",fontSize=20.sp,lineHeight=25.sp))
                if(r.segments.size>1) Note(s(S.switched)+" · "+(r.segments.size-1))
            }
            if(canPlot && !scaled) Box(Modifier.width(82.dp)) {
                Spark(preview.samples,Metric.LATENCY,Metric.LATENCY.paint(fill),35.dp)
            }
        }
        if(canPlot && scaled) Spark(preview.samples,Metric.LATENCY,Metric.LATENCY.paint(fill),32.dp)
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp),
            verticalArrangement=Arrangement.spacedBy(4.dp),itemVerticalAlignment=Alignment.CenterVertically) {
            val badge=if(r.interrupted)s(S.interrupted) else s(status.label)
            val fraction=if(preview!=null && preview.attempts>0) "  "+preview.success+"/"+preview.attempts else ""
            status.Badge(badge+fraction,fill)
            if(scaled) Note(clock(r.date))
            Note(r.links.names()+"  ·  "+shortTime(r.duration))
        }
    }
}

@Composable private fun SearchBox(query:String,modifier:Modifier,change:(String)->Unit) {
    val hint=s(S.search)
    val placeholder=if(windowDp.width<360.dp || LocalDensity.current.fontScale>1.05f)s(S.search_short) else hint
    val focus=LocalFocusManager.current
    Row(modifier.clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainer).heightIn(min=50.dp)
        .padding(start=14.dp,end=4.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Glyph(D.ic_search,Modifier.size(20.dp),tint=cs.primary)
        androidx.compose.foundation.text.BasicTextField(query,change,
            Modifier.weight(1f).heightIn(min=48.dp).testTag("historySearch").semantics {contentDescription=hint},
            singleLine=true,textStyle=MaterialTheme.typography.bodyMedium.copy(color=cs.onSurface),
            cursorBrush=SolidColor(cs.primary),
            keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(imeAction=androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions=androidx.compose.foundation.text.KeyboardActions(onSearch={focus.clearFocus()}),
            decorationBox={field->Box(contentAlignment=Alignment.CenterStart) {
                if(query.isEmpty()) Text(placeholder,style=detailStyle,color=cs.onSurfaceVariant)
                field()
            }})
        if(query.isNotEmpty()) Action(D.ic_close,S.clear_search){change("");focus.clearFocus()}
    }
}

@Composable internal fun HistoryPage(rt:Runtime,p:Options,requested:Long?,consume:()->Unit,repeat:(Record)->Unit) {
    val items by rt.records.collectAsStateWithLifecycle()
    var query by rememberSaveable {mutableStateOf("")}
    var protocol by rememberSaveable {mutableStateOf<Protocol?>(null)}
    var link by rememberSaveable {mutableIntStateOf(0)}
    var period by rememberSaveable {mutableIntStateOf(0)}
    var result by rememberSaveable {mutableIntStateOf(0)}
    var order by rememberSaveable {mutableIntStateOf(0)}
    val periods=listOf(0,1,7,30,90)
    var selected by rememberSaveable {mutableStateOf(longArrayOf())}
    var selecting by rememberSaveable {mutableStateOf(false)}
    val ids=selected.toSet().intersect(items.map {it.id}.toSet())
    var view by rememberSaveable {mutableStateOf(longArrayOf())}
    var remove by rememberSaveable {mutableStateOf(longArrayOf())}
    var filters by rememberSaveable {mutableStateOf(false)}
    var actions by rememberSaveable {mutableStateOf(false)}
    val active=listOf(link,period,result,order).count {it!=0}
    fun reset(){protocol=null;period=0;order=0;link=0;result=0;query=""}
    val now=System.currentTimeMillis()
    val filtered=items.filter { item->
        val title=if(query.isBlank()) "" else item.links.names()+" "+item.title()+" "+date(item.date)+" "+item.host+
            " "+item.diagnostics.map {it.method.label()}.joinToString()
        (period==0 || now-item.date<=periods[period]*86400000L) &&
            (link==0 || Link.entries[link-1] in item.links) &&
            (result==0 || item.outcome()==Outcome.entries[result-1]) &&
            (protocol==null || if(item.diagnostic) item.diagnostics.any {it.method==protocol} else item.method==protocol) &&
            title.contains(query.trim(),ignoreCase=true)
    }.let {rows->when(order){1->rows.sortedBy {it.date};2->rows.sortedByDescending {it.duration};else->rows.sortedByDescending {it.date}}}
    fun cancel(){selecting=false;selected=longArrayOf()}
    BackHandler(selecting && view.isEmpty()){cancel()}
    val list=rememberLazyListState()
    LaunchedEffect(requested) {requested?.let {view=longArrayOf(it);consume()}}
    val tap=pulse()
    val scheme=MaterialTheme.motionScheme
    Column(Modifier.fillMaxSize()) {
        AnimatedVisibility(selecting,enter=expandVertically(scheme.fastSpatialSpec()),exit=shrinkVertically(scheme.fastSpatialSpec())) {
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp)
                .background(cs.primaryContainer,RoundedCornerShape(26.dp)).padding(horizontal=4.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Action(D.ic_close,S.cancel){cancel()}
                Text(num(ids.size),style=controlTitle,color=cs.onPrimaryContainer)
                Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                    if(ids.size==2) Button({tap();view=ids.toLongArray()},Modifier.testTag("compare"),
                        contentPadding=PaddingValues(horizontal=10.dp,vertical=8.dp)) {
                        if(windowDp.width>=360.dp && LocalDensity.current.fontScale<=1.08f) {
                            Glyph(D.ic_compare,Modifier.size(18.dp));Spacer(Modifier.width(6.dp))
                        }
                        Text(s(S.compare),textAlign=TextAlign.Center)
                    } else TextButton({tap();selected=filtered.map {it.id}.toLongArray()}) {Text(s(S.select_all))}
                }
                if(ids.size==2) Action(D.ic_select,S.select_all){selected=filtered.map {it.id}.toLongArray()}
                if(ids.isNotEmpty()) Action(D.ic_tune,S.selection){actions=true}
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,contentPadding=PaddingValues(start=16.dp,end=16.dp,top=6.dp,bottom=24.dp),
            verticalArrangement=Arrangement.spacedBy(9.dp)) {
            item("filter"){
                Column {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        SearchBox(query,Modifier.weight(1f)){query=it}
                        Box {
                            IconButton({tap();filters=true},Modifier.testTag("filters")) {
                                Glyph(D.ic_tune,Modifier.size(23.dp),s(S.show_filters),cs.primary)
                            }
                            if(active>0) Badge(Modifier.align(Alignment.TopEnd)){Text(num(active))}
                        }
                        if(!selecting && items.isNotEmpty()) IconButton({tap();selecting=true},Modifier.testTag("select")){
                            Glyph(D.ic_select,Modifier.size(23.dp),s(S.select))
                        }
                    }
                    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        Protocol.entries.forEach {m->
                            val c=m.category.tones()
                            Choice(m.label(),protocol==m,{protocol=if(protocol==m)null else m},c.accent,c.surface,true)
                        }
                    }
                    if(selecting && ids.size!=2) Note(s(S.choose_two_more))
                    if(active>0 || query.isNotBlank() || protocol!=null) Row(verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)){Note("${filtered.size} / ${items.size}")}
                        TextButton({reset()}) {Text(s(S.clear_filters))}
                    }
                }
            }
            if(filtered.isEmpty()) item("empty") {
                Column(Modifier.fillMaxWidth().padding(28.dp),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(15.dp)) {
                    FacetIcon(if(items.isEmpty()) D.ic_clock else D.ic_search,Facet.GENERAL)
                    if(items.isEmpty()) Text(s(S.empty_title),style=MaterialTheme.typography.titleLarge)
                    Text(if(items.isEmpty()) s(S.empty) else s(S.no_matches),textAlign=TextAlign.Center)
                }
            }
            val groups=if(order==2) mapOf(-1L to filtered) else filtered.groupBy {startDay(it.date)}
            groups.forEach { (day,group)->
                if(day!=-1L) item("day"+day){
                    Text(when(day){startDay(now)->s(S.today);startDay(now,-1)->s(S.yesterday)
                        else->DateFormat.getDateInstance(DateFormat.LONG).format(java.util.Date(day))},
                        Modifier.semantics {heading()},style=controlTitle,color=cs.primary)
                }
                items(group,key={it.id}) { r->
                    HistoryCard(r,selecting,r.id in ids,{selecting=true;selected=ids.toggle(r.id).toLongArray()},{view=longArrayOf(r.id)})
                }
            }
        }
    }
    if(filters) Sheet(S.filters,D.ic_tune,{filters=false}) {
        Pick(S.last_period,periods.map { if(it==0) s(S.all) else num(it,s(S.days)) },period){period=it}
        Pick(S.connection,listOf(s(S.all))+Link.entries.map { it.label() },link){link=it}
        Pick(S.result,listOf(s(S.all))+Outcome.entries.map {s(it.label)},result){result=it}
        Pick(S.sort,listOf(s(S.by_date),s(S.old_first),s(S.long_first)),order){order=it}
        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,itemVerticalAlignment=Alignment.CenterVertically) {
            TextButton({reset()}){Text(s(S.clear_filters))}
            Button({filters=false}) {Text(s(S.view_results)+" · "+filtered.size)}
        }
    }
    if(actions && ids.isNotEmpty()) Sheet(S.selection,D.ic_select,{actions=false}) {
        ExportActions(rt,ids)
        SplitLine()
        TextButton({actions=false;remove=ids.toLongArray()}) {
            Glyph(D.ic_delete,Modifier.size(20.dp),tint=cs.error)
            Spacer(Modifier.width(8.dp))
            Text(s(S.delete_selected),color=cs.error)
        }
    }
    if(view.isNotEmpty()) {
        val headers=view.toList().mapNotNull { id->items.find {it.id==id} }
        Sheet(if(view.size==1) S.report else S.compare,D.ic_clock,{view=longArrayOf()}) {
            val full by produceState<List<Record>?>(null,headers) { value=headers.mapNotNull {rt.detail(it)} }
            when(val records=full) {
                null -> if(p.motion) CircularProgressIndicator() else Note(s(S.first_samples))
                else -> if(records.size!=view.size) Note(s(S.io_error))
                    else if(records.size==2) Comparison(records[0],records[1])
                    else {
                        val r=records.first()
                        Report(rt,p,r,{view=longArrayOf();repeat(r)},
                            {view=longArrayOf();selecting=true;selected=longArrayOf(r.id)},
                            {remove=longArrayOf(r.id)})
                    }
            }
        }
    }
    if(remove.isNotEmpty()) {
        val deleting=remove.toSet()
        Confirm(S.delete_selected,{remove=longArrayOf()}) {
            view=longArrayOf(); cancel();rt.delete(deleting)
        }
    }
}
