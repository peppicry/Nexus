package app.nexus.surface

import android.app.*
import android.appwidget.*
import android.content.*
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.os.Bundle
import android.view.View
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import app.nexus.*
import app.nexus.Runtime
import app.nexus.core.*
import app.nexus.net.optional
import app.nexus.session.*
import app.nexus.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import app.nexus.R.string as S

internal fun graph(points:List<Point>,tint:Int):Bitmap? {
    val rows=series(points.takeLast(250),Metric.LATENCY).takeLast(40)
    val peak=rows.mapNotNull {it.value}.maxOrNull()?.coerceAtLeast(.0001) ?: return null
    val span=(rows.last().at-rows.first().at).coerceAtLeast(1)
    val image=createBitmap(420,72,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(image)
    val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=tint;strokeWidth=4f;strokeCap=Paint.Cap.ROUND}
    var prev:PointF?=null
    var seg=-1
    rows.forEach {r->
        if(r.segment!=seg || r.value==null) prev=null
        seg=r.segment
        r.value?.let {
            val x=5f+410f*(r.at-rows.first().at)/span
            val y=66f-60f*(it/peak).toFloat()
            prev?.let {p->canvas.drawLine(p.x,p.y,x,y,pen)}
            canvas.drawCircle(x,y,3f,pen);prev=PointF(x,y)
        }
    }
    return image
}
internal fun Context.linkText(n:Status)=n.links.joinToString("+") {
    when(it) {
        Link.WIFI->getString(S.wifi);Link.CELL->getString(S.cell);Link.VPN->"VPN";Link.ETHERNET->"Ethernet"
        Link.OTHER->getString(S.other);Link.OFFLINE->getString(S.offline)
    }
}
internal fun Context.reading(metric:Metric,l:Live,n:Status)=if(metric==Metric.LINK)linkText(n) else metricText(metric,l,n)

class NexusWidget:AppWidgetProvider() {
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray) {
        val token=goAsync()
        val rt=(context.applicationContext as Nexus).runtime
        rt.widgets.layoutChanged {token.finish()}
    }
    override fun onAppWidgetOptionsChanged(ctx:Context,m:AppWidgetManager,id:Int,b:Bundle)=onUpdate(ctx,m,intArrayOf(id))
    override fun onDisabled(ctx:Context) { (ctx.applicationContext as Nexus).runtime.widgets.layoutChanged {} }
}

class WidgetFeed(private val rt:Runtime,private val scope:CoroutineScope) {
    private val ctx=rt.app
    private val manager=AppWidgetManager.getInstance(ctx)
    private var ids=intArrayOf()
    private val refresh=MutableStateFlow(0)
    init {
        layoutChanged {}
        scope.launch {
            combine(rt.monitor.state,rt.config.map {it.widget},rt.records,refresh) { l,w,records,rev->
                Snapshot(l,w,records.firstOrNull { !it.diagnostic },rev)
            }.distinctUntilChangedBy {listOf(it.live.mode,it.live.elapsed/(it.options.period*1000L),it.options,it.revision,it.latest?.id)}
            .collectLatest {s->
                if(ids.isNotEmpty()) withContext(Dispatchers.IO){optional {draw(s)}}
            }
        }
    }
    private data class Snapshot(val live:Live,val options:Widget,val latest:Record?,val revision:Int)
    fun layoutChanged(done:()->Unit) {
        scope.launch {
            try {
                ids=withContext(Dispatchers.IO){optional {manager.getAppWidgetIds(ComponentName(ctx,NexusWidget::class.java))} ?: intArrayOf()}
                refresh.value++
            } finally {done()}
        }
    }
    private suspend fun draw(s:Snapshot) {
        val w=s.options
        val idle=s.live.mode==Mode.IDLE
        val old=if(idle) s.latest?.let {rt.detail(it)} else null
        val latest=old?.points?.lastOrNull()
        val n=if(idle) rt.network.snapshot() else rt.network.state.value.status.let { app.nexus.net.Connection(status=it) }
        val l=if(old==null) s.live else Live(points=old.points,stats=old.points.summary(),
            elapsed=old.duration,traffic=old.points.lastOrNull {it.traffic!=null}?.traffic)
        val time=if(old!=null)old.date+old.duration else System.currentTimeMillis()
        for(id in ids) {
            val opts=manager.getAppWidgetOptions(id)
            val h=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val width=opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            manager.updateAppWidget(id,views(w,l,n.status,time,width,h,latest,old!=null))
        }
    }

