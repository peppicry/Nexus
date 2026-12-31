package app.nexus.surface

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.*
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import androidx.core.graphics.ColorUtils
import app.nexus.*
import app.nexus.Runtime
import app.nexus.core.*
import app.nexus.net.optional
import app.nexus.session.*
import app.nexus.ui.label
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import app.nexus.R.string as S

/** One bounded, non-focusable window. The same session supplies notifications and the activity. */
class Floating(private val rt:Runtime,scope:CoroutineScope) {
    private val app=rt.app
    private val wm=app.getSystemService(WindowManager::class.java)
    private var window:LinearLayout?=null
    private var label:TextView?=null
    private var plot:ImageView?=null
    private var options:Overlay?=null
    private var collapsed=false
    private var dragging=false
    private var controls=false
    private var last=-1L
    private var metrics=0
    private fun dp(value:Int)=(value*app.resources.displayMetrics.density).toInt()
    private fun hide() {
        window?.let {optional {wm?.removeViewImmediate(it)}}
        window=null;plot=null;label=null;options=null;dragging=false;last=-1
    }
    init {
        scope.launch {
            combine(rt.monitor.state,rt.config.map {it.overlay}.distinctUntilChanged()) {l,o->l to o}
                .collect { (l,o)->
                    if(!o.enabled || l.mode!=Mode.RUNNING) {
                        if(window!=null) hide()
                        collapsed=false;controls=false
                    } else if(optional { Settings.canDrawOverlays(app) }!=true) {
                        hide();disable()
                    } else {
                        val density=app.resources.displayMetrics
                        val now=density.widthPixels*31+density.heightPixels
                        if(o!=options || metrics!=now || last<0 || l.elapsed-last>=o.period*1000L) {
                            metrics=now
                            if(optional { render(l,o);true }!=true) {
                                hide();disable()
                            }
                        }
                    }
                }
        }
    }
    private fun disable(){
        rt.message.value=S.overlay_error
        rt.change {it.copy(overlay=it.overlay.copy(enabled=false))}
    }
    private fun render(l:Live,o:Overlay) {
        if(o!=options || window==null) {
            hide()
            build(o)
        }
        val n=rt.network.state.value.status
        val list=o.metrics.sortedBy {it.ordinal}.filter {it!=Metric.PLOT}
        val active=if(collapsed)list.take(1) else list
        val text=active.joinToString(if(o.vertical)"\n" else "   "){m->
            val tag=when {
                o.style==Style.DETAIL || (o.style==Style.COMPACT && (m==Metric.LATENCY || m==Metric.JITTER))->app.getString(m.label)+" "
                m==Metric.DOWNLOAD->"↓ "
                m==Metric.UPLOAD->"↑ "
                m==Metric.JITTER->"J "
                m==Metric.FAILURE->"× "
                m==Metric.LATENCY->"L "
                else->""
            }
            tag+app.reading(m,l,n)
        }
        label?.text=if(text.isBlank()) "Nexus" else text
        label?.contentDescription=active.joinToString(", ") {app.getString(it.label)+" "+app.reading(it,l,n)}
        plot?.let {v->
            val image=graph(l.points,(label?.currentTextColor ?: Color.WHITE))
            v.setImageBitmap(image)
            v.visibility=if(image==null)View.GONE else View.VISIBLE
        }
        last=l.elapsed
    }

