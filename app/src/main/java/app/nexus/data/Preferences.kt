package app.nexus.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import app.nexus.core.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject

private val Context.settings by preferencesDataStore("nexus")
private val key = stringPreferencesKey("options")
fun Options.encode() = JSONObject().apply {
    put("theme",theme.name); put("dynamic",dynamic); put("accent",accent); put("motion",motion)
    put("haptics",haptics); put("dots",dots); put("refresh",refresh); put("interval",interval)
    put("timeout",timeout); put("host",host); put("port",port); put("protocol",protocol.name)
    put("duration",duration); put("limit",limit); put("mobile",mobile); put("background",background)
    put("advanced",advanced); put("retention",retention); put("target",exportTarget); put("samples",exportSamples)
    put("profile",profile())
}.toString()
fun options(value: String?) = runCatching {
    val o = JSONObject(value ?: "{}")
    with(o) {
        Options(Theme.valueOf(optString("theme","SYSTEM")),optBoolean("dynamic"),optInt("accent",BLUE),
            optBoolean("motion",true),optBoolean("haptics",true),optBoolean("dots",true),
            optInt("refresh",1).coerceIn(1,10),optInt("interval",5).coerceIn(1,120),
            optInt("timeout",5).coerceIn(1,30),normalizeHost(optString("host",DEFAULT_HOST)) ?: DEFAULT_HOST,
            optInt("port",443).coerceIn(1,65535),Protocol.valueOf(optString("protocol","TCP")).takeUnless {
                it == Protocol.LOCAL } ?: Protocol.TCP,optInt("duration",30).coerceIn(1,120),
            optInt("limit",360).coerceIn(1,3600),optBoolean("mobile"),optBoolean("background"),
            optBoolean("advanced"),optInt("retention",30).coerceIn(1,365),optBoolean("target"),optBoolean("samples")).withProfile(optJSONObject("profile"))
    }
}.getOrDefault(Options())
class Preferences(private val context: Context) {
    val flow = context.settings.data.map { options(it[key]) }
    suspend fun update(edit: (Options) -> Options) {
        context.settings.edit { it[key] = edit(options(it[key])).encode() }
    }
}
