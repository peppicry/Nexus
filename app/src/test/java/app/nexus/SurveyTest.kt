package app.nexus
import app.nexus.core.*
import app.nexus.net.*
import org.junit.Assert.*
import org.junit.Test
class SurveyTest {
    private fun ap(f:Int,w:Int?=20)=AccessPoint(null,Radio(f),null,1,listOf(f),w)
    @Test fun overlapInsideWidth()=assertEquals(true,ap(2412).overlaps(ap(2422)))
    @Test fun adjacent()=assertEquals(false,ap(5180).overlaps(ap(5200)))
    @Test fun unknown()=assertNull(ap(5180).overlaps(ap(5200,null)))
    @Test fun unknownStandard()=assertNull(wifiStandard(77))
    @Test fun six()=assertEquals(1,channel(5955))
}
