package app.nexus
import app.nexus.core.*
import app.nexus.data.*
import java.io.StringWriter
import org.junit.Assert.*
import org.junit.Test

class ProfileTest {
    @Test fun legacyPreferences() {
        val old="""{"motion":false,"host":"my.example","theme":"AMOLED","port":9443,"advanced":true}"""
        assertEquals(Options(theme=Theme.AMOLED,host="my.example",port=9443,motion=false,advanced=true), options(old))
    }
    @Test fun newPreferences() {
        val p=Options(board=Board(order=CardId.entries.reversed(),hidden=setOf(CardId.CHART),facts=emptySet(),
            colors=mapOf(Metric.LINK to 32),passive=false),gaming=Gaming(host="abc.com",interval=15),
            alerts=Alerts(true,setOf(AlarmRule.FAILURE),quiet=true),overlay=Overlay(true,x=30,lock=true),widget=Widget(color=123))
        assertEquals(p,options(p.encode()))
    }
    @Test fun manualNotesStayPrivate() {
        val r=Record(date=1,duration=25,host="private.example",port=443,method=Protocol.TCP,
            segments=listOf(Segment(1,setOf(Link.WIFI),"private-iface")),events=listOf(Mark(2,Event.LAG,1,"private-note")))
        listOf(true,false).forEach {
            val out=StringWriter()
            export(sequenceOf(r),Options(exportSamples=true),it,out)
            assertFalse(out.toString().contains(Regex("private-note|private-iface|private.example")))
            assertTrue(out.toString().contains("LAG"))
        }
    }
    @Test fun reorder() = assertEquals(listOf(2,3,1),listOf(1,2,3).relocate(0,2))
    @Test fun wifiGenerationNeedsStandard() {
        assertNull(Radio(5955).friendly())
        assertEquals("Wi-Fi 6E",Radio(5955,standard="802.11ax").friendly())
        assertEquals("Wi-Fi 7",Radio(5955,standard="802.11be").friendly())
    }
    @Test fun thresholdBoundaries() {
        assertEquals(listOf(4,3,2,1,null),listOf(-55,-67,-75,-76,null).map { strength(it,true) })
    }
}
