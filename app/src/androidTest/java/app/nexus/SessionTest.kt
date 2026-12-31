package app.nexus

import android.app.NotificationManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nexus.core.*
import app.nexus.session.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val rt get() = (ui.activity.application as Nexus).runtime
    private fun start(background: Boolean) {
        ui.waitUntil(20000) { !rt.network.state.value.status.offline }
        ui.runOnIdle { rt.monitor.start(Options(interval=2,background=background)) }
    }
    @After fun done() {
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.runOnIdle { rt.monitor.stop(true) }
    }
    @Test fun visibilityAndDuplicateStart() {
        start(false)
        ui.runOnIdle { rt.monitor.start(Options(interval=60)) }
        assertEquals(2,rt.monitor.state.value.config?.interval)
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertEquals(Mode.PAUSED,rt.monitor.state.value.mode)
        ui.runOnIdle { rt.monitor.stop(true) }
        assertEquals(Mode.IDLE,rt.monitor.state.value.mode)
    }
    @Test fun notificationStopsBackgroundSession() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("background")=="yes")
        val app = rt.app
        val nm = app.getSystemService(NotificationManager::class.java)!!
        start(true)
        ui.waitUntil(12000) { nm.activeNotifications.any { it.id==23 } }
        val intent=nm.activeNotifications.single {it.id==23}.notification.actions.first().actionIntent
        val recording=rt.monitor
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(Mode.RUNNING,recording.state.value.mode)
        intent.send()
        ui.waitUntil(10000) { recording.state.value.mode==Mode.IDLE && nm.activeNotifications.none { it.id==23 } }
    }
    @Test fun segmentsAndPolicy() {
        start(false)
        ui.runOnIdle {
            val current=rt.network.state.value
            val cell=current.copy(status=Status(setOf(Link.CELL),metered=true))
            rt.monitor.sync(cell)
            assertEquals(Issue.POLICY,rt.monitor.state.value.stats.last)
            assertFalse(rt.monitor.state.value.probing)
            rt.monitor.sync(current)
            val another=current.copy(status=current.status.copy(iface="test1"))
            rt.monitor.sync(another)
            assertEquals(3,rt.monitor.state.value.segment)
            rt.monitor.sync(app.nexus.net.Connection())
            assertEquals(1,rt.monitor.state.value.stats.interruptions)
            assertNull(rt.monitor.state.value.stats.current)
        }
    }
}
