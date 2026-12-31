@file:Suppress("DEPRECATION")
package app.nexus

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.geometry.Offset
import app.nexus.core.*
import app.nexus.session.*
import app.nexus.surface.*
import app.nexus.data.Preferences
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EvolutionTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val rt get()=(ui.activity.application as Nexus).runtime
    private fun until(f:()->Boolean)=ui.waitUntil(25000,f)
    private fun exists(tag:String)=ui.onAllNodesWithTag(tag).fetchSemanticsNodes(atLeastOneRootRequired=false).isNotEmpty()
    private fun tap(id:String) {
        until {exists(id)}
        ui.onNodeWithTag(id).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    }
    private lateinit var saved:Options
    @Before fun init(){
        saved=runBlocking {Preferences(rt.app).flow.first()}
        until {rt.config.value==saved}
        ui.runOnIdle {rt.monitor.stop(true)}
    }
    @After fun reset(){
        ui.runOnIdle {rt.monitor.stop(true);rt.diagnostics.cancel(true)}
        rt.change {saved}
        until {rt.config.value==saved}
    }
    @Test fun idleTrafficWithoutProbes() {
        until {rt.passive.value.isNotEmpty()}
        assertEquals(Mode.IDLE,rt.monitor.state.value.mode)
        assertTrue(rt.monitor.state.value.points.isEmpty())
        assertNull(rt.diagnostics.state.value.active)
        tap("DOWNLOAD")
        ui.onNodeWithText("TrafficStats").assertExists()
    }
    @Test fun gameMarkerAndReport() {
        tap("games");tap("startGame")
        until {rt.monitor.state.value.game}
        tap("mark")
        until {rt.monitor.state.value.events.any {it.manual}}
        tap("stop")
        until {rt.records.value.firstOrNull()?.game==true}
        tap("latest")
        until {exists("report")}
        ui.onNodeWithTag("note").performTextInput("Only local")
        tap("saveNote")
        until {rt.records.value.first().events.firstOrNull {it.manual}?.note=="Only local"}
    }
    @Test fun dragCardsAndRestore() {
        tap("nav_SETTINGS");tap("tool_BOARD")
        until {exists("drag_CONNECTION")}
        ui.waitForIdle()
        ui.onNodeWithTag("drag_CONNECTION").performTouchInput {
            swipe(center,center+Offset(0f,height*1.6f),durationMillis=700)
        }
        until {rt.config.value.board.order.first()==CardId.CONTROL}
        tap("restore")
        until {rt.config.value.board==Board()}
    }
    @Test fun boardHidesAndRestores() {
        rt.change {it.copy(board=it.board.copy(hidden=setOf(CardId.TRAFFIC)))}
        until {!exists("DOWNLOAD")}
        ui.activityRule.scenario.recreate()
        until {exists("start")}
        assertFalse(exists("DOWNLOAD"))
        rt.change {it.copy(board=Board())}
        until {exists("DOWNLOAD")}
    }
    @Test fun individualAndSurveyNoAutoProbe() {
        tap("nav_DIAGNOSTICS")
        val n=rt.records.value.firstOrNull()?.id
        tap("run_LOCAL")
        until {rt.records.value.firstOrNull()?.id!=n}
        assertEquals(Protocol.LOCAL,rt.records.value.first().method)
        tap("wifiSurvey")
        ui.waitForIdle()
        assertNull(rt.diagnostics.state.value.active)
        assertEquals(Mode.IDLE,rt.monitor.state.value.mode)
    }
    @Test fun privateCommandsAvoidDuplicateStart() {
        val ctx=rt.app
        ctx.command(START).send()
        until {rt.monitor.state.value.mode==Mode.RUNNING}
        val config=rt.monitor.state.value.config
        ctx.command(START).send()
        ui.waitForIdle()
        assertEquals(config,rt.monitor.state.value.config)
        ctx.command(STOP).send()
        until {rt.monitor.state.value.mode==Mode.IDLE}
    }
    @Test fun chartAndTwoRecords() {
        until {!rt.network.state.value.status.offline}
        repeat(2) {
            val id=rt.records.value.firstOrNull()?.id
            tap("start")
            until {rt.monitor.state.value.attempts>=1}
            tap("stop")
            until {rt.records.value.firstOrNull()?.id!=id}
            ui.waitForIdle()
        }
        tap("nav_HISTORY")
        tap("select")
        ui.waitForIdle()
        ui.onAllNodesWithTag("record")[0].performClick()
        ui.onAllNodesWithTag("record")[1].performClick()
        tap("compare")
        ui.waitForIdle()
        ui.onNodeWithText("P95").assertExists()
    }
}
