package app.nexus.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.*
import androidx.core.database.sqlite.transaction
import app.nexus.core.*
import org.json.*
import java.io.Writer
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.io.ByteArrayOutputStream

private fun JSONObject.dec(k: String) = if (isNull(k)) null else getDouble(k)
private fun JSONObject.int(k: String) = if (isNull(k)) null else getInt(k)
private fun JSONObject.bool(k: String) = if (isNull(k)) null else getBoolean(k)
private fun <T> JSONArray.list(f: (JSONObject)->T) = List(length()) { f(getJSONObject(it)) }
private fun links(s: String) = s.split("+").map { Link.valueOf(it) }.toSet()

// Explicit allowlist for the local DB and reports. Never serialize a platform snapshot or DNS answer.
private fun Probe.json() = JSONObject().apply {
    put("method",method.name); put("outcome",issue.name); put("dns_ms",dns); put("tcp_ms",tcp)
    put("tls_ms",tls); put("first_ms",first); put("total_ms",total); put("http",code)
    put("ipv4_count",v4); put("ipv6_count",v6); put("resolver",resolver)
    status?.let { s ->
        put("links",s.links.joinToString("+")); put("validated",s.validated); put("portal",s.captive)
        put("metered",s.metered); put("v4",s.v4); put("v6",s.v6); put("private_dns",s.privateDns)
    }
}
private fun readProbe(o: JSONObject) = with(o) {
    Probe(Protocol.valueOf(getString("method")),Issue.valueOf(getString("outcome")),dec("dns_ms"),
        dec("tcp_ms"),dec("tls_ms"),dec("first_ms"),dec("total_ms"),int("http"),int("ipv4_count"),
        int("ipv6_count"),optString("resolver").ifEmpty { null },status=if (!has("links")) null else
            Status(links(getString("links")),validated=bool("validated"),captive=bool("portal"),
                metered=bool("metered"),v4=bool("v4"),v6=bool("v6"),privateDns=bool("private_dns")))
}
private fun Point.json() = JSONObject().apply {
    put("signal_dbm",signal); put("t_ms",at); put("segment",segment); put("outcome",issue?.name); put("value_ms",ms)
    traffic?.let {
        put("traffic",true); put("rx_mbps",it.down); put("tx_mbps",it.up)
        put("rx_bytes",it.rx); put("tx_bytes",it.tx)
    }
}
private fun readPoint(o: JSONObject) = with(o) {
    Point(getLong("t_ms"),getInt("segment"),optString("outcome").takeIf { it.isNotBlank() }?.let(Issue::valueOf),
        dec("value_ms"),if (!has("traffic")) null else Traffic(dec("rx_mbps"),dec("tx_mbps"),
            if (has("rx_bytes")) getLong("rx_bytes") else null,if (has("tx_bytes")) getLong("tx_bytes") else null),int("signal_dbm"))
}

