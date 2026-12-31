@file:Suppress("DEPRECATION")
package app.nexus

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nexus.core.*
import app.nexus.data.Preferences
import app.nexus.session.Mode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class RefinementTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    private val rt get()=(ui.activity.application as Nexus).runtime
    private fun until(f:()->Boolean)=ui.waitUntil(25000,f)
    private fun exists(id:String)=ui.onAllNodesWithTag(id).fetchSemanticsNodes(atLeastOneRootRequired=false).isNotEmpty()
    private fun tap(id:String) {
        until {exists(id)}
        ui.onNodeWithTag(id).performSemanticsAction(SemanticsActions.OnClick)
        ui.waitForIdle()
    }
    private val args get()=InstrumentationRegistry.getArguments()

    @Test fun clearHistorySearch() {
        tap("nav_HISTORY")
        until {exists("historySearch")}
        ui.onNodeWithTag("historySearch").performTextReplacement("no-such-record.invalid")
        ui.onNodeWithContentDescription(ui.activity.getString(R.string.clear_search)).performClick()
        ui.onNodeWithTag("historySearch").assertTextContains("")
        tap("filters")
        ui.onNodeWithText(ui.activity.getString(R.string.sort)).assertExists()
        ui.onNodeWithText(ui.activity.getString(R.string.clear_filters)).performClick()
        assertEquals(Mode.IDLE,rt.monitor.state.value.mode)
    }

    @Test fun probeHeadingOpensSettingsWithoutStarting() {
        tap("probeSettings")
        until {exists("host")}
        ui.onNodeWithTag("host").assertTextContains(rt.config.value.host)
        assertEquals(Mode.IDLE,rt.monitor.state.value.mode)
        assertNull(rt.diagnostics.state.value.active)
    }

    @Test fun noAutomaticCheckOnSettings() {
        tap("nav_SETTINGS")
        ui.onNodeWithTag("update").performScrollTo().assertIsDisplayed().assertIsEnabled()
        ui.onNodeWithTag("updateResult").assertDoesNotExist()
        ui.onNodeWithTag("viewRelease").assertDoesNotExist()
        tap("nav_MONITOR")
        ui.onNodeWithTag("hero").assertIsDisplayed()
    }

    // Only on a dedicated test instance. No screenshots or GitHub traffic in the default suite.
    private fun capture(name:String) {
        if(args.getString("capture")!="yes") return
        ui.waitForIdle()
        Thread.sleep(500)
        val shot=checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        try {
            File(ui.activity.getExternalFilesDir(null),"nexus-021-$name.png").outputStream().use {
                check(shot.compress(Bitmap.CompressFormat.PNG,100,it))
            }
        } finally {shot.recycle()}
    }

    @Test fun manualReleaseCheck() {
        Assume.assumeTrue(args.getString("github")=="yes")
        tap("nav_SETTINGS")
        ui.onNodeWithTag("update").performScrollTo().performClick()
        until {exists("updateResult")}
        until {ui.onNodeWithTag("updateResult").isDisplayed()}
        ui.onNodeWithTag("updateResult").assertIsDisplayed()
        ui.onNodeWithTag("update").assertIsEnabled()
        if(args.getString("unpublished")=="yes") {
            ui.onNodeWithText(ui.activity.getString(R.string.update_unpublished)).assertExists()
            ui.onNodeWithTag("viewRelease").assertDoesNotExist()
        }
        assertEquals(Mode.IDLE,rt.monitor.state.value.mode)
        capture("atualizacao")
    }

    @Test fun reviewLayout() {
        Assume.assumeTrue(args.getString("capture")=="yes")
        val saved=runBlocking {Preferences(rt.app).flow.first()}
        val chosen=saved.copy(theme=Theme.valueOf(args.getString("theme","LIGHT")),
            motion=args.getString("motion")!="off",dynamic=args.getString("dynamic")=="yes")
        try {
            rt.change {chosen}
            until {rt.config.value==chosen && exists("hero")}
            ui.onNodeWithTag("hero").assertIsDisplayed()
            if(args.getString("split")=="yes") {
                ui.onNodeWithTag("start").assertIsDisplayed()
                ui.onNodeWithTag("games").assertIsDisplayed()
                ui.onNodeWithTag("floating").assertIsDisplayed()
            }
            capture("monitor")
            tap("hero")
            capture("conexao")
            tap("hero")
            tap("nav_DIAGNOSTICS")
            ui.onNodeWithTag("full").assertExists()
            if(args.getString("probe")=="yes") {
                val last=rt.records.value.firstOrNull()?.id
                tap("full")
                until {rt.records.value.firstOrNull()?.id!=last && rt.diagnostics.state.value.active==null}
            }
            capture("diagnostico")
            tap("nav_HISTORY")
            ui.onNodeWithTag("historySearch").assertIsDisplayed()
            capture("historico")
            tap("nav_SETTINGS")
            ui.onNodeWithTag("theme").assertExists()
            capture("configuracoes")
            if(args.getString("probe")=="yes") {
                tap("nav_MONITOR")
                ui.runOnIdle {rt.monitor.start(chosen.copy(interval=1))}
                until {rt.monitor.state.value.stats.success>=6}
                capture("ativo")
                tap("pause")
                until {rt.monitor.state.value.mode==Mode.PAUSED}
                capture("pausa")
                tap("resume")
                until {rt.monitor.state.value.mode==Mode.RUNNING}
                until {rt.monitor.state.value.traffic!=null && rt.monitor.state.value.stats.success>=9}
                ui.onNodeWithTag("chart").performScrollTo()
                capture("grafico")
                val id=rt.records.value.firstOrNull()?.id
                tap("stop")
                until {rt.records.value.firstOrNull()?.id!=id}
                tap("latest")
                until {exists("report")}
                capture("relatorio")
                tap("metricMenu")
                tap("trace_DOWNLOAD")
                ui.onNodeWithTag("metricMenu").assertTextContains(ui.activity.getString(R.string.download))
            }
        } finally {
            if(args.getString("probe")=="yes") ui.runOnIdle {rt.monitor.stop(true);rt.diagnostics.cancel(true)}
            rt.change {saved}
            until {rt.config.value==saved}
        }
    }
}
