@file:Suppress("DEPRECATION")
package app.nexus.net

import android.annotation.SuppressLint
import android.net.DnsResolver
import android.net.Network
import android.os.CancellationSignal
import android.os.SystemClock
import app.nexus.core.*
import kotlinx.coroutines.*
import java.io.*
import java.net.*
import java.util.concurrent.*
import javax.net.ssl.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException

private fun clock() = SystemClock.elapsedRealtimeNanos()
private fun since(at: Long) = (clock()-at)/1e6
private class Changed : IOException()
private class Denied : IOException()
private class FailedDns : IOException()

private val workers = ThreadPoolExecutor(0,4,10,TimeUnit.SECONDS,SynchronousQueue()) {
    Thread(it,"Nexus-IO").apply { isDaemon = true }
}
private suspend fun <T> blocking(close: () -> Unit = {}, block: () -> T): T =
    suspendCancellableCoroutine { continuation ->
        val job = workers.submit {
            try { if (continuation.isActive) continuation.resume(block()) }
            catch (e: Exception) { continuation.resumeWithException(e) }
        }
        continuation.invokeOnCancellation { optional(close); job.cancel(true) }
    }

@SuppressLint("NewApi")
private suspend fun resolve(net: Network, host: String): Pair<String,List<InetAddress>> {
    val resolver = optional { DnsResolver.getInstance() }
    if (resolver == null || isIPv4(host)) return "Network.getAllByName" to
        blocking { net.getAllByName(host).toList() }
    return "DnsResolver" to suspendCancellableCoroutine { cont ->
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        resolver.query(net,host,DnsResolver.FLAG_EMPTY,Executor { it.run() },signal,object : DnsResolver.Callback<List<InetAddress>> {
            override fun onAnswer(answer: List<InetAddress>, rcode: Int) {
                if (rcode == 0) cont.resume(answer) else cont.resumeWithException(FailedDns())
            }
            override fun onError(error: DnsResolver.DnsException) = cont.resumeWithException(FailedDns())
        })
    }
}

class Probes(private val source: NetworkSource) {
    suspend fun measure(start: Connection, p: Options, method: Protocol): Probe = withContext(Dispatchers.IO) {
        if (method == Protocol.LOCAL) {
            val status = source.snapshot().status
            return@withContext Probe(method,when {
                status.offline -> Issue.OFFLINE
                status.captive == true -> Issue.PORTAL
                status.validated == true -> Issue.OK
                status.validated == false -> Issue.UNVALIDATED
                else -> Issue.UNKNOWN
            },status=status)
        }
        if (method == Protocol.DNS && isIPv4(p.host)) return@withContext Probe(method,Issue.LITERAL)
        start.status.block(p.mobile)?.let { return@withContext Probe(method,it) }
        val net = start.network ?: return@withContext Probe(method,Issue.OFFLINE)
        fun checkLink() {
            val current = source.snapshot(false)
            if (!start.same(current)) throw Changed()
            if (current.status.block(p.mobile) != null) throw Denied()
        }
        val timeout = p.timeout * 1000
        var result = Probe(method,Issue.UNKNOWN)
        var stage = Issue.DNS
        val outcome = try {
            withTimeout(timeout.toLong()) {
                checkLink()
                val begin = clock()
                val (resolver,addresses) = resolve(net,p.host)
                result = result.copy(dns=if (isIPv4(p.host)) null else since(begin),resolver=resolver,v4=addresses.count { it is Inet4Address },
                    v6=addresses.count { it is Inet6Address },answers=addresses.mapNotNull { it.hostAddress })
                if (addresses.isEmpty()) throw FailedDns()
                if (method == Protocol.DNS) return@withTimeout Issue.OK
                stage = Issue.TCP
                checkLink()
                // Use exactly the first address in Android's preference order. Never fall back to another network.
                val socket = net.socketFactory.createSocket()
                try {
                    blocking({ socket.close() }) {
                        checkLink()
                        if (Thread.interrupted()) throw InterruptedIOException()
                        socket.soTimeout = timeout
                        val address = InetSocketAddress(addresses.first(),p.port)
                        val t = clock()
                        socket.connect(address,timeout)
                        result = result.copy(tcp=since(t))
                        if (method == Protocol.TCP) return@blocking Issue.OK
                        stage = Issue.TLS
                        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                        val ssl = factory.createSocket(socket,p.host,p.port,true) as SSLSocket
                        ssl.use {
                            ssl.soTimeout = timeout
                            val handshake = clock()
                            ssl.startHandshake()
                            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(p.host,ssl.session))
                                throw SSLPeerUnverifiedException("hostname")
                            result = result.copy(tls=since(handshake))
                            stage = Issue.HTTP
                            checkLink()
                            val authority = if (p.port == 443) p.host else p.host + ":" + p.port
                            val request = "HEAD / HTTP/1.1\r\nHost: $authority\r\nConnection: close\r\n\r\n"
                            val sent = clock()
                            ssl.outputStream.apply { write(request.toByteArray(Charsets.US_ASCII)); flush() }
                            val input = ssl.inputStream.buffered()
                            var c = input.read()
                            if (c < 0) throw EOFException()
                            result = result.copy(first=since(sent))
                            val status = StringBuilder()
                            var end = 0
                            var bytes = 0
                            while (end < 4) {
                                if (c < 0 || ++bytes > 65536) throw IOException()
                                if (status.length < 16) status.append(c.toChar())
                                end = if (c == "\r\n\r\n"[end].code) end+1 else if (c == 13) 1 else 0
                                if (end < 4) c = input.read()
                            }
                            val code = Regex("""^HTTP/1\.[01] (\d{3})""").find(status)?.groupValues?.get(1)?.toInt() ?: throw IOException()
                            result = result.copy(code=code,total=since(begin))
                            if (code in 200..399) Issue.OK else Issue.HTTP
                        }
                    }
                } finally { optional { socket.close() } }
            }
        } catch (_: TimeoutCancellationException) { Issue.TIMEOUT }
        catch (e: CancellationException) { throw e }
        catch (_: Changed) { Issue.CHANGED }
        catch (_: Denied) { start.status.block(p.mobile) ?: Issue.POLICY }
        catch (_: SocketTimeoutException) { Issue.TIMEOUT }
        catch (_: NoRouteToHostException) { Issue.NO_ROUTE }
        catch (_: SSLPeerUnverifiedException) { Issue.CERTIFICATE }
        catch (e: SSLHandshakeException) {
            if (generateSequence<Throwable>(e) { it.cause }.take(8).any { it is java.security.cert.CertificateException })
                Issue.CERTIFICATE else Issue.TLS
        } catch (e: ConnectException) {
            when {
                e.message?.contains("ECONNREFUSED") == true || e.message?.contains("refused",true) == true -> Issue.REFUSED
                e.message?.contains("ETIMEDOUT") == true -> Issue.TIMEOUT
                else -> Issue.TCP
            }
        } catch (_: IOException) { stage }
        catch (_: Exception) { Issue.UNKNOWN }
        ensureActive()
        val end = source.snapshot(false)
        if (!start.same(end)) Probe(method,Issue.CHANGED)
        else result.copy(issue=end.status.block(p.mobile) ?: outcome)
    }
}
