package app.nexus
import app.nexus.core.*
import org.junit.Assert.*
import org.junit.Test

class SeriesTest {
    private val rows=listOf(Point(1,0,Issue.OK,15.0),Point(2,0,traffic=Traffic()),Point(3,0,Issue.OK,22.0),
        Point(4,0,Issue.TIMEOUT),Point(5,0,Issue.OK,18.0),Point(6,1,Issue.OK,12.0))
    @Test fun brokenPairs() = assertEquals(listOf(null,7.0,null,null,null),series(rows,Metric.JITTER).map {it.value})
    @Test fun attempts() = assertEquals(listOf(0.0,0.0,1.0,0.0,0.0),series(rows,Metric.FAILURE).map {it.value})
    @Test fun noTraffic() = assertNull(series(rows,Metric.UPLOAD).single().value)
    @Test fun longGraph() {
        val a=List(12000) { Sample(it.toLong(),when(it){99->null;515->999.0;else->1.0},it/6000) }
        val b=a.envelope(400)
        assertTrue(b.size<1700);assertTrue(a[99] in b);assertTrue(a[515] in b)
        assertEquals(b.sortedBy {it.at},b)
        assertEquals(12000,a.size)
    }
    @Test fun baseline() {assertNull(relative(0.0,14.0));assertEquals(-50.0,relative(20.0,10.0)!!,0.0)}
    @Test fun episodesNeedData() {assertTrue(rows.take(3).episodes().isEmpty());assertEquals(1,rows.episodes().first().failures)}
    @Test fun resetTrafficOnly() { assertTrue(series(listOf(Point(1,0,Issue.RESET)),Metric.LATENCY).isEmpty()) }
}