private fun Mark.json(local:Boolean)=JSONObject().apply {
    put("event_ms",at);put("event",type.name);put("segment",segment);put("alert",rule?.name)
    put("signal_dbm",signal);put("value_ms",latency);put("jitter_ms",jitter);put("failure_pct",failure)
    put("rx_mbps",down);put("tx_mbps",up);put("validated",valid);put("mhz",mhz);put("event_epoch_ms",epoch)
    if(local && note.isNotEmpty()) put("note",note)
}
private fun readMark(o:JSONObject)=with(o) {
    Mark(getLong("event_ms"),Event.valueOf(getString("event")),getInt("segment"),optString("note"),
        AlarmRule.entries.find { it.name==optString("alert") },int("signal_dbm"),dec("value_ms"),dec("jitter_ms"),
        dec("failure_pct"),dec("rx_mbps"),dec("tx_mbps"),bool("validated"),int("mhz"),
        if(has("event_epoch_ms")) getLong("event_epoch_ms") else null)
}
private fun Preview.json()=JSONObject().apply {
    put("n",attempts);put("ok",success);put("avg",mean);put("lost",interruptions);put("last",last?.name)
    put("tail",JSONArray(samples.map { it.json() }))
}
private fun Record.header(target: Boolean, local: Boolean) = JSONObject().apply {
    put("start_epoch_ms",date); put("duration_ms",duration); put("protocol",method.name)
    put("game",game);put("interrupted",interrupted);put("refresh_s",refresh);put("full",fullTest)
    put("validated_start",validation);put("standard",standard);put("frequency_mhz",frequency)
    put("events",JSONArray(events.map { it.json(local) }))
    if(local && !diagnostic) put("preview",makePreview().json())
    put("diagnostic",diagnostic); put("interval_s",interval); put("timeout_s",timeout)
    if (target) { put("host",host); put("port",port) }
    put("tests",JSONArray(diagnostics.map { it.json() }))
    put("segments",JSONArray(segments.map { seg ->
        JSONObject().apply {
            put("segment",seg.id); put("links",seg.links.joinToString("+"))
            if (local) put("iface",seg.iface)
            else with(stats(seg.id)) {
                put("attempts",count); put("success",success); put("timeouts",timeouts)
                put("min_ms",min); put("avg_ms",mean); put("max_ms",max); put("median_ms",median)
                put("p95_ms",p95); put("jitter_ms",jitter); put("failure_pct",failure)
                put("interruptions",interruptions); put("swings",spikes); put("rx_bytes",rx)
                put("tx_bytes",tx); put("partial",partial)
                put("signal_avg_dbm",points.filter {it.segment==seg.id}.mapNotNull { it.signal }.average().takeIf {it.isFinite()})
            }
        }
    }))
}
private fun readHeader(id: Long, text: String) = with(JSONObject(text)) {
    Record(id,getLong("start_epoch_ms"),getLong("duration_ms"),getString("host"),getInt("port"),
        Protocol.valueOf(getString("protocol")),getJSONArray("segments").list {
            Segment(it.getInt("segment"),links(it.getString("links")),it.optString("iface").ifEmpty { null })
        },diagnostics=getJSONArray("tests").list(::readProbe),interval=getInt("interval_s"),
        timeout=getInt("timeout_s"),diagnostic=getBoolean("diagnostic"),game=optBoolean("game"),
        interrupted=optBoolean("interrupted"),refresh=int("refresh_s"),validation=bool("validated_start"),
        standard=optString("standard").ifEmpty { null },frequency=int("frequency_mhz"),
        fullTest=optBoolean("full",getJSONArray("tests").length()>1),
        events=optJSONArray("events")?.list(::readMark).orEmpty(),
        preview=optJSONObject("preview")?.let { o ->
            Preview(o.getInt("n"),o.getInt("ok"),o.dec("avg"),o.getInt("lost"),o.getJSONArray("tail").list(::readPoint),
                Issue.entries.find { it.name==o.optString("last") })
        })
}

