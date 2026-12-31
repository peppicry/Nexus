package app.nexus.core

import kotlin.math.abs
import kotlin.math.ceil

data class Stats(
    val count: Int, val success: Int, val timeouts: Int, val min: Double?, val mean: Double?,
    val max: Double?, val median: Double?, val p95: Double?, val jitter: Double?, val interruptions: Int,
    val rx: Long?, val tx: Long?, val spikes: Int, val current: Double?, val last: Issue?,
    val partial: Boolean
) {
    val failure get() = if (count > 0) 100.0 * (count - success) / count else null
    // Reliability of the selected probe only, never a throughput or ICMP score.
    val reliability get() = if (count < 5) null else 100.0 * success / count
}

/** Append only within one segment. Keep a sorted index so quantiles don't sort the plot at each tick. */
class Accumulator {
    private val values = ArrayList<Double>()
    private var sum = 0.0
    private var previous: Double? = null
    private var last: Issue? = null
    private var differences = 0.0
    private var pairs = 0
    private var count = 0
    private var timeouts = 0
    private var interruptions = 0
    private var rx: Long? = null
    private var tx: Long? = null
    private var spikes = 0
    private var partial = false
    private var segment: Int? = null
    fun accept(p: Point) {
        if (segment != p.segment) previous = null
        segment = p.segment
        p.traffic?.let { t ->
            t.rx?.let { rx = (rx ?: 0) + it }
            t.tx?.let { tx = (tx ?: 0) + it }
            if (t.rx == null || t.tx == null) partial = true
        }
        val error = p.issue ?: return
        if (error == Issue.OFFLINE) interruptions++
        if (error == Issue.RESET) { partial = true; return }
        if (error == Issue.TIMEOUT) timeouts++
        if (error.attempted) count++
        last = error
        val x = p.ms?.takeIf { error == Issue.OK && it.isFinite() && it >= 0 }
        if (x != null) {
            val pos = values.binarySearch(x)
            values.add(if (pos < 0) -pos-1 else pos,x)
            sum += x
            previous?.let {
                differences += abs(it - x)
                pairs++
                if (abs(it - x) >= 50) spikes++
            }
        }
        previous = x
    }
    fun stats(): Stats {
        val n = values.size
        return Stats(count,n,timeouts,values.firstOrNull(),if (n == 0) null else sum/n,
            values.lastOrNull(),if (n == 0) null else (values[(n-1)/2]+values[n/2])/2,
            if (n < 20) null else values[ceil(.95*n).toInt()-1],
            if (pairs == 0) null else differences/pairs,interruptions,rx,tx,spikes,previous,last,partial)
    }
}
fun List<Point>.summary() = Accumulator().also { forEach(it::accept) }.stats()
fun Record.stats(segment: Int) = points.filter { it.segment == segment }.summary()
