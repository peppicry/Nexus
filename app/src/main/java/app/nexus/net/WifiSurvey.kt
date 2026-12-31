@file:Suppress("DEPRECATION")
package app.nexus.net

import android.annotation.SuppressLint
import android.net.wifi.WifiManager
import android.os.SystemClock
import app.nexus.core.*

data class AccessPoint(val name:String?,val radio:Radio,val security:String?,val at:Long,
                       val centers:List<Int>,val width:Int?) {
    fun overlaps(other:AccessPoint):Boolean? {
        if(width==null || other.width==null || centers.isEmpty() || other.centers.isEmpty()) return null
        return centers.any {a->other.centers.any {b-> kotlin.math.abs(a-b)*2 < width+other.width }}
    }
}
fun wifiStandard(code:Int?)=when(code) {
    1->"802.11a/b/g";4->"802.11n";5->"802.11ac";6->"802.11ax";7->"802.11ad";8->"802.11be";else->null
}
@SuppressLint("NewApi","MissingPermission")
fun survey(wifi:WifiManager?):List<AccessPoint>? = optional {
    val now=SystemClock.elapsedRealtime()
    wifi?.scanResults?.map { scan->
        val width=listOf(20,40,80,160,80,320).getOrNull(scan.channelWidth)
        val centers=when {
            width==20->listOf(scan.frequency)
            scan.channelWidth==4->listOf(scan.centerFreq0,scan.centerFreq1).filter {it>0}
            else->listOf(scan.centerFreq0).filter {it>0}
        }
        val capabilities=scan.capabilities.orEmpty()
        val security=listOf("WPA3","SAE","WPA2","WPA-","RSN","WEP","OWE","EAP","PSK","WAPI","DPP")
            .filter {capabilities.contains(it)}.joinToString(" · ") {it.trimEnd('-')}.ifBlank {
                if(capabilities=="[ESS]") "ESS" else null
            }
        AccessPoint(scan.SSID?.filterNot {it.isISOControl()}?.take(64)?.ifBlank {null},
            Radio(scan.frequency,scan.level.takeIf {it in -126..-1},wifiStandard(optional {scan.wifiStandard}),
                width=if(scan.channelWidth==4)"80+80" else width?.toString()),security,
            if(scan.timestamp>0) (now-scan.timestamp/1000).coerceAtLeast(0) else -1,centers,width)
    }
}
