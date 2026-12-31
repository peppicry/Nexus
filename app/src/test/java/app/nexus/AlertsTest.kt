package app.nexus
import app.nexus.core.*
import org.junit.Assert.*
import org.junit.Test

class AlertsTest {
    private val engine=AlertEngine()
    private val wifi=Status(setOf(Link.WIFI),validated=true)
    private val enabled=Alerts(true,minimum=2,seconds=1,cooldown=10)
    private fun sample(t:Long,n:Double?)=engine.evaluate(enabled,t,wifi,
        Point(t,0,if(n==null) Issue.TIMEOUT else Issue.OK,n),true)
    @Test fun noRepeatedAlerts() {
        assertTrue(sample(0,200.0).isEmpty())
        assertEquals(listOf(AlarmRule.LATENCY),sample(1000,200.0))
        assertTrue(sample(15000,200.0).isEmpty())
    }
    @Test fun cooldown() {
        sample(0,200.0); sample(1000,200.0); sample(2000,140.0); sample(3000,151.0)
        assertTrue(sample(4000,160.0).isEmpty())
    }
    @Test fun failureWindow() {
        sample(0,null);sample(500,null)
        assertTrue(AlarmRule.FAILURE in sample(1500,null))
    }
    @Test fun lostAndBack() {
        fun tick(t:Long,s:Status)=engine.evaluate(enabled,t,s,null,null)
        tick(0,Status());assertEquals(listOf(AlarmRule.LOST),tick(1000,Status()))
        tick(2000,wifi);assertEquals(listOf(AlarmRule.BACK),tick(3000,wifi))
    }
    @Test fun requiresPreviouslyGranted() {
        fun tick(t:Long,s:Boolean)=engine.evaluate(enabled,t,wifi,null,s)
        tick(0,false);assertTrue(tick(1000,false).isEmpty());tick(2000,true);tick(3000,false)
        assertEquals(listOf(AlarmRule.ACCESS),tick(4000,false))
    }
    @Test fun quietHours() {
        val p=Alerts(quiet=true)
        assertTrue(p.muted(23));assertTrue(p.muted(5));assertFalse(p.muted(7))
    }
    @Test fun noAlertsByDefault() {
        repeat(30) {assertTrue(engine.evaluate(Alerts(),it*1000L,Status(),null,null).isEmpty())}
    }
    @Test fun mobileChange() {
        engine.evaluate(enabled,0,wifi,null,null)
        val mobile=Status(setOf(Link.CELL),validated=true)
        engine.evaluate(enabled,1000,mobile,null,null)
        assertEquals(listOf(AlarmRule.MOBILE),engine.evaluate(enabled,2000,mobile,null,null))
    }
}
