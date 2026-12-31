package app.nexus

import app.nexus.access.*
import app.nexus.core.*
import app.nexus.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.StringWriter

class PrivacyTest {
    private val r = Record(9,8,7,"private.example",8443,Protocol.TCP,
        listOf(Segment(1,setOf(Link.WIFI),"phone-secret")),listOf(Point(5,1,Issue.OK,1.0)),
        listOf(Probe(Protocol.DNS,Issue.OK,answers=listOf("192.0.2.78"),status=Status(servers=listOf("secret")))))
    private fun output(csv: Boolean,options: Options = Options()) = StringWriter().apply {
        export(sequenceOf(r),options,csv,this)
    }.toString()
    @Test fun jsonPrivate() = assertFalse(output(false).contains(Regex("private.example|192.0.2.78|secret|8443")))
    @Test fun csvPrivate() = assertFalse(output(true).contains(Regex("private.example|192.0.2.78|secret|8443")))
    @Test fun explicit() = assertTrue(output(true,Options(exportTarget=true)).contains("private.example"))
    @Test fun samplesOptIn() = assertTrue(output(false,Options(exportSamples=true)).contains("t_ms"))
    @Test fun defaultReport() = assertFalse(output(false).contains("t_ms"))
    @Test fun differentDestination() = assertFalse(r.comparable(r.copy(host="x")))
    @Test fun differentProtocol() = assertFalse(r.comparable(r.copy(method=Protocol.DNS)))
    @Test fun differentTimeout() = assertFalse(r.comparable(r.copy(timeout=2)))
    @Test fun preferences() {
        val p = Options(Theme.AMOLED,advanced=true,interval=10,port=8443)
        assertEquals(p,options(p.encode()))
    }
    private fun parse(op: Operation,vararg lines: String,rc: Int=0) = Parser(op).apply { lines.forEach(::accept) }.finish(rc)
    @Test fun denied() = assertEquals(Availability.DENIED,parse(Operation.WIFI,"Permission Denial: wifi").state)
    @Test fun missing() = assertEquals(Availability.MISSING,parse(Operation.ROUTE,rc=127).state)
    @Test fun empty() = assertEquals(Availability.UNCLEAR,parse(Operation.ROUTE6).state)
    @Test fun unexpected() = assertEquals(Availability.UNCLEAR,parse(Operation.STATS,"12345").state)
    @Test fun neverRetainRaw() {
        val a = parse(Operation.WIFI,"SSID: private.example, BSSID: 02:00:00:00:00:00, RSSI: -58, Frequency: 5200MHz")
        assertFalse(a.encode().contains("private.example")); assertFalse(a.encode().contains("02:00"))
        assertEquals("-58 dBm",a.fields["RSSI"])
    }
    @Test fun labelsOnly() = assertEquals(Availability.PARTIAL,parse(Operation.NETSTATS,"Active interfaces:").state)
    @Test fun badStatus() = assertTrue(parse(Operation.LINKS,"1: lo: <UP> mtu 1000 state UP",rc=1).fields.isEmpty())
    @Test fun route() = assertTrue(parse(Operation.ALL4,"default via 192.0.2.1 dev wlan0 table 4").fields.values.first().endsWith("192.0.2.1"))
    @Test fun statistics() {
        val result = parse(Operation.STATS,"1: lo: <UP> mtu 1000 state UP","RX: bytes packets errors dropped","  100 8 1 4")
        assertEquals("100 / 8 / 1 / 4",result.fields["lo RX"])
        assertEquals(result,Inspection.decode(result.encode()))
    }
    @Test fun identities() = assertEquals(listOf("ADB Shell","System","Root","UID"),listOf(2000,1000,0,50).map(::uidLabel))
}
