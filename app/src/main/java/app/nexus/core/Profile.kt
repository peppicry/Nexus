package app.nexus.core

enum class Metric { LATENCY, JITTER, FAILURE, DOWNLOAD, UPLOAD, SIGNAL, LINK, DURATION, PLOT }
val traces = Metric.entries.take(7)
val essentials = setOf(Metric.LATENCY, Metric.JITTER, Metric.FAILURE)
enum class CardId { CONNECTION, CONTROL, TRAFFIC, CHART, STATS, NETWORK }
enum class Fact { SIGNAL, BAND, STANDARD, IP, DNS, METERED }
enum class Style { MINIMAL, COMPACT, DETAIL }
data class Board(
    val order: List<CardId> = CardId.entries.toList(), val hidden: Set<CardId> = emptySet(),
    val favorites: Set<Metric> = essentials, val primary: Metric = Metric.LATENCY,
    val facts: Set<Fact> = Fact.entries.toSet(), val colors: Map<Metric,Int> = emptyMap(),
    val tall: Boolean = false, val stacked: Boolean = false, val passive: Boolean = true
)
data class Gaming(val host:String=DEFAULT_HOST, val port:Int=443, val interval:Int=5,
                  val metrics:Set<Metric> = essentials+Metric.SIGNAL, val protocol:Protocol=Protocol.TCP)
data class Overlay(
    val enabled:Boolean=false, val style:Style=Style.COMPACT, val metrics:Set<Metric> = essentials+Metric.PLOT,
    val x:Int=5, val y:Int=15, val lock:Boolean=false, val vertical:Boolean=false, val size:Int=100,
    val opacity:Int=90, val font:Int=14, val fg:Int=0xE2F8FF, val bg:Int=0x101D35,
    val radius:Int=20, val period:Int=2
)
data class Widget(val metrics:Set<Metric> = Metric.entries.toSet(),val color:Int=0x132744, val period:Int=30)
enum class AlarmRule { LATENCY, JITTER, FAILURE, LOST, BACK, MOBILE, WIFI, WEAK, ACCESS, INTERRUPTED }
data class Alerts(
    val enabled:Boolean=false, val selected:Set<AlarmRule> = AlarmRule.entries.toSet(),
    val latency:Int=150, val jitter:Int=40, val failure:Int=15, val weak:Int=-75,
    val seconds:Int=5, val minimum:Int=3, val cooldown:Int=120, val sound:Boolean=false,
    val vibrate:Boolean=false, val quiet:Boolean=false, val from:Int=22, val to:Int=7, val log:Boolean=true
) {
    fun muted(hour:Int) = quiet && if(from<to) hour in from until to else hour>=from || hour<to
}
enum class Event { FREEZE, LAG, DROP, SLOW, CUSTOM, WIFI_LINK, ACCESS_LOST, ACCESS_BACK, ALARM, INTERRUPTED, RECOVERY }
data class Mark(val at:Long, val type:Event, val segment:Int, val note:String="", val rule:AlarmRule?=null,
    val signal:Int?=null, val latency:Double?=null, val jitter:Double?=null, val failure:Double?=null,
    val down:Double?=null, val up:Double?=null, val valid:Boolean?=null, val mhz:Int?=null,
    val epoch:Long?=null) {
    val manual get() = type.ordinal<=Event.CUSTOM.ordinal
}
data class Preview(val attempts:Int, val success:Int, val mean:Double?, val interruptions:Int,
                   val samples:List<Point>, val last:Issue?)
fun Record.makePreview():Preview {
    val st=points.summary()
    // A contiguous tail retains failures and gaps instead of connecting decimated points.
    val tail=points.takeLastWhile { it.segment==points.last().segment }.filter { it.issue!=null && it.issue!=Issue.RESET }.takeLast(32)
    return Preview(st.count,st.success,st.mean,st.interruptions,tail,st.last)
}
val Status.dbm get()=radio?.rssi ?: cellDbm
fun Radio.friendly():String? = when(standard) {
    "802.11n" -> "Wi-Fi 4"
    "802.11ac" -> "Wi-Fi 5"
    "802.11ax" -> if(mhz?.let(::band)==6.0) "Wi-Fi 6E" else "Wi-Fi 6"
    "802.11be" -> "Wi-Fi 7"
    else -> standard
}
fun strength(db:Int?,wifi:Boolean):Int? {
    if(db==null) return null
    val cut=if(wifi) listOf(-55,-67,-75) else listOf(-85,-95,-105)
    return 1+cut.count { db>=it }
}
fun <T> List<T>.relocate(from:Int,to:Int):List<T> = toMutableList().apply {
    if(from in indices && to in indices) add(to,removeAt(from))
}
fun <T> Set<T>.toggle(value:T) = if(value in this) this-value else this+value
fun <T> Set<T>.toggleOne(value:T) = toggle(value).ifEmpty { this }
