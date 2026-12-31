package app.nexus.core

import java.net.IDN
import java.util.Locale

enum class Theme { SYSTEM, LIGHT, DARK, AMOLED }
enum class Protocol { TCP, DNS, HTTPS, LOCAL }
enum class Link { WIFI, CELL, ETHERNET, VPN, OTHER, OFFLINE }
enum class Issue {
    OK, DNS, TCP, REFUSED, TIMEOUT, CERTIFICATE, TLS, HTTP, OFFLINE, PORTAL, CANCELLED,
    UNKNOWN, CHANGED, POLICY, PAUSED, GAP, UNVALIDATED, NO_ROUTE, RESET, LITERAL;
    val attempted get() = this in setOf(OK, DNS, TCP, REFUSED, TIMEOUT, CERTIFICATE, TLS, HTTP, NO_ROUTE)
}

const val DEFAULT_HOST = "example.com"
const val BLUE = 0x185EF5
data class Options(
    val theme: Theme = Theme.SYSTEM, val dynamic: Boolean = false, val accent: Int = BLUE,
    val motion: Boolean = true, val haptics: Boolean = true, val dots: Boolean = true,
    val refresh: Int = 1, val interval: Int = 5, val timeout: Int = 5,
    val host: String = DEFAULT_HOST, val port: Int = 443, val protocol: Protocol = Protocol.TCP,
    val duration: Int = 30, val limit: Int = 360, val mobile: Boolean = false,
    val background: Boolean = false, val advanced: Boolean = false, val retention: Int = 30,
    val exportTarget: Boolean = false, val exportSamples: Boolean = false,
    val board: Board = Board(), val gaming: Gaming = Gaming(), val alerts: Alerts = Alerts(),
    val overlay: Overlay = Overlay(), val widget: Widget = Widget()
)

fun normalizeHost(value: String): String? = runCatching {
    val name = IDN.toASCII(value.trim(), IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT)
    require(name.length in 1..253 && name.split('.').all { it.isNotEmpty() && it.length <= 63 })
    require(name.matches(Regex("[a-z0-9.-]+")))
    if (name.all { it.isDigit() || it == '.' }) require(isIPv4(name))
    name
}.getOrNull()
fun isIPv4(value: String) = value.split('.').let { parts ->
    parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 && it.toInt().toString() == it }
}

data class Radio(
    val mhz: Int? = null, val rssi: Int? = null, val standard: String? = null,
    val speed: Int? = null, val tx: Int? = null, val rx: Int? = null, val width: String? = null
)
data class Status(
    val links: Set<Link> = setOf(Link.OFFLINE), val iface: String? = null,
    val validated: Boolean? = null, val captive: Boolean? = null, val metered: Boolean? = null,
    val v4: Boolean? = null, val v6: Boolean? = null, val privateDns: Boolean? = null,
    val mtu: Int? = null, val downstream: Int? = null, val upstream: Int? = null,
    val radio: Radio? = null, val technology: String? = null, val cellDbm: Int? = null,
    val gateways: List<String> = emptyList(), val servers: List<String> = emptyList(),
    val routes: List<String> = emptyList(), val airplane: Boolean? = null
) {
    val offline get() = Link.OFFLINE in links
    val needsConsent get() = links.none { it == Link.WIFI || it == Link.ETHERNET } ||
        Link.CELL in links || Link.VPN in links || metered != false
    fun block(mobile: Boolean): Issue? = when {
        offline -> Issue.OFFLINE
        captive == true -> Issue.PORTAL
        !mobile && needsConsent -> Issue.POLICY
        else -> null
    }
}
fun channel(f: Int) = when {
    f == 2484 -> 14
    f in 2412..2472 && (f - 2407) % 5 == 0 -> (f - 2407) / 5
    f in 4910..4980 && f % 5 == 0 -> (f - 4000) / 5
    f in 5005..5895 && f % 5 == 0 -> (f - 5000) / 5
    f == 5935 -> 2
    f in 5955..7115 && f % 5 == 0 -> (f - 5950) / 5
    f in 58320..70200 && (f - 56160) % 2160 == 0 -> (f - 56160) / 2160
    else -> null
}
fun band(f: Int): Double? = when (f) {
    in 2400..2500 -> 2.4
    in 4900..5924 -> 5.0
    in 5925..7125 -> 6.0
    in 57000..71000 -> 60.0
    else -> null
}

data class Probe(
    val method: Protocol, val issue: Issue, val dns: Double? = null, val tcp: Double? = null,
    val tls: Double? = null, val first: Double? = null, val total: Double? = null,
    val code: Int? = null, val v4: Int? = null, val v6: Int? = null,
    val resolver: String? = null, val answers: List<String> = emptyList(), val status: Status? = null
) {
    val latency get() = if (issue != Issue.OK) null else when (method) {
        Protocol.TCP -> tcp
        Protocol.DNS -> dns
        Protocol.HTTPS -> total
        Protocol.LOCAL -> null
    }
}
data class Counter(val at: Long, val rx: Long, val tx: Long)
data class Traffic(val down: Double? = null, val up: Double? = null, val rx: Long? = null, val tx: Long? = null)
fun rate(before: Counter?, now: Counter): Traffic {
    if (before == null || before.at >= now.at) return Traffic()
    fun delta(a: Long,b: Long) = if (a < 0 || b < a) null else b - a
    val rx = delta(before.rx,now.rx)
    val tx = delta(before.tx,now.tx)
    val factor = .008 / (now.at - before.at) // bytes per ms to decimal megabits per second
    return Traffic(rx?.times(factor),tx?.times(factor),rx,tx)
}

data class Point(val at: Long, val segment: Int, val issue: Issue? = null,
                 val ms: Double? = null, val traffic: Traffic? = null, val signal: Int? = null)
data class Segment(val id: Int, val links: Set<Link>, val iface: String?)
data class Record(
    val id: Long = 0, val date: Long, val duration: Long, val host: String, val port: Int,
    val method: Protocol, val segments: List<Segment>, val points: List<Point> = emptyList(),
    val diagnostics: List<Probe> = emptyList(), val interval: Int = 0, val timeout: Int = 0,
    val diagnostic: Boolean = false, val game: Boolean = false, val interrupted: Boolean = false,
    val events: List<Mark> = emptyList(), val preview: Preview? = null, val refresh: Int? = null,
    val fullTest: Boolean = false, val validation: Boolean? = null, val standard: String? = null, val frequency: Int? = null
) {
    val links get() = segments.flatMap { it.links }.toSet()
    fun comparable(other: Record) = !diagnostic && !other.diagnostic && method == other.method &&
        host == other.host && (port == other.port || method == Protocol.DNS) &&
        interval == other.interval && timeout == other.timeout
}
