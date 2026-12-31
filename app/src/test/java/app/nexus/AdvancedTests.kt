package app.nexus

import app.nexus.core.*
import app.nexus.data.*
import app.nexus.access.*
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONArray
import java.io.StringWriter

class AdvancedTests {
    private val items=listOf(Point(0,0,Issue.OK,20.0),Point(1,0,Issue.CHANGED),Point(2,1,Issue.OK,100.0))
    private val r=Record(date=1,duration=15,host="local.example",port=3000,method=Protocol.TCP,
        segments=listOf(Segment(0,setOf(Link.WIFI),"wl"),Segment(1,setOf(Link.CELL),"rmnet")),
        points=items,diagnostics=listOf(Probe(Protocol.DNS,Issue.OK,answers=listOf("2001:db8::1"),
            status=Status(servers=listOf("192.0.2.1"),gateways=listOf("10.0.0.1"),routes=listOf("sensitive")))))
    @Test fun separation() {
        assertEquals(20.0,r.stats(0).mean)
        assertEquals(100.0,r.stats(1).mean)
    }
    @Test fun exportSegments() {
        val json=StringWriter().apply { export(sequenceOf(r),Options(exportSamples=true),false,this) }.toString()
        assertFalse(json.contains(Regex("local.example|2001:db8|192.0.2|10.0.0|sensitive|rmnet")))
        val report=JSONArray(json).getJSONObject(0)
        assertEquals(2,report.getJSONArray("segments").length())
        assertEquals(3,report.getJSONArray("samples").length())
    }
    @Test fun permissionIsNotGrant() = assertFalse(Access(installed=true,connected=true).granted)
    @Test fun managerAbsent() = assertFalse(Access().connected)
    @Test fun serviceStopped() = assertFalse(Access(installed=true).connected)
    @Test fun unknownRadio() = assertNull(band(22))
    @Test fun unmeteredEthernet() = assertNull(Status(setOf(Link.ETHERNET),metered=false).block(false))
    @Test fun mixedTransport() = assertEquals(Issue.POLICY,Status(setOf(Link.WIFI,Link.CELL),metered=false).block(false))
    @Test fun stripsRedactedInfo() {
        val parser=Parser(Operation.WIFI)
        parser.accept("WifiInfo SSID: private, BSSID: FE:DC:BA:98:76:54, RSSI: -127, Frequency: -1")
        assertTrue(parser.finish(0).fields.isEmpty())
    }
    @Test fun bytesAfterReset() {
        val p=Counter(0,100,100)
        val q=Counter(1000,10,110)
        val t=Counter(2000,12,120)
        val s=listOf(Point(1,0,Issue.RESET,traffic=rate(p,q)),Point(2,0,traffic=rate(q,t))).summary()
        assertEquals(2L,s.rx);assertEquals(20L,s.tx);assertTrue(s.partial)
    }
    @Test fun longGraph() {
        val points=List(12000) { Point(it.toLong(),0,if(it%4==0) Issue.OK else null,if(it%4==0) 30.0 else null) }
        assertEquals(0.0,points.summary().jitter)
        assertEquals(3000,points.summary().success)
    }
    @Test fun joinedWifiUnits() {
        val parser=Parser(Operation.WIFI)
        parser.accept("Wi-Fi standard: 11be, RSSI: -61, Link speed: 500Mbps, Tx Link speed: 100Mbps, Max Supported Tx Link speed: 2400Mbps, Rx Link speed: 700Mbps, Frequency: 5180MHz")
        val item=parser.finish(0)
        assertEquals(Availability.READY,item.state)
        assertEquals("802.11be",item.fields["Wi-Fi standard"])
        assertEquals("5180 MHz",item.fields["Frequency"])
        assertEquals("100 Mbit/s",item.fields["Tx Link speed"])
        assertEquals("700 Mbit/s",item.fields["Rx Link speed"])
    }
    @Test fun neverSubstituteMaximumSpeed() {
        val parser=Parser(Operation.WIFI)
        parser.accept("RSSI: -53, Frequency: 2472MHz, Max Supported Tx Link speed: 1200Mbps")
        assertNull(parser.finish(0).fields["Tx Link speed"])
    }
    @Test fun numericHost() {
        assertEquals("192.0.2.1",normalizeHost("192.0.2.1"))
        assertNull(normalizeHost("999.9.9.9"))
    }
}