    internal fun views(w:Widget,l:Live,net:Status,time:Long,width:Int,h:Int,latest:Point?,previous:Boolean):RemoteViews {
        val idle=l.mode==Mode.IDLE
        val bg=w.color or Color.BLACK
        val ink=if(ColorUtils.calculateLuminance(bg)>.179) Color.BLACK else Color.WHITE
        val accent=if(ink==Color.WHITE) Color.rgb(107,220,255) else Color.rgb(20,54,103)
        val expanded=h>=240 && width>=200
        val compact=h<130 || width<210
        val view=RemoteViews(ctx.packageName,R.layout.network_widget)
        view.setInt(R.id.shell,"setBackgroundColor",bg)
        view.setTextColor(R.id.title,ink);view.setTextColor(R.id.metrics,ink);view.setTextColor(R.id.time,ink)
        val state=when {net.offline->S.offline; net.captive==true->S.portal;net.validated==true->S.online
            net.validated==false->S.unvalidated;else->S.unclear}
        val title=if(Metric.LINK in w.metrics) ctx.linkText(net)+" · "+ctx.getString(state) else "Nexus"
        view.setTextViewText(R.id.title,title)
        val metrics=w.metrics.filter {it!=Metric.LINK && it!=Metric.PLOT}.sortedBy {it.ordinal}
        fun line(it:Metric):String {
            val value=when {
                it==Metric.SIGNAL && previous -> num(latest?.signal,"dBm")
                it==Metric.LATENCY && previous -> ms(l.points.lastOrNull {row->row.issue==Issue.OK}?.ms)
                else -> ctx.reading(it,l,net)
            }
            return ctx.getString(it.label)+"  "+value
        }
        val extra=metrics.drop(1)
        val large=expanded && h>=285
        view.setTextColor(R.id.left,ink)
        view.setTextColor(R.id.right,ink)
        view.setTextColor(R.id.title,if(ColorUtils.calculateContrast(accent,bg)>=4.5) accent else ink)
        view.setTextViewTextSize(R.id.metrics,TypedValue.COMPLEX_UNIT_SP,if(large)24f else if(compact)15f else 17f)
        view.setViewVisibility(R.id.metrics,if(metrics.isEmpty())View.GONE else View.VISIBLE)
        view.setTextViewText(R.id.metrics,metrics.firstOrNull()?.let(::line).orEmpty())
        view.setViewVisibility(R.id.secondary,if(compact || extra.isEmpty())View.GONE else View.VISIBLE)
        listOf(R.id.left,R.id.right).forEachIndexed { column,id->
            view.setTextViewTextSize(id,TypedValue.COMPLEX_UNIT_SP,if(large)14f else 12f)
            view.setTextViewText(id,extra.filterIndexed {index,_->index%2==column}
                .joinToString(if(large)"\n\n" else "\n",transform=::line))
        }
        view.setTextViewText(R.id.time,(if(l.mode==Mode.PAUSED)ctx.getString(S.paused)+" · " else "")+date(time))
        val image=if(expanded && Metric.PLOT in w.metrics) graph(l.points,accent) else null
        view.setViewVisibility(R.id.spark,if(image==null)View.GONE else View.VISIBLE)
        image?.let {view.setImageViewBitmap(R.id.spark,it)}
        view.setViewVisibility(R.id.control,if(expanded)View.VISIBLE else View.GONE)
        view.setTextViewText(R.id.control,ctx.getString(if(idle)S.start else S.stop))
        view.setOnClickPendingIntent(R.id.control,ctx.command(if(idle)START else STOP))
        view.setOnClickPendingIntent(R.id.shell,PendingIntent.getActivity(ctx,2,Intent(ctx,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE))
        return view
    }
}
