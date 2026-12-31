package app.nexus.core

import kotlin.math.abs

data class Sample(val at:Long,val value:Double?,val segment:Int,val reason:Issue?=null)
fun series(data:List<Point>,m:Metric):List<Sample> = buildList {
    var previous:Double?=null
    var segment=-1
    val traffic=m==Metric.DOWNLOAD || m==Metric.UPLOAD
    for(p in data) {
        val changed=p.segment!=segment
        if(changed) previous=null
        segment=p.segment
        val stop=p.issue==Issue.GAP || p.issue==Issue.PAUSED || p.issue==Issue.CHANGED
        if(traffic && p.traffic==null && !stop) continue
        if((m==Metric.LATENCY || m==Metric.JITTER || m==Metric.FAILURE || m==Metric.PLOT) &&
            (p.issue==null || p.issue==Issue.RESET)) continue
        val ms=p.ms?.takeIf {p.issue==Issue.OK}
        val v=if(stop) null else when(m) {
            Metric.LATENCY,Metric.PLOT -> ms
            Metric.JITTER -> if(ms!=null) previous?.let {abs(it-ms)} else null
            Metric.FAILURE -> when {p.issue==Issue.OK -> 0.0; p.issue?.attempted==true -> 1.0;else -> null}
            Metric.DOWNLOAD -> p.traffic?.down
            Metric.UPLOAD -> p.traffic?.up
            Metric.SIGNAL -> p.signal?.toDouble()
            Metric.LINK -> segment+1.0
            Metric.DURATION -> p.at/1000.0
        }
        add(Sample(p.at,v?.takeIf {it.isFinite()},segment,p.issue))
        previous=ms
    }
}
// Compress only the drawing. Keep both extremes and boundaries in time order, even within one pixel.
fun List<Sample>.envelope(columns:Int):List<Sample> {
    if(size<=columns*3 || columns<=0) return this
    val stride=(size+columns-1)/columns
    return buildList {
        var i=0
        while(i<this@envelope.size) {
            val first=this@envelope[i]
            if(first.value==null) { add(first);i++;continue }
            var low=i;var high=i;val start=i
            while(i<this@envelope.size && i-start<stride) {
                val row=this@envelope[i]
                val v=row.value ?: break
                if(row.segment!=first.segment) break
                if(v<this@envelope[low].value!!) low=i
                if(v>this@envelope[high].value!!) high=i
                i++
            }
            add(first)
            if(minOf(low,high)>start) add(this@envelope[minOf(low,high)])
            if(maxOf(low,high)>start) add(this@envelope[maxOf(low,high)])
            if(i-1>maxOf(low,high)) add(this@envelope[i-1])
        }
    }
}
fun Metric.partner()=when(this) {
    Metric.LATENCY -> Metric.JITTER;Metric.JITTER -> Metric.LATENCY
    Metric.DOWNLOAD -> Metric.UPLOAD;Metric.UPLOAD -> Metric.DOWNLOAD
    else -> null
}
fun relative(left:Double?,right:Double?)=if(left==null || right==null || left<=0) null else (right-left)*100/left
fun Record.window(mark:Mark,seconds:Int) = points.filter { abs(it.at-mark.at)<=seconds*1000L }
data class Episode(val start:Long,val end:Long,val n:Int,val failures:Int,val peak:Double?)
fun List<Point>.episodes():List<Episode> = asSequence().filter { it.issue?.attempted==true }
    .groupBy { it.segment to it.at/30000 }.values.mapNotNull { rows ->
        if(rows.size<3) null else Episode(rows.first().at,rows.last().at,rows.size,rows.count { it.issue!=Issue.OK },
            rows.mapNotNull {it.ms}.maxOrNull())
    }.sortedWith(compareByDescending<Episode> { it.failures.toDouble()/it.n }.thenByDescending {it.peak}).take(3)
