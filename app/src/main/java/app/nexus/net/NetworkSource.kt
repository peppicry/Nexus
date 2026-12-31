@file:Suppress("DEPRECATION")
package app.nexus.net

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.*
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.provider.Settings
import android.telephony.TelephonyManager
import app.nexus.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.NetworkInterface

internal inline fun <T> optional(block: () -> T): T? = try { block() }
catch (_: Exception) { null } catch (_: LinkageError) { null }

data class Connection(val network: Network? = null, val status: Status = Status()) {
    fun same(other: Connection) = network == other.network && status.links == other.status.links &&
        status.iface == other.status.iface
}

fun counters() = Counter(SystemClock.elapsedRealtime(),
    optional { TrafficStats.getTotalRxBytes() } ?: -1, optional { TrafficStats.getTotalTxBytes() } ?: -1)

/** Callback methods only invalidate the snapshot. All synchronous Binder queries run on IO. */
class NetworkSource(private val ctx: Context, scope: CoroutineScope) {
    private val cm = ctx.getSystemService(ConnectivityManager::class.java)
    private val wifi = ctx.getSystemService(WifiManager::class.java)
    private val phone = ctx.getSystemService(TelephonyManager::class.java)
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val mutable = MutableStateFlow(Connection())
    val state = mutable.asStateFlow()
    private var registered = false
    private var watching = false
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
        override fun onLinkPropertiesChanged(network: Network, props: LinkProperties) = refresh()
    }
    init {
        scope.launch(Dispatchers.IO) {
            for (event in changes) {
                val next = snapshot()
                if (cm?.activeNetwork == next.network) mutable.value = next else refresh()
            }
        }
    }
    fun watch(enabled: Boolean) {
        if (enabled == watching) return
        watching = enabled
        if (enabled) {
            registered = optional { cm?.registerDefaultNetworkCallback(callback) } != null
            refresh()
        } else if (registered) {
            optional { cm?.unregisterNetworkCallback(callback) }
            registered = false
        }
    }
    fun refresh() { changes.trySend(Unit) }
    fun granted(name: String) = ctx.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("NewApi", "MissingPermission")
    private fun radio(info: WifiInfo?): Radio? {
        val w = info ?: optional { wifi?.connectionInfo } ?: return null
        val frequency = optional { w.frequency }?.takeIf { it > 0 }
        val width = if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) optional {
            val bssid = w.bssid?.takeUnless { it == "02:00:00:00:00:00" } ?: return@optional null
            val hit = wifi?.scanResults?.firstOrNull { it.BSSID == bssid && it.frequency == frequency &&
                SystemClock.elapsedRealtime() - it.timestamp / 1000 in 0..120000 } ?: return@optional null
            listOf("20","40","80","160","80+80","320").getOrNull(hit.channelWidth)
        } else null
        return Radio(frequency,optional { w.rssi }?.takeIf { it in -126..-1 },
            wifiStandard(optional {w.wifiStandard}), optional { w.linkSpeed }?.takeIf { it > 0 },
            optional { w.txLinkSpeedMbps }?.takeIf { it > 0 },
            optional { w.rxLinkSpeedMbps }?.takeIf { it > 0 },width)
    }

    @SuppressLint("NewApi", "MissingPermission")
    fun snapshot(details: Boolean = true): Connection {
        val airplane = if (details) optional { Settings.Global.getInt(ctx.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON) == 1 } else null
        val net = optional { cm?.activeNetwork } ?: return Connection(status=Status(airplane=airplane))
        val cap = optional { cm?.getNetworkCapabilities(net) }
        val lp = optional { cm?.getLinkProperties(net) }
        val name = lp?.interfaceName
        val types = buildSet {
            if (cap?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) add(Link.WIFI)
            if (cap?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) add(Link.CELL)
            if (cap?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) add(Link.ETHERNET)
            if (cap?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add(Link.VPN)
            if (isEmpty()) add(Link.OTHER)
        }
        val cellular = details && Link.CELL in types
        val tech = if (cellular && granted(Manifest.permission.READ_PHONE_STATE)) optional {
            listOf(null,"GPRS","EDGE","UMTS","CDMA","EVDO 0","EVDO A","1xRTT","HSDPA","HSUPA",
                "HSPA","iDEN","EVDO B","LTE","eHRPD","HSPA+","GSM","TD-SCDMA","IWLAN","LTE+","NR")
                .getOrNull(phone?.dataNetworkType ?: 0)
        } else null
        val signal = if (cellular) optional {
            phone?.signalStrength?.cellSignalStrengths?.firstOrNull()?.dbm?.takeIf { it in -160..-1 }
        } else null
        val mtu = optional { lp?.mtu }?.takeIf { it > 0 } ?:
            if (details && name != null) optional { NetworkInterface.getByName(name)?.mtu }?.takeIf { it > 0 } else null
        val routes = if (details) lp?.routes.orEmpty() else emptyList()
        return Connection(net,Status(types,name,
            cap?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            cap?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
            cap?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) },
            lp?.linkAddresses?.any { it.address is Inet4Address },
            lp?.linkAddresses?.any { it.address is Inet6Address }, optional { lp?.isPrivateDnsActive },
            mtu,cap?.linkDownstreamBandwidthKbps?.takeIf { it > 0 },
            cap?.linkUpstreamBandwidthKbps?.takeIf { it > 0 },
            if (details && Link.WIFI in types) radio(optional { cap?.transportInfo as? WifiInfo }) else null,
            tech,signal,routes.filter { it.isDefaultRoute }.mapNotNull { it.gateway?.takeUnless { a -> a.isAnyLocalAddress }?.hostAddress },
            if (details) lp?.dnsServers.orEmpty().mapNotNull { it.hostAddress } else emptyList(),
            routes.map { it.destination.toString() },airplane))
    }
}
