package app.nexus.session

import android.os.SystemClock
import app.nexus.core.*
import app.nexus.net.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*


enum class Mode { IDLE, RUNNING, PAUSED }
data class Live(
    val mode: Mode = Mode.IDLE, val config: Options? = null, val elapsed: Long = 0,
    val segment: Int = 0, val points: List<Point> = emptyList(),
    val stats: Stats = Accumulator().stats(), val traffic: Traffic? = null,
    val probing: Boolean = false, val attempts: Int = 0, val game:Boolean=false,
    val events:List<Mark> = emptyList(), val rx:Long?=null, val tx:Long?=null
)
private fun now() = SystemClock.elapsedRealtime()

/** State mutations are serialized on Main. Network work suspends and never mutates a completed run. */
class Monitor(private val scope: CoroutineScope, private val source: NetworkSource,
              private val probes: Probes, private val save: (Record)->Unit,
              private val foreground: (Boolean)->Boolean,
              private val checkpoint:(Record?)->Unit = {}, private val notify:(AlarmRule,Alerts)->Unit = {_,_->}) {
    private val mutable = MutableStateFlow(Live())
    val state = mutable.asStateFlow()
    private val live get() = mutable.value
    private var startAt = 0L
    private var wall = 0L
    private var previous: Counter? = null
    private var network: Connection? = null
    private val segments = mutableListOf<Segment>()
    private var stats = Accumulator()
    private var pulse: Job? = null
    private var probe: Job? = null
    private var next = 0L
    private var lastTick = 0L
    private var refreshAt = 0L
    private var blocked: Issue? = null
    private var protected = false
    val inForegroundService get()=protected
    private var generation = 0L
    private fun elapsed() = now()-startAt
    private var alert=AlertEngine()
    private var available:Boolean?=null
    private var first=Status()
    private var nextSave=0L
    private var radio:Radio?=null
    private var validated:Boolean?=null
    private fun record():Record {
        val p=checkNotNull(live.config)
        return Record(date=wall,duration=elapsed(),host=p.host,port=p.port,method=p.protocol,
            segments=segments.toList(),points=live.points,interval=p.interval,timeout=p.timeout,
            game=live.game,events=live.events,refresh=p.refresh,validation=first.validated,
            standard=first.radio?.standard,frequency=first.radio?.mhz)
    }
    fun mark(type:Event=Event.CUSTOM,rule:AlarmRule?=null) {
        if(live.mode!=Mode.RUNNING || live.events.size>=1000) return
        val s=network?.status
        val mark=Mark(elapsed(),type,live.segment,rule=rule,signal=s?.dbm,latency=live.stats.current,
            jitter=live.stats.jitter,failure=live.stats.failure,down=live.traffic?.down,up=live.traffic?.up,
            valid=s?.validated,mhz=s?.radio?.mhz,epoch=System.currentTimeMillis())
        mutable.value=live.copy(events=live.events+mark)
        if(mark.manual) checkpoint(record())
    }
    fun access(granted:Boolean?) {
        if(granted!=null && available!=null && granted!=available)
            mark(if(granted) Event.ACCESS_BACK else Event.ACCESS_LOST)
        available=granted
    }
    private fun checkAlerts(point:Point?=null) {
        val a=live.config?.alerts ?: return
        val s=network?.status ?: return
        alert.evaluate(a,elapsed(),s,point,available).forEach {
            if(a.log) mark(Event.ALARM,it)
            notify(it,a)
        }
    }
    fun start(p: Options,game:Boolean=false) {
        if (live.mode != Mode.IDLE) return
        wall = System.currentTimeMillis()
        startAt = now()
        segments.clear(); network = null; blocked = null
        stats = Accumulator()
        first=source.state.value.status; radio=null; validated=null; nextSave=0L; alert=AlertEngine()
        mutable.value = Live(Mode.PAUSED,p,game=game)
        resume()
    }
    fun resume() {
        if (live.mode != Mode.PAUSED) return
        val p = live.config ?: return
        if (elapsed() >= p.duration*60000L) { stop(); return }
        protected = p.background && foreground(true)
        mutable.value = live.copy(mode=Mode.RUNNING,traffic=null)
        next = 0
        lastTick = now()
        refreshAt = lastTick + 10000L
        sync(source.state.value)
        previous = null
        pulse = scope.launch {
            while (isActive && live.mode == Mode.RUNNING) {
                val tick = now()
                if (elapsed() >= p.duration*60000L || live.points.size >= 12000) { stop(); break }
                if (tick-lastTick > 3500L) {
                    abort()
                    append(Issue.GAP); alert.reset()
                    previous = null
                }
                lastTick = tick
                mutable.value = live.copy(elapsed=elapsed())
                if (previous == null || tick-previous!!.at >= p.refresh*1000L) {
                    val captured=generation
                    val current = withContext(Dispatchers.IO) { counters() }
                    if(captured!=generation) continue
                    val speed = rate(previous,current)
                    val reset = previous?.let { it.rx > current.rx || it.tx > current.tx } == true
                    if (previous != null) append(if (reset) Issue.RESET else null,traffic=speed)
                    previous = current
                    if (tick >= refreshAt) { source.refresh(); refreshAt = tick+10000L }
                }
                checkAlerts()
                if(tick>=nextSave) {
                    checkpoint(record())
                    nextSave=tick+if(live.points.size<600) 15000 else 60000
                }
                if (blocked == null && tick >= next && probe?.isActive != true) launchProbe(p)
                delay(minOf(1000L,(p.duration*60000L-elapsed()).coerceAtLeast(1)))
            }
        }
    }
    private fun launchProbe(p: Options) {
        val link = network ?: return
        val token = generation
        next = now()+p.interval*1000L
        mutable.value = live.copy(probing=true)
        probe = scope.launch {
            val result = probes.measure(link,p,p.protocol)
            if (generation != token || !isActive) return@launch
            mutable.value = live.copy(probing=false)
            append(result.issue,result.latency)
            if (result.issue == Issue.CHANGED) source.refresh()
            if (live.attempts >= p.limit) stop()
        }
    }
    fun sync(c: Connection) {
        if (live.mode != Mode.RUNNING) return
        val p = live.config ?: return
        if (network?.same(c) != true) {
            if (network != null) { abort(); append(Issue.CHANGED) }
            previous = null
            alert.reset(segment=true);radio=null
            val id = segments.size
            segments.add(Segment(id,c.status.links,c.status.iface))
            stats = Accumulator()
            mutable.value = live.copy(segment=id,stats=stats.stats(),traffic=null)
            blocked = null
            next = 0
        }
        network = c
        val w=c.status.radio
        radio?.let { old ->
            if(w!=null && ((old.mhz!=null && w.mhz!=null && old.mhz!=w.mhz) ||
                (old.standard!=null && w.standard!=null && old.standard!=w.standard) ||
                (old.width!=null && w.width!=null && old.width!=w.width))) mark(Event.WIFI_LINK)
        }
        radio=w
        if(validated==false && c.status.validated==true) mark(Event.RECOVERY)
        validated=if(c.status.offline) false else c.status.validated
        val reason = c.status.block(p.mobile)
        if (reason != blocked) {
            abort()
            if (reason != null) append(reason)
            blocked = reason
            next = 0
        }
    }
    private fun append(issue: Issue?, ms: Double? = null, traffic: Traffic? = null) {
        val point = Point(elapsed(),live.segment,issue,ms,traffic,network?.status?.dbm)
        stats.accept(point)
        mutable.value = live.copy(elapsed=point.at,points=live.points+point,stats=stats.stats(),
            rx=traffic?.rx?.let { (live.rx ?: 0)+it } ?: live.rx,tx=traffic?.tx?.let { (live.tx ?: 0)+it } ?: live.tx,
            traffic=traffic ?: live.traffic,attempts=live.attempts + if (issue?.attempted == true) 1 else 0)
        if(issue?.attempted==true) checkAlerts(point)
    }
    private fun abort() {
        generation++
        probe?.cancel(); probe = null
        mutable.value = live.copy(probing=false)
    }
    fun background() { if (!protected) pause() }
    fun pause() {
        if (live.mode != Mode.RUNNING) return
        abort()
        pulse?.cancel(); pulse=null
        previous = null
        append(Issue.PAUSED); alert.reset(); checkpoint(record())
        mutable.value = live.copy(mode=Mode.PAUSED,traffic=null)
        if (protected) foreground(false)
        protected = false
    }
    fun stop(clear: Boolean = false) {
        if (live.mode == Mode.IDLE) return
        val p = live.config ?: return
        abort()
        pulse?.cancel(); pulse=null
        if (!clear) save(record()) else checkpoint(null)
        mutable.value = Live()
        network = null; previous = null; segments.clear()
        if (protected) foreground(false)
        protected = false
    }
}