    @SuppressLint("ClickableViewAccessibility","NewApi","RtlHardcoded")
    private fun build(o:Overlay) {
        checkNotNull(wm)
        val dm=app.resources.displayMetrics
        val maxW=(dm.widthPixels*.91).toInt()
        val maxH=(dm.heightPixels*.80).toInt()
        val root=LinearLayout(app).apply {
            orientation=LinearLayout.VERTICAL
            val pad=dp(if(o.style==Style.MINIMAL)3 else 7)
            setPadding(pad,pad,pad,pad)
            background=GradientDrawable().apply {
                setColor(ColorUtils.setAlphaComponent(o.bg or Color.BLACK,o.opacity*255/100))
                cornerRadius=dp(o.radius).toFloat()
                setStroke(dp(1),0x445DDCFF)
            }
        }
        val bg=o.bg or Color.BLACK
        val fg=(o.fg or Color.BLACK).takeIf {ColorUtils.calculateContrast(it,bg)>=4.5}
            ?: if(ColorUtils.calculateLuminance(bg)>.179) Color.BLACK else Color.WHITE
        val params=WindowManager.LayoutParams(WRAP_CONTENT,WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT).apply {gravity=Gravity.TOP or Gravity.LEFT}
        fun move(x:Int,y:Int) {
            params.x=x.coerceIn(0,(dm.widthPixels-root.width).coerceAtLeast(0))
            params.y=y.coerceIn(0,(dm.heightPixels-root.height).coerceAtLeast(0))
            if(root.isAttachedToWindow) optional {wm.updateViewLayout(root,params)}
        }
        fun refresh() {hide();if(optional {render(rt.monitor.state.value,o);true}!=true) disable()}
        val bar=LinearLayout(app).apply {gravity=Gravity.CENTER_VERTICAL}
        val text=TextView(app).apply {
            setTextColor(fg)
            textSize=o.font*o.size/100f
            maxWidth=minOf(maxW-dp(76),dp((when(o.style){Style.MINIMAL->158;Style.COMPACT->220;Style.DETAIL->275})*o.size/100))
            maxHeight=maxH-dp(128)
            setPadding(dp(6),dp(3),dp(6),dp(3))
            setOnClickListener {controls=!controls;refresh()}
        }
        label=text
        var px=0;var py=0;var downX=0f;var downY=0f
        val slop=ViewConfiguration.get(app).scaledTouchSlop
        if(!o.lock) text.setOnTouchListener {v,event->
            when(event.actionMasked) {
                MotionEvent.ACTION_DOWN->{px=params.x;py=params.y;downX=event.rawX;downY=event.rawY;dragging=false}
                MotionEvent.ACTION_MOVE->{
                    val dx=(event.rawX-downX).toInt();val dy=(event.rawY-downY).toInt()
                    if(kotlin.math.abs(dx)+kotlin.math.abs(dy)>slop)dragging=true
                    if(dragging)move(px+dx,py+dy)
                }
                MotionEvent.ACTION_UP->{
                    if(!dragging) v.performClick()
                    else {
                        val x=params.x*100/(dm.widthPixels-root.width).coerceAtLeast(1)
                        val y=params.y*100/(dm.heightPixels-root.height).coerceAtLeast(1)
                        rt.change {it.copy(overlay=it.overlay.copy(x=x.coerceIn(0,100),y=y.coerceIn(0,100)))}
                    }
                    dragging=false
                }
                MotionEvent.ACTION_CANCEL->dragging=false
            }
            true
        }
        fun LinearLayout.button(icon:Int,description:Int,action:()->Unit) {
            addView(ImageButton(app).apply {
                contentDescription=app.getString(description)
                setImageResource(icon);setColorFilter(fg);setBackgroundColor(Color.TRANSPARENT)
                setPadding(dp(8),dp(8),dp(8),dp(8))
                setOnClickListener {action()}
            },dp(48),dp(48))
        }
        bar.addView(text)
        bar.button(if(controls) R.drawable.ic_close else R.drawable.ic_expand_more,if(controls) S.close else S.more) {
            controls=!controls;refresh()
        }
        root.addView(bar)
        if(!collapsed && Metric.PLOT in o.metrics) {
            val img=ImageView(app).apply {scaleType=ImageView.ScaleType.FIT_XY;contentDescription=app.getString(S.include_plot)}
            plot=img
            root.addView(img,ViewGroup.LayoutParams.MATCH_PARENT,dp(if(o.style==Style.MINIMAL)18 else 30))
        }
        if(controls) {
            val actions=LinearLayout(app)
            actions.button(R.drawable.ic_fullscreen,if(collapsed)S.enlarge else S.collapse){collapsed=!collapsed;controls=false;refresh()}
            actions.button(R.drawable.ic_flag,S.mark){
                if(rt.monitor.state.value.events.size<1000) {rt.monitor.mark();Toast.makeText(app,S.marked,Toast.LENGTH_SHORT).show()}
                else Toast.makeText(app,S.save_limit,Toast.LENGTH_SHORT).show()
            }
            actions.button(R.drawable.ic_close,S.hide){rt.change {it.copy(overlay=it.overlay.copy(enabled=false))}}
            actions.button(R.drawable.ic_stop,S.stop){rt.monitor.stop()}
            root.addView(actions)
        }
        params.x=(dm.widthPixels*.4f*o.x/100).toInt()
        params.y=(dm.heightPixels*.5f*o.y/100).toInt()
        root.addOnLayoutChangeListener {_,_,_,_,_,_,_,_,_->
            if(!dragging) {
                val x=(dm.widthPixels-root.width).coerceAtLeast(0)*o.x/100
                val y=(dm.heightPixels-root.height).coerceAtLeast(0)*o.y/100
                if(x!=params.x || y!=params.y) move(x,y)
            }
        }
        wm.addView(root,params)
        window=root;options=o
    }
}
