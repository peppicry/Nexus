@file:Suppress("DEPRECATION")
package app.nexus

import android.app.NotificationManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nexus.core.*
import app.nexus.session.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InteractionTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val rt get()=(ui.activity.application as Nexus).runtime
    private fun until(f:()->Boolean)=ui.waitUntil(25000,f)
    @After fun finish() {ui.runOnIdle {rt.monitor.stop(true)}}

    @Test fun expandedChartAndZoom() {
        until {rt.network.state.value.status.block(false)==null}
        ui.runOnIdle { rt.monitor.start(Options(interval=1)) }
        until {rt.monitor.state.value.stats.success>=3}
        val screen=ui.activity.getString(R.string.expand)
        ui.onNodeWithContentDescription(screen).performScrollTo().performClick()
        ui.waitForIdle()
        val zoom=ui.activity.getString(R.string.zoom_in)
        ui.onNodeWithText(zoom,substring=true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        ui.waitForIdle()
        ui.onNodeWithText("← "+ui.activity.getString(R.string.previous)).assertExists()
        val chart=ui.onAllNodesWithTag("chart").onLast()
        chart.performScrollTo().performTouchInput {click(center)}
        ui.waitForIdle()
        ui.onAllNodesWithText(" · #",substring=true).onLast().assertExists()
        assertTrue(rt.monitor.state.value.stats.success>=3)
    }
    @Test fun silentAlertAndOptOut() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("background")=="yes")
        val nm=rt.app.getSystemService(NotificationManager::class.java)!!
        val id=120+AlarmRule.LATENCY.ordinal
        nm.cancel(id)
        try {
            rt.app.alert(AlarmRule.LATENCY,Alerts(enabled=false))
            assertTrue(nm.activeNotifications.none {it.id==id})
            rt.app.alert(AlarmRule.LATENCY,Alerts(enabled=true))
            until {nm.activeNotifications.any {it.id==id}}
            val alert=nm.activeNotifications.first {it.id==id}.notification
            assertNull(alert.sound)
        } finally {nm.cancel(id)}
    }
}
