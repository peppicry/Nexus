@file:Suppress("DEPRECATION")
package app.nexus

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nexus.core.*
import app.nexus.net.Probes
import app.nexus.session.Mode
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class NexusTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val rt get() = (ui.activity.application as Nexus).runtime
    private fun waitFor(condition: ()->Boolean) = ui.waitUntil(20000,condition)
    private fun tap(id: String) {
        ui.waitUntil(5000) { ui.onAllNodesWithTag(id).fetchSemanticsNodes(atLeastOneRootRequired=false).isNotEmpty() }
        ui.onNodeWithTag(id).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    }
    private fun nav(name: String) { tap("nav_$name"); ui.waitForIdle() }
    private fun capture(name: String) {
        if(InstrumentationRegistry.getArguments().getString("screens")!="yes") return
        ui.waitForIdle()
        if(!ui.activity.hasWindowFocus()) return
        val image = ui.onRoot().captureToImage().asAndroidBitmap()
        File(rt.app.cacheDir,"nexus-$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
    }
    private fun wifi() {
        waitFor { !rt.network.state.value.status.offline }
        val s=rt.network.state.value.status
        Assume.assumeTrue(Link.WIFI in s.links && s.block(false)==null)
    }

    @Test fun tabs() {
        capture("monitor")
        nav("DIAGNOSTICS"); ui.onNodeWithTag("full").assertExists()
        capture("diagnostics")
        nav("HISTORY"); ui.onNodeWithTag("nav_HISTORY").assertIsSelected()
        nav("SETTINGS"); ui.onNodeWithTag("motion").assertExists()
        capture("settings")
        nav("MONITOR"); ui.onNodeWithTag("start").assertExists()
    }
    @Test fun appearance() {
        val old=rt.config.value
        try {
            nav("SETTINGS")
            repeat(4) {
                val theme=rt.config.value.theme
                tap("theme")
                waitFor { rt.config.value.theme!=theme }
                if(rt.config.value.theme==Theme.AMOLED) capture("amoled")
            }
            tap("motion");waitFor {rt.config.value.motion!=old.motion}
            if(app.nexus.ui.supportsDynamic(rt.app)) {
                tap("dynamic");waitFor {rt.config.value.dynamic!=old.dynamic}
            }
            ui.activityRule.scenario.recreate()
            ui.waitForIdle()
            assertNotEquals(old.motion,rt.config.value.motion)
            ui.onNodeWithTag("nav_SETTINGS").assertIsSelected()
        } finally {rt.change { old };waitFor {rt.config.value==old}}
    }
    @Test fun monitorNavigationPauseResumeAndHistory() {
        wifi()
        val last=rt.records.value.firstOrNull()?.id
        tap("start")
        waitFor { rt.monitor.state.value.attempts>=1 }
        nav("HISTORY");nav("MONITOR")
        assertEquals(Mode.RUNNING,rt.monitor.state.value.mode)
        capture("live")
        tap("pause");assertEquals(Mode.PAUSED,rt.monitor.state.value.mode)
        val count=rt.monitor.state.value.points.size
        Thread.sleep(1100)
        assertEquals(count,rt.monitor.state.value.points.size)
        tap("resume");waitFor {rt.monitor.state.value.attempts>=2}
        tap("stop")
        waitFor {rt.records.value.firstOrNull()?.id!=last}
        val row=rt.records.value.first()
        val detail=runBlocking {rt.detail(row)}
        assertTrue(detail!!.points.any { it.issue==Issue.PAUSED })
        assertNull(detail.stats(0).jitter)
        nav("HISTORY")
        ui.onAllNodesWithTag("record").onFirst().performClick()
        ui.waitForIdle()
    }
    @Test fun actualConnectivity() {
        wifi()
        val result=runBlocking {Probes(rt.network).measure(rt.network.state.value,Options(),Protocol.LOCAL)}
        assertEquals(true,result.status?.validated)
        assertEquals(Issue.OK,result.issue)
    }
    private fun probe(m: Protocol): Probe {
        wifi()
        val r=runBlocking {Probes(rt.network).measure(rt.network.state.value,Options(timeout=10),m)}
        assertEquals(m.name,Issue.OK,r.issue)
        assertTrue(r.latency!!>0)
        return r
    }
    @Test fun dns() { assertTrue(probe(Protocol.DNS).answers.isNotEmpty()) }
    @Test fun tcp() { assertNotNull(probe(Protocol.TCP).tcp) }
    @Test fun https() {
        val r=probe(Protocol.HTTPS)
        assertNotNull(r.tls); assertNotNull(r.first); assertTrue(r.code in 200..399)
    }
    @Test fun sequence() {
        wifi()
        nav("DIAGNOSTICS")
        tap("full")
        waitFor {rt.diagnostics.state.value.results.size==4}
        assertEquals(listOf(Protocol.LOCAL,Protocol.DNS,Protocol.TCP,Protocol.HTTPS),rt.diagnostics.state.value.results.map {it.method})
        capture("summary")
    }
    @Test fun cancel() {
        wifi()
        ui.runOnIdle { rt.diagnostics.run(Options(),Protocol.HTTPS); rt.diagnostics.cancel(true) }
        waitFor {rt.diagnostics.state.value.active==null}
        assertEquals(Issue.CANCELLED,rt.diagnostics.state.value.results.last().issue)
    }
    @Test fun compatibility() {
        nav("SETTINGS");ui.onNodeWithTag("access").performScrollTo().performClick()
        ui.waitForIdle()
        val a=rt.access.state.value
        InstrumentationRegistry.getInstrumentation().sendStatus(2,android.os.Bundle().apply {
            putString("NexusAccess","installed=${a.installed} connected=${a.connected} granted=${a.granted} uid=${a.uid}")
        })
        assertTrue(!a.granted || a.connected)
        capture("access")
    }
}
