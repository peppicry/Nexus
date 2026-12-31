package app.nexus.access

import org.json.JSONObject

enum class Operation(val command: String) {
    WIFI("cmd wifi status"), LINKS("ip link"), ADDR("ip addr"), ROUTE("ip route"),
    ROUTE6("ip -6 route"), STATS("ip -s link"), ALL4("ip route show table all"),
    ALL6("ip -6 route show table all"), CONNECTIVITY("dumpsys connectivity"),
    NETSTATS("dumpsys netstats"), WIFI_DUMP("dumpsys wifi")
}
enum class Availability { READY, PARTIAL, MISSING, DENIED, UNTESTED, UNCLEAR, DISCONNECTED, TIMEOUT }
data class Inspection(val state: Availability, val code: Int? = null, val fields: Map<String,String> = emptyMap()) {
    fun encode() = JSONObject().put("state",state.name).put("code",code).put("fields",JSONObject(fields)).toString()
    companion object {
        fun decode(text: String): Inspection = with(JSONObject(text)) {
            val obj = getJSONObject("fields")
            Inspection(Availability.valueOf(getString("state")),if (has("code")) getInt("code") else null,
                obj.keys().asSequence().associateWith { obj.getString(it) })
        }
    }
}

private val headline = Regex("""^\d+: ([a-zA-Z0-9._-]{1,24})(@[^:]+)?: <([^>]*)>.*?mtu (\d+).*?(?:state (\w+)|$)""")
private val direction = Regex("""^\s*(RX|TX):\s+bytes\s+packets\s+errors\s+dropped""")
private val counters = Regex("""^\s*(\d+)\s+(\d+)\s+(\d+)\s+(\d+)\b""")
private val device = Regex("""\bdev ([a-zA-Z0-9._-]{1,24})(?: |$)""")
private val route = Regex("""^(?:local |broadcast |unicast |multicast )?(default|[a-fA-F0-9:.]+(?:/\d+)?)(?: via ([a-fA-F0-9:.]+))? dev """)
private val denied = Regex("""^(permission denial|permission denied|securityexception|java.lang.securityexception|.*: operation not permitted)""", RegexOption.IGNORE_CASE)
private val wifiFields = mapOf("RSSI" to "dBm","Frequency" to "MHz","Tx Link speed" to "Mbit/s",
    "Rx Link speed" to "Mbit/s","Wi-Fi standard" to "", "Link speed" to "Mbit/s").mapValues { (label,unit) ->
    // Match whole field names. In particular "Max Supported Tx Link speed" is not "Tx Link speed".
    val value = when (unit) {
        "MHz" -> """(\d{4,5})(?:\s*MHz)?"""
        "Mbit/s" -> """(\d+)(?:\s*(?:Mbps|Mbit/s))?"""
        "dBm" -> """(-\d+)(?:\s*dBm)?"""
        else -> """((?:802\.)?11(?:a|b|g|n|ac|ax|ad|be|bn)|[1-9]\d?)"""
    }
    Regex("""(?:^|[,;]\s*)${Regex.escape(label)}:\s*$value(?=\s*(?:[,;\]]|$))""") to unit
}

/** Single-pass parser. Keep only the allowlisted measurements, never the source lines. */
class Parser(private val op: Operation) {
    private val fields = linkedMapOf<String,String>()
    private var iface = ""
    private var next: String? = null
    private var deniedAccess = false
    private var partial = false
    private var rows = 0
    private var wifiSection = false
    fun accept(line: String) {
        if (fields.size >= 160 || line.length > 32768) { partial = true; return }
        if (line.length < 400 && denied.containsMatchIn(line.trimStart())) { deniedAccess = true; return }
        when (op) {
            Operation.WIFI -> if ("RSSI:" in line && "Frequency:" in line) {
                for ((name,item) in wifiFields) {
                    val value = item.first.find(line)?.groupValues?.get(1) ?: continue
                    if (name == "Wi-Fi standard") {
                        fields[name] = if (value.startsWith("11") && value.last().isLetter()) "802.$value" else value
                        continue
                    }
                    val number = value.toIntOrNull() ?: continue
                    if (if (name == "RSSI") number in -126..-1 else number > 0) fields[name] = "$number ${item.second}".trim()
                }
            }
            Operation.LINKS, Operation.STATS, Operation.ADDR -> {
                val match = headline.find(line)
                if (match != null) {
                    iface = match.groupValues[1]
                    next = null
                    if (op == Operation.LINKS) {
                        val state = match.groupValues[5].takeIf { it in listOf("UP","DOWN","UNKNOWN","DORMANT","LOWERLAYERDOWN") } ?: "?"
                        fields[iface] = "MTU ${match.groupValues[4]} · $state" +
                            (if (match.groupValues[2].isNotEmpty()) " · stacked" else "")
                    }
                } else if (iface.isNotEmpty()) {
                    if (op == Operation.LINKS && line.trimStart().startsWith("link/")) {
                        val type = line.trim().substringBefore(" ").substringAfter('/')
                        if (type in listOf("ether","loopback","none","ipip","tunnel6","sit","ppp","rawip","infiniband"))
                            fields[iface] = "${fields[iface]} · $type"
                    }
                    if (op == Operation.ADDR) {
                        val s = line.trimStart()
                        if (s.startsWith("inet ")) fields["$iface IPv4"] = "✓"
                        if (s.startsWith("inet6 ")) fields["$iface IPv6"] = "✓"
                    }
                    if (op == Operation.STATS) {
                        next?.let { dir ->
                            val counts = counters.find(line)
                            if (counts == null) partial = true
                            else fields["$iface $dir"] = counts.groupValues.drop(1).joinToString(" / ")
                        }
                        next = direction.find(line)?.groupValues?.get(1)
                    }
                }
            }
            Operation.ROUTE,Operation.ROUTE6,Operation.ALL4,Operation.ALL6 -> {
                val dev = device.find(line)?.groupValues?.get(1)
                val entry = route.find(line)
                if (dev != null && entry != null) {
                    val gw = entry.groupValues[2].takeIf { it.isNotBlank() }
                    fields["${++rows} · $dev"] = entry.groupValues[1] + (gw?.let { " → $it" } ?: "")
                } else if (line.isNotBlank()) partial = true
            }
            Operation.CONNECTIVITY -> if (line.trimStart().startsWith("Active default network:"))
                fields["Active default network"] = "✓"
            Operation.NETSTATS -> listOf("Active interfaces:","UID stats:","Xt stats:","Dev stats:").forEach {
                if (line.trimStart().startsWith(it)) fields[it.dropLast(1)] = "✓"
            }
            Operation.WIFI_DUMP -> if (!wifiSection && line.trimStart().startsWith("mWifiInfo") && "RSSI:" in line) {
                wifiSection = true
                val safe = Parser(Operation.WIFI)
                safe.accept(line)
                fields.putAll(safe.finish(0).fields)
            }
        }
    }
    fun finish(code: Int): Inspection {
        val state = when {
            deniedAccess && fields.isEmpty() -> Availability.DENIED
            code == 127 -> Availability.MISSING
            code != 0 || fields.isEmpty() -> Availability.UNCLEAR
            deniedAccess || partial || next != null || op in listOf(Operation.NETSTATS,Operation.CONNECTIVITY,Operation.WIFI_DUMP) -> Availability.PARTIAL
            op == Operation.WIFI && fields.size < 5 -> Availability.PARTIAL
            else -> Availability.READY
        }
        return Inspection(state,code,if (code == 0) fields.toMap() else emptyMap())
    }
}
