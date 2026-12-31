package app.nexus

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nexus.core.*
import app.nexus.data.*
import app.nexus.net.Probes
import app.nexus.session.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Headless verification on existing installations. No activity, DataStore writes or UI grants. */
@RunWith(AndroidJUnit4::class)
class FieldTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val rt get()=(instrumentation.targetContext.applicationContext as Nexus).runtime
    private fun report(s:String) {instrumentation.sendStatus(2,Bundle().apply { putString("NexusField",s) })}
    @Test fun historyReadable()=runBlocking {
        val p=Preferences(rt.app).flow.first()
        withTimeout(12000) {rt.config.first {it==p}}
        assertEquals(p,options(p.encode()))
        History(rt.app).use {db->
            val rows=db.list(p.retention)
            var count=0
            rows.forEach {row->
                val record=db.full(row)
                count+=record.points.size
                if(!row.diagnostic) assertEquals(record.makePreview(),row.preview)
            }
            report("preferences=OK schema=${db.readableDatabase.version} records=${rows.size} points=$count")
        }
        Unit
    }
    @Test fun currentNetworkAndCounters()=runBlocking {
        val c=rt.network.snapshot()
        val a=app.nexus.net.counters()
        delay(1200)
        val rate=rate(a,app.nexus.net.counters())
        report("links=${c.status.links} validated=${c.status.validated} dbm=${c.status.dbm!=null} standard=${c.status.radio?.friendly()} rx=${rate.rx!=null} tx=${rate.tx!=null}")
        assertTrue(c.status.links.isNotEmpty())
        assertTrue((rate.rx ?: 0L)>=0)
        assertTrue((rate.tx ?: 0L)>=0)
    }
    @Test fun publicMethods()=runBlocking {
        val c=rt.network.snapshot()
        val probe=Probes(rt.network)
        val methods=listOf(Protocol.LOCAL,Protocol.DNS,Protocol.TCP,Protocol.HTTPS)
        Assume.assumeTrue(c.status.block(false)==null && c.status.validated==true)
        val results=methods.map { probe.measure(c,Options(timeout=10),it) }
        report(results.joinToString {it.method.name+"="+it.issue.name})
        assertTrue(results.all {it.issue==Issue.OK})
    }
}
