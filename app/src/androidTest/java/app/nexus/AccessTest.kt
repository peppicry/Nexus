package app.nexus

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nexus.access.*
import app.nexus.core.*
import app.nexus.net.Probes
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccessTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val runtime get() = (instrumentation.targetContext.applicationContext as Nexus).runtime
    private fun report(s: String) {
        instrumentation.sendStatus(2,Bundle().apply { putString("NexusAccess",s) })
    }

    @Test fun cancelReaderAndReconnect() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("privileged")=="yes")
        val rt=runtime
        runBlocking {
            val initial=withTimeout(5000) {app.nexus.data.Preferences(rt.app).flow.first().advanced}
            withTimeout(5000) {rt.config.first {it.advanced==initial}}
            try {
                withContext(Dispatchers.Main) {rt.access.mode(true)}
                withTimeout(8000) {rt.access.state.first {it.granted}}
                withContext(Dispatchers.Main) {
                    rt.access.inspect()
                    val inProgress=withTimeout(12000) {rt.access.state.first {it.readerUid!=null && it.busy}}
                    report("Reader active before cancellation UID=${inProgress.readerUid}")
                    rt.access.invalidate()
                }
                // A late Binder reply must not repopulate stale results.
                delay(1800)
                val cleared=rt.access.state.value
                assertFalse(cleared.busy)
                assertNull(cleared.readerUid)
                assertTrue(cleared.results.isEmpty())
                assertTrue(cleared.granted)
                report("Cancellation cleared reader state and retained the grant")
                withContext(Dispatchers.Main) {rt.access.refresh(true)}
                delay(750)
                withContext(Dispatchers.Main) {rt.access.inspect()}
                val next=withTimeout(125000) {rt.access.state.first {!it.busy}}
                assertTrue(next.granted)
                assertNotNull(next.readerUid)
                assertNull(next.error)
                assertEquals(Operation.entries.toSet(),next.results.keys)
                assertTrue(next.results.values.any {it.state==Availability.READY})
                report("Rebound UID=${next.readerUid} results=${next.results.size} rc0=${next.results.values.count {it.code==0}}")
            } finally {
                withContext(Dispatchers.Main) {rt.access.mode(initial)}
                delay(600)
            }
        }
    }

    @Test fun publicProbesWithGrantedService() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("privileged")=="yes")
        val rt=runtime
        runBlocking {
            withTimeout(8000) {rt.access.state.first {it.granted}}
            val start=withContext(Dispatchers.IO) {rt.network.snapshot()}
            Assume.assumeTrue(Link.WIFI in start.status.links && start.status.block(false)==null)
            val client=Probes(rt.network)
            for(m in listOf(Protocol.LOCAL,Protocol.DNS,Protocol.TCP,Protocol.HTTPS)) {
                val r=client.measure(start, Options(timeout=10), m)
                report("Public ${m.name} outcome=${r.issue.name} http=${r.code}")
                assertEquals(m.name,Issue.OK,r.issue)
                assertTrue(rt.access.state.value.granted)
            }
        }
    }

    @Test fun liveGrantAndReadOnlyOperations() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("privileged")=="yes")
        val rt=runtime
        runBlocking {
            val initial=withTimeout(5000) { app.nexus.data.Preferences(rt.app).flow.first().advanced }
            try {
                // Exercise the runtime without rewriting the user's DataStore, including at a cold start.
                withTimeout(5000) { rt.config.first {it.advanced==initial} }
                withContext(Dispatchers.Main) { rt.access.mode(true); rt.access.refresh(true) }
                val a=withTimeoutOrNull(6000) {rt.access.state.first {it.granted}} ?: rt.access.state.value
                report("installed=${a.installed} connected=${a.connected} granted=${a.granted} uid=${a.uid} error=${a.error}")
                assertTrue("No live Shizuku authorization",a.granted)
                withContext(Dispatchers.Main) {rt.access.inspect()}
                val b=withTimeout(125000) {rt.access.state.first {!it.busy}}
                report("UserService UID=${b.readerUid} error=${b.error} results=${b.results.size}")
                b.results.forEach { (op,x) -> report("${op.name} ${x.state} rc=${x.code} fields=${x.fields.size}") }
                assertNotNull(b.readerUid)
                assertEquals(Operation.entries.size,b.results.size)
                assertTrue(b.results.values.any { it.state==Availability.READY })
                assertTrue(b.results.values.all { it.code==0 || it.state!=Availability.READY })
                withContext(Dispatchers.Main) { rt.access.refresh(true) }
                assertTrue(rt.access.state.value.results.isEmpty())
                assertNull(rt.access.state.value.readerUid)
                assertTrue(rt.access.state.value.granted)
                report("Manual refresh cleared old measurements and reader identity")
            } finally {
                withContext(Dispatchers.Main) { rt.access.mode(initial) }
                delay(600)
                assertEquals(initial,app.nexus.data.Preferences(rt.app).flow.first().advanced)
            }
        }
    }
}
