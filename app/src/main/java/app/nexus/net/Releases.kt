package app.nexus.net

import app.nexus.core.Issue
import app.nexus.core.Status
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal const val REPOSITORY = "peppicry/Nexus"
internal const val RELEASES = "https://github.com/$REPOSITORY/releases"
private const val ENDPOINT = "https://api.github.com/repos/$REPOSITORY/releases/latest"
private const val LIMIT = 512 * 1024

internal enum class ReleaseState { CURRENT, NEWER, AHEAD, UNPUBLISHED, UNKNOWN, BUSY, ERROR }
internal data class ReleaseResult(
    val state: ReleaseState,
    val version: String? = null,
    val blocked: Issue? = null
)

// Versions are only compared for display. Missing tags, prereleases and failures never restrict Nexus.
private fun parts(tag: String): List<Int>? {
    val clean = tag.trim().removePrefix("v").removePrefix("V")
    if (!clean.matches(Regex("""[0-9]{1,9}\.[0-9]{1,9}\.[0-9]{1,9}"""))) return null
    return clean.split('.').map { it.toInt() }
}

internal fun releaseResult(installed: String, code: Int, json: String = ""): ReleaseResult {
    when (code) {
        404 -> return ReleaseResult(ReleaseState.UNPUBLISHED)
        429 -> return ReleaseResult(ReleaseState.BUSY)
        200 -> Unit
        else -> return ReleaseResult(ReleaseState.ERROR)
    }
    val item = runCatching { JSONObject(json) }.getOrNull() ?: return ReleaseResult(ReleaseState.ERROR)
    if (item.optBoolean("draft") || item.optBoolean("prerelease")) return ReleaseResult(ReleaseState.UNPUBLISHED)
    val current = parts(installed) ?: return ReleaseResult(ReleaseState.UNKNOWN)
    val remote = parts(item.optString("tag_name")) ?: return ReleaseResult(ReleaseState.UNKNOWN)
    val first = current.indices.firstOrNull { current[it] != remote[it] }
    val state = when {
        first == null -> ReleaseState.CURRENT
        remote[first] > current[first] -> ReleaseState.NEWER
        else -> ReleaseState.AHEAD
    }
    return ReleaseResult(state, remote.joinToString("."))
}

internal fun Status.releaseBlock(mobile: Boolean) = block(mobile)?.let {
    ReleaseResult(ReleaseState.ERROR, blocked=it)
}

/** A single explicit check on the permitted network. The JSON cannot choose a download URL. */
internal suspend fun checkRelease(source: NetworkSource, mobile: Boolean, installed: String) = withContext(Dispatchers.IO) {
    var connection: HttpsURLConnection? = null
    try {
        val start = source.snapshot(details=false)
        start.status.releaseBlock(mobile)?.let { return@withContext it }
        val http = start.network?.openConnection(URL(ENDPOINT)) as? HttpsURLConnection
            ?: return@withContext ReleaseResult(ReleaseState.ERROR)
        connection = http
        http.instanceFollowRedirects = false
        http.useCaches = false
        http.connectTimeout = 5000
        http.readTimeout = 6000
        http.setRequestProperty("Accept", "application/vnd.github+json")
        http.setRequestProperty("User-Agent", "Nexus")
        val code = http.responseCode
        if (code == 403 && http.getHeaderField("X-RateLimit-Remaining") == "0")
            return@withContext ReleaseResult(ReleaseState.BUSY)
        if (code != 200) return@withContext releaseResult(installed,code)
        val data = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        val ctx = currentCoroutineContext()
        http.inputStream.use { input ->
            while (true) {
                ctx.ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                if (data.size() + n > LIMIT) return@withContext ReleaseResult(ReleaseState.ERROR)
                data.write(buffer,0,n)
            }
        }
        releaseResult(installed,code,data.toString("UTF-8"))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        ReleaseResult(ReleaseState.ERROR)
    } finally {
        connection?.disconnect()
    }
}