data class Diagnostic(val active: Protocol? = null, val results: List<Probe> = emptyList(),
                      val config: Options? = null,val full: Boolean = false,
                      val latest:Map<Protocol,Pair<Long,Probe>> = emptyMap())
class Diagnostics(private val scope: CoroutineScope,private val source: NetworkSource,
                  private val probes: Probes,private val save: (Record)->Unit) {
    private val mutable = MutableStateFlow(Diagnostic())
    val state = mutable.asStateFlow()
    private var sequence: Job? = null
    private var step: Deferred<Probe>? = null
    private var halt = false
    private var changed = false
    private var start: Connection? = null
    fun sync(c: Connection) {
        if (mutable.value.active == null) return
        if (start?.same(c) == false || c.status.block(mutable.value.config?.mobile == true) !=
            start?.status?.block(mutable.value.config?.mobile == true)) {
            changed = true; cancel(true)
        }
    }
    fun cancel(all: Boolean) { halt = all; step?.cancel() }
    fun run(p: Options, method: Protocol?) {
        if (sequence?.isActive == true) return
        val c = source.state.value
        start = c; changed = false; halt = false
        val date = System.currentTimeMillis()
        val at = now()
        val methods = if (method == null) listOf(Protocol.LOCAL,Protocol.DNS,Protocol.TCP,Protocol.HTTPS) else listOf(method)
        mutable.value = Diagnostic(config=p,full=method==null,latest=mutable.value.latest)
        sequence = scope.launch {
            for (m in methods) {
                mutable.value = mutable.value.copy(active=m)
                val job = async { probes.measure(c,p,m) }
                step = job
                val result = try { job.await() } catch (e: CancellationException) {
                    ensureActive()
                    Probe(m,if (changed) Issue.CHANGED else Issue.CANCELLED)
                }
                mutable.value = mutable.value.copy(results=mutable.value.results + result,
                    latest=mutable.value.latest+(m to (System.currentTimeMillis() to result)))
                if (halt || result.issue == Issue.CHANGED) break
            }
            step=null; start=null
            val results = mutable.value.results
            mutable.value = mutable.value.copy(active=null)
            save(Record(date=date,duration=now()-at,host=p.host,port=p.port,method=method ?: Protocol.LOCAL,
                segments=listOf(Segment(0,c.status.links,c.status.iface)),diagnostic=true,
                diagnostics=results,timeout=p.timeout,fullTest=method==null,validation=c.status.validated,
                standard=c.status.radio?.standard,frequency=c.status.radio?.mhz))
        }
    }
}
