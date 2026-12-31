package app.nexus.data

import app.nexus.core.*
import org.json.JSONObject

private fun Collection<*>.names() = joinToString(",")
private inline fun <reified T:Enum<T>> JSONObject.items(k:String,default:Collection<T>):Set<T> {
    if(!has(k)) return default.toSet()
    return optString(k).split(',').mapNotNull { item-> enumValues<T>().find { it.name==item } }.toSet()
}
internal fun Options.profile() = JSONObject().apply {
    with(board) {
        put("order",order.names()); put("hidden",hidden.names()); put("favorites",favorites.names())
        put("primary",primary.name); put("facts",facts.names()); put("stacked",stacked)
        put("tall",tall); put("passive",passive)
        colors.forEach { (m,c)-> put("color_"+m.name,c) }
    }
    with(gaming) {
        put("gHost",host);put("gPort",port);put("gP",protocol.name);put("gInterval",interval);put("gM",metrics.names())
    }
    with(overlay) {
        put("overlay",enabled);put("style",style.name);put("om",metrics.names())
        put("x",x);put("y",y);put("lock",lock);put("vertical",vertical);put("size",size)
        put("opacity",opacity);put("font",font);put("fg",fg);put("bg",bg);put("radius",radius);put("period",period)
    }
    with(alerts) {
        put("alerts",enabled);put("rules",selected.names());put("lat",latency);put("jit",jitter)
        put("fail",failure);put("weak",weak);put("seconds",seconds);put("minimum",minimum);put("cooldown",cooldown)
        put("sound",sound);put("vibrate",vibrate);put("quiet",quiet);put("from",from);put("to",to);put("log",log)
    }
    with(widget) { put("wm",metrics.names());put("wc",color);put("wp",period) }
}
internal fun Options.withProfile(obj:JSONObject?):Options {
    if(obj==null) return this
    return with(obj) {
        fun n(k:String,d:Int,range:IntRange=0..0xFFFFFF)=optInt(k,d).coerceIn(range)
        val order=items("order",board.order)
        copy(board=Board((order+CardId.entries).toList(),items("hidden",board.hidden)-CardId.CONTROL,
            items("favorites",board.favorites).intersect(traces.toSet()),
            traces.find { it.name==optString("primary") } ?: board.primary, items("facts",board.facts),
            traces.filter {has("color_"+it.name)}.associateWith {n("color_"+it.name,BLUE)},
            optBoolean("tall"),optBoolean("stacked"),optBoolean("passive",true)),
            gaming=Gaming(normalizeHost(optString("gHost")) ?: DEFAULT_HOST,n("gPort",443,1..65535),
                n("gInterval",5,1..120),items("gM",gaming.metrics).ifEmpty { gaming.metrics },
                Protocol.entries.find { it.name==optString("gP") && it!=Protocol.LOCAL } ?: Protocol.TCP),
            overlay=Overlay(optBoolean("overlay"), Style.entries.find { it.name==optString("style") } ?: Style.COMPACT,
                items("om",overlay.metrics).ifEmpty { overlay.metrics },n("x",5,0..100),n("y",15,0..100),optBoolean("lock"),
                optBoolean("vertical"),n("size",100,60..170),n("opacity",90,20..100),n("font",14,10..30),
                n("fg",overlay.fg),n("bg",overlay.bg),n("radius",20,0..50),n("period",2,1..60)),
            alerts=Alerts(optBoolean("alerts"),items("rules",alerts.selected),n("lat",150,1..30000),
                n("jit",40,1..30000),n("fail",15,0..100),n("weak",-75,-120..-1),
                n("seconds",5,0..600),n("minimum",3,1..100),n("cooldown",120,1..86400),
                optBoolean("sound"),optBoolean("vibrate"),optBoolean("quiet"),n("from",22,0..23),
                n("to",7,0..23),optBoolean("log",true)),
            widget=Widget(items("wm",widget.metrics).ifEmpty { widget.metrics },n("wc",widget.color),n("wp",30,10..3600)))
    }
}
