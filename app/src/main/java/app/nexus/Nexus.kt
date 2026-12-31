package app.nexus

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import app.nexus.access.AccessManager
import app.nexus.core.*
import app.nexus.data.*
import app.nexus.net.*
import app.nexus.session.*
import app.nexus.surface.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class Nexus : Application() {
    val runtime by lazy { Runtime(this) }
}
class MainModel(app: Application) : AndroidViewModel(app) {
    val runtime = (app as Nexus).runtime
}

class Runtime(val app: Nexus) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val message = MutableStateFlow<Int?>(null)
    val network = NetworkSource(app,scope)
    val access = AccessManager(app,scope)
    private val probes = Probes(network)
    private val prefs = Preferences(app)
    val config = prefs.flow.catch { message.value=R.string.io_error; emit(Options()) }
        .stateIn(scope,SharingStarted.Eagerly,Options())
    private val database = History(app)
    private val mutex = Mutex()
    val records = MutableStateFlow<List<Record>>(emptyList())
    val recent=MutableStateFlow<Long?>(null)
    val monitor = Monitor(scope,network,probes,::save,::foreground,
        { row -> io {database.checkpoint(row)} }, {rule,p->app.alert(rule,p)})
    // Cold when the monitor page is not visible. A live session always owns its counters.
    @OptIn(ExperimentalCoroutinesApi::class)
    val passive = combine(config.map { it.board.passive to it.refresh },monitor.state.map { it.mode },
        network.state.map { it.network to it.status.iface }) { pref,mode,net -> Triple(pref,mode,net) }
        .distinctUntilChanged().flatMapLatest { (pref,mode,_) ->
            flow {
                emit(emptyList<Point>())
                if(mode==Mode.IDLE && pref.first) {
                    var previous=counters()
                    val at=previous.at
                    var tail=emptyList<Point>()
                    while(currentCoroutineContext().isActive) {
                        delay(pref.second*1000L)
                        val current=counters()
                        val t=if(current.at-previous.at>pref.second*2500L) Traffic() else rate(previous,current)
                        tail=tail.takeLast(44)+Point(current.at-at,0,traffic=t)
                        emit(tail)
                        previous=current
                    }
                }
            }.flowOn(Dispatchers.IO)
        }.stateIn(scope,SharingStarted.WhileSubscribed(0,0),emptyList())
    val diagnostics = Diagnostics(scope,network,probes,::save)
    private var visible = false
    val showFloat=MutableStateFlow(false)
    val showMonitor=MutableStateFlow(false)
    val widgets=WidgetFeed(this,scope)
    private val floating=Floating(this,scope)

    init {
        io {
            val p=prefs.flow.first()
            database.recover()?.let {
                recent.value=it.id
                app.alert(AlarmRule.INTERRUPTED,p.alerts)
            }
        }
        scope.launch {
            combine(config.map { it.advanced },access.state) { enabled,a ->
                if(!enabled) null else a.connected && a.granted
            }.distinctUntilChanged().collect { monitor.access(it) }
        }
        scope.launch {
            network.state.collect { c ->
                monitor.sync(c)
                diagnostics.sync(c)
            }
        }
        scope.launch {
            network.state.map { it.network to it.status.iface }.distinctUntilChanged().collect { access.invalidate() }
        }
        scope.launch {
            prefs.flow.map { it.retention }.distinctUntilChanged().catch { message.value=R.string.io_error }.collect { reload() }
        }
        scope.launch {
            config.map { it.advanced }.distinctUntilChanged().collect { access.mode(it) }
        }
        scope.launch {
            monitor.state.map { it.mode }.distinctUntilChanged().collect { network.watch(visible || it == Mode.RUNNING) }
        }
    }

    fun visibility(on: Boolean) {
        visible = on
        if (!on) {
            monitor.background()
            diagnostics.cancel(true)
            access.invalidate()
        } else {
            access.refresh()
            network.refresh()
            reload()
        }
        network.watch(on || monitor.state.value.mode==Mode.RUNNING)
    }
    private fun foreground(enable: Boolean): Boolean {
        val intent = Intent(app,MonitorService::class.java)
        if (!enable) { app.stopService(intent); return false }
        val allowed = optional {
            check(NotificationManagerCompat.from(app).areNotificationsEnabled())
            ContextCompat.startForegroundService(app,intent)
            true
        } == true
        if (!allowed) message.value=R.string.bg_unavailable
        return allowed
    }
    private fun io(action: suspend () -> Unit) {
        scope.launch {
            try { mutex.withLock { withContext(Dispatchers.IO) { action() } } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { message.value=R.string.io_error }
        }
    }
    fun change(f: (Options)->Options) = io { prefs.update(f) }
    private fun save(r: Record) = io { val id=database.save(r)
        records.value=database.list(prefs.flow.first().retention)
        if(!r.diagnostic) recent.value=id
    }
    private fun reload() = io { records.value=database.list(prefs.flow.first().retention) }
    suspend fun detail(record: Record) = withContext(Dispatchers.IO) { optional { database.full(record) } }
    fun rename(id:Long,index:Int,note:String,type:Event)=io {
        database.rename(id,index,note,type)
        records.value=database.list(prefs.flow.first().retention)
    }
    fun delete(ids: Set<Long>?) = io { database.delete(ids); records.value=database.list(prefs.flow.first().retention) }
    fun write(uri: Uri, csv: Boolean, ids: Set<Long>) = io {
        val data = records.value.filter { ids.isEmpty() || it.id in ids }
        checkNotNull(app.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use {
            export(data.asSequence().map(database::full),config.value,csv,it)
        }
        message.value=R.string.exported
    }
}
