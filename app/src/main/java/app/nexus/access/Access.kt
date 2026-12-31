package app.nexus.access

import android.content.*
import android.os.IBinder
import android.os.Bundle
import android.os.Process
import app.nexus.net.optional
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import moe.shizuku.server.IShizukuApplication
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuApiConstants
import java.util.concurrent.*
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException

data class Access(
    val installed: Boolean = false, val connected: Boolean = false, val granted: Boolean = false,
    val uid: Int? = null, val readerUid: Int? = null, val busy: Boolean = false,
    val checkedAt: Long? = null, val results: Map<Operation,Inspection> = emptyMap(), val error: Availability? = null
)
fun uidLabel(uid: Int) = when(uid) { 0 -> "Root"; 1000 -> "System"; 2000 -> "ADB Shell"; else -> "UID" }

// Binder calls cannot always be interrupted. Bound both wait time and the number of outstanding workers.
private val pool = ThreadPoolExecutor(0,2,15,TimeUnit.SECONDS,SynchronousQueue()) {
    Thread(it,"Nexus-Binder").apply { isDaemon=true }
}
private suspend fun <T> ipc(ms: Long = 3000, action: () -> T): T? = withTimeoutOrNull(ms) {
    suspendCancellableCoroutine { cont ->
        try {
            val job = pool.submit { cont.resume(optional(action)) }
            cont.invokeOnCancellation { job.cancel(true) }
        } catch (_: RejectedExecutionException) { cont.resume(null) }
    }
}

@Suppress("DEPRECATION")
class AccessManager(private val ctx: Context, private val scope: CoroutineScope) {
    private val current = MutableStateFlow(Access())
    val state = current.asStateFlow()
    private var work: Job? = null
    private var check: Job? = null
    private var enabled = false
    private val reply = object : IShizukuApplication.Stub() {
        override fun bindApplication(data: Bundle?) = Unit
        override fun dispatchRequestPermissionResult(requestCode: Int, data: Bundle?) { scope.launch { refresh() } }
        override fun showPermissionConfirmation(uid: Int,pid: Int,packageName: String?,requestCode: Int) = Unit
    }
    init {
        Shizuku.addBinderDeadListener { scope.launch {
            work?.cancel()
            current.value = Access(installed=current.value.installed,error=Availability.DISCONNECTED)
            refresh()
        } }
        Shizuku.addBinderReceivedListenerSticky { scope.launch { invalidate(); refresh() } }
        Shizuku.addRequestPermissionResultListener { _,_ -> scope.launch { refresh() } }
    }
    fun mode(value: Boolean) { enabled = value; invalidate(); refresh() }
    fun invalidate() { work?.cancel(); current.value = current.value.copy(results=emptyMap(),readerUid=null,busy=false,checkedAt=null) }

    // Recheck the grant on the live service, including when returning from the manager.
    private fun identify(recover: Boolean): Access {
        val installed = optional { ctx.packageManager.getPackageInfo("moe.shizuku.privileged.api",0) } != null
        val binder = Shizuku.getBinder()?.takeIf { it.pingBinder() } ?: return Access(installed)
        val server = IShizukuService.Stub.asInterface(binder)
        val allowed = try { server.checkSelfPermission() } catch (_: IllegalStateException) {
            if (!recover) return Access(installed,true,error=Availability.UNCLEAR)
            // Adapted from Spectra ShizukuSession (Apache 2.0). Recover a replaced client table.
            server.attachApplication(reply, Bundle().apply {
                putString(ShizukuApiConstants.ATTACH_APPLICATION_PACKAGE_NAME,ctx.packageName)
                putInt(ShizukuApiConstants.ATTACH_APPLICATION_API_VERSION,ShizukuApiConstants.SERVER_VERSION)
            })
            server.checkSelfPermission()
        }
        if (Shizuku.getBinder() !== binder) return Access(installed)
        return Access(installed,true,allowed,if (allowed) server.uid else null)
    }
    fun refresh(recover: Boolean = false) {
        check?.cancel()
        if (recover) invalidate()
        check = scope.launch {
            val a = ipc { identify(recover) } ?: Access(error=Availability.UNCLEAR)
            val old = current.value
            if (!a.granted || a.uid != old.uid || !enabled) { invalidate(); current.value = a }
            else current.value = old.copy(installed=a.installed,connected=true,granted=true,uid=a.uid)
        }
    }
    fun authorize() {
        if (enabled && current.value.connected) scope.launch {
            if (ipc { Shizuku.requestPermission(700); true } != true) refresh(true)
        }
    }
    fun inspect() {
        if (!enabled || work?.isActive == true || !current.value.granted) return
        work = scope.launch {
            val args = Shizuku.UserServiceArgs(ComponentName(ctx,ReadService::class.java))
                .daemon(false).processNameSuffix("nexus_reader").tag("nexus_reader")
            val service = CompletableDeferred<IReader>()
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?,binder: IBinder?) {
                    if (binder != null) service.complete(IReader.Stub.asInterface(binder))
                }
                override fun onServiceDisconnected(name: ComponentName?) { service.cancel() }
            }
            current.value = current.value.copy(busy=true,results=emptyMap(),readerUid=null,error=null,checkedAt=System.currentTimeMillis())
            try {
                val binder = Shizuku.getBinder()
                val bound = ipc { Shizuku.bindUserService(args,conn); true }
                val reader = if (bound == true) withTimeoutOrNull(6000) { service.await() } else null
                val effective = reader?.let { ipc { it.identity() } }
                if (reader == null || effective == null) {
                    current.value = current.value.copy(error=Availability.UNCLEAR); return@launch
                }
                current.value = current.value.copy(readerUid=effective)
                for (op in Operation.entries) {
                    ensureActive()
                    val data = ipc(10500) {
                        val server = IShizukuService.Stub.asInterface(binder)
                        if (Shizuku.getBinder() !== binder || !server.checkSelfPermission()) null
                        else Inspection.decode(reader.read(op.ordinal))
                    }
                    if (data == null) {
                        current.value = current.value.copy(results=emptyMap(),readerUid=null,error=Availability.UNCLEAR)
                        refresh(); break
                    }
                    current.value = current.value.copy(results=current.value.results + (op to data))
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { current.value = current.value.copy(error=Availability.UNCLEAR) }
            finally {
                current.value = current.value.copy(busy=false)
                withContext(NonCancellable) { ipc { Shizuku.unbindUserService(args,conn,true) } }
            }
        }
    }
}
