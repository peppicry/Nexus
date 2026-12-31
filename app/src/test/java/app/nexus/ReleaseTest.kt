package app.nexus

import app.nexus.net.*
import app.nexus.core.*
import org.junit.Assert.*
import org.junit.Test

class ReleaseTest {
    private fun tag(value:String) = releaseResult("0.2.1",200,"""{"tag_name":"$value"}""")
    @Test fun recognizesVPrefix() = assertEquals(ReleaseState.CURRENT,tag("v0.2.1").state)
    @Test fun numericOrder() = assertEquals(ReleaseResult(ReleaseState.NEWER,"0.10.0"),tag("0.10.0"))
    @Test fun patch() = assertEquals(ReleaseState.NEWER,tag("v0.2.10").state)
    @Test fun localAhead() = assertEquals(ReleaseState.AHEAD,tag("v0.1.99").state)
    @Test fun noReleaseIsNotCurrent() = assertEquals(ReleaseState.UNPUBLISHED,releaseResult("0.2.1",404).state)
    @Test fun beta() = assertEquals(ReleaseState.UNPUBLISHED,releaseResult("0.2.1",200,"""{"tag_name":"9.0.0","prerelease":true}""").state)
    @Test fun draft() = assertEquals(ReleaseState.UNPUBLISHED,releaseResult("0.2.1",200,"""{"draft":true}""").state)
    @Test fun unrelatedTag() = assertEquals(ReleaseState.UNKNOWN,tag("nightly").state)
    @Test fun badJson() = assertEquals(ReleaseState.ERROR,releaseResult("0.2.1",200,"oops").state)
    @Test fun noRedirect() = assertEquals(ReleaseState.ERROR,releaseResult("0.2.1",302).state)
    @Test fun throttled() = assertEquals(ReleaseState.BUSY,releaseResult("0.2.1",429).state)
    @Test fun policy() {
        assertEquals(Issue.OFFLINE,Status().releaseBlock(true)?.blocked)
        val wifi=Status(setOf(Link.WIFI),metered=false)
        assertNull(wifi.releaseBlock(false))
        assertEquals(Issue.PORTAL,wifi.copy(captive=true).releaseBlock(true)?.blocked)
        assertEquals(Issue.POLICY,wifi.copy(metered=true).releaseBlock(false)?.blocked)
    }
    @Test fun linksAreFixed() {
        assertEquals("https://github.com/peppicry/Nexus/releases",RELEASES)
        assertNull(tag("https://unrelated.invalid/").version)
    }
}