class History(ctx: Context,name:String="sessions.db") : SQLiteOpenHelper(ctx,name,null,2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, dt INTEGER, header TEXT, samples BLOB)")
        journal(db)
    }
    private fun journal(db:SQLiteDatabase) = db.execSQL(
        "CREATE TABLE IF NOT EXISTS draft(id INTEGER PRIMARY KEY, dt INTEGER, header TEXT, samples BLOB)")
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = journal(db)
    private fun values(r:Record):ContentValues {
        val data = ByteArrayOutputStream()
        GZIPOutputStream(data).bufferedWriter().use { out ->
            out.write("[")
            r.points.forEachIndexed { i,p -> if (i>0) out.write(","); out.write(p.json().toString()) }
            out.write("]")
        }
        return ContentValues().apply {
            put("dt",r.date); put("header",r.header(true,true).toString()); put("samples",data.toByteArray())
        }
    }
    fun checkpoint(r:Record?) {
        if(r==null) writableDatabase.delete("draft",null,null)
        else writableDatabase.replaceOrThrow("draft",null,values(r).apply {put("id",1)})
    }
    fun save(r:Record):Long {
        val db=writableDatabase
        val content=values(r)
        var id=0L
        db.transaction {
            id=insertOrThrow("history",null,content)
            if(!r.diagnostic) delete("draft","dt=?",arrayOf(r.date.toString()))
        }
        return id
    }
    fun recover():Record? {
        val partial=readableDatabase.rawQuery("SELECT header,samples FROM draft",null).use { c->
            if(!c.moveToFirst()) return null
            readHeader(0,c.getString(0)).copy(points=decode(c.getBlob(1)),interrupted=true)
        }
        val mark=Mark(partial.duration,Event.INTERRUPTED,partial.segments.lastOrNull()?.id ?: 0)
        val r=partial.copy(events=partial.events+mark)
        return r.copy(id=save(r))
    }
    fun rename(id:Long,index:Int,note:String,type:Event) {
        val r=readableDatabase.rawQuery("SELECT header FROM history WHERE id=?",arrayOf(id.toString())).use {
            if(!it.moveToFirst()) return
            readHeader(id,it.getString(0))
        }
        val event=r.events.getOrNull(index)?.takeIf {it.manual} ?: return
        val events=r.events.toMutableList()
        events[index]=event.copy(type=type,note=note.take(240)).also {require(it.manual)}
        updateHeader(full(r).copy(events=events))
    }
    private fun updateHeader(r:Record) {
        writableDatabase.update("history",ContentValues().apply {
            put("header",r.header(true,true).toString())
        },"id=?",arrayOf(r.id.toString()))
    }
    fun delete(ids: Set<Long>?) {
        if (ids == null) writableDatabase.delete("history",null,null)
        else if (ids.isNotEmpty()) writableDatabase.delete("history","id IN (${ids.joinToString()})",null)
    }
    fun list(days: Int): List<Record> {
        val cutoff = System.currentTimeMillis() - days * 86400000L
        writableDatabase.delete("history","dt < ? OR id NOT IN (SELECT id FROM history ORDER BY id DESC LIMIT 100)",arrayOf(cutoff.toString()))
        return readableDatabase.rawQuery("SELECT id,header FROM history ORDER BY id DESC",null).use { c ->
            buildList { while (c.moveToNext()) add(readHeader(c.getLong(0),c.getString(1))) }
        }.map { row->
            if(row.diagnostic || row.preview!=null) row else {
                val complete=full(row)
                updateHeader(complete)
                row.copy(preview=complete.makePreview())
            }
        }
    }
    fun full(r: Record) = readableDatabase.rawQuery("SELECT samples FROM history WHERE id=?",arrayOf(r.id.toString())).use { c ->
        check(c.moveToFirst())
        r.copy(points=decode(c.getBlob(0)))
    }
    private fun decode(bytes:ByteArray)=GZIPInputStream(bytes.inputStream()).bufferedReader().use {
        JSONArray(it.readText()).list(::readPoint)
    }
}

private val columns = ("start_epoch_ms duration_ms protocol interval_s timeout_s host port segment links attempts success timeouts " +
    "min_ms avg_ms max_ms median_ms p95_ms jitter_ms failure_pct interruptions swings rx_bytes tx_bytes partial method outcome " +
    "dns_ms tcp_ms tls_ms first_ms total_ms http ipv4_count ipv6_count resolver validated portal metered v4 v6 private_dns " +
    "t_ms value_ms rx_mbps tx_mbps event_ms event_epoch_ms event alert signal_dbm signal_avg_dbm game interrupted refresh_s full validated_start standard frequency_mhz mhz").split(" ")
fun export(records: Sequence<Record>, p: Options, csv: Boolean, out: Writer) {
    out.write(if (csv) "kind," + columns.joinToString(",") + "\r\n" else "[")
    records.forEachIndexed { index,r ->
        val header = r.header(p.exportTarget,false)
        if (!csv) {
            if (p.exportSamples) header.put("samples",JSONArray(r.points.map { it.json() }))
            if (index>0) out.write(",")
            out.write(header.toString())
        } else {
            fun row(kind: String, data: JSONObject) {
                val line = columns.joinToString(",") { name ->
                    val v = data.opt(name) ?: header.opt(name) ?: ""
                    val safe = if (v is String && v.firstOrNull() in listOf('=','+','-','@')) "'$v" else v.toString()
                    "\"" + safe.replace("\"","\"\"") + "\""
                }
                out.write("$kind,$line\r\n")
            }
            header.getJSONArray("segments").list { row("segment",it) }
            header.getJSONArray("tests").list { row("test",it) }
            header.getJSONArray("events").list { row("event",it) }
            if (p.exportSamples) r.points.forEach { row("sample",it.json()) }
        }
    }
    if (!csv) out.write("]")
}
