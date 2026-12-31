package app.nexus.core

/** A condition must be observed again on fresh samples. A timer alone is never evidence. */
class AlertEngine {
    private data class Run(val since:Long,var count:Int=0,var sent:Boolean=false)
    private val runs=mutableMapOf<AlarmRule,Run>()
    private val last=mutableMapOf<AlarmRule,Long>()
    private val failures=ArrayDeque<Boolean>()
    private var prior:Double?=null
    private var connected:Boolean?=null
    private var transport:Link?=null
    private var pending:AlarmRule?=null
    private var access:Boolean?=null
    fun reset(segment:Boolean=false) {
        runs.clear(); failures.clear(); prior=null
        if(!segment) {connected=null;transport=null;pending=null;access=null}
    }
    fun evaluate(p:Alerts,at:Long,s:Status,point:Point?,available:Boolean?):List<AlarmRule> = buildList {
        if(!p.enabled) {reset();return@buildList}
        fun observe(rule:AlarmRule,condition:Boolean) {
            if(!condition || rule !in p.selected) {runs.remove(rule);return}
            val run=runs.getOrPut(rule){Run(at)}
            run.count++
            if(!run.sent && run.count>=p.minimum && at-run.since>=p.seconds*1000L &&
                last[rule]?.let {at-it>=p.cooldown*1000L}!=false) {
                add(rule);run.sent=true;last[rule]=at
            }
        }
        if(point?.issue?.attempted==true) {
            val value=point.ms
            val old=prior
            observe(AlarmRule.LATENCY,value!=null && value>p.latency)
            observe(AlarmRule.JITTER,value!=null && old!=null && kotlin.math.abs(value-old)>p.jitter)
            prior=value
            failures.addLast(point.issue!=Issue.OK)
            if(failures.size>maxOf(10,p.minimum)) failures.removeFirst()
            observe(AlarmRule.FAILURE,failures.size>=p.minimum && failures.count {it}*100.0/failures.size>p.failure)
        }
        if(point!=null) return@buildList
        val up=if(s.offline) false else s.validated
        if(up!=connected) {
            runs.remove(AlarmRule.LOST);runs.remove(AlarmRule.BACK)
            if(connected==false && up==true) runs[AlarmRule.BACK]=Run(at)
            connected=up
        }
        observe(AlarmRule.LOST,up==false)
        observe(AlarmRule.BACK,up==true && AlarmRule.BACK in runs)
        val current=when {
            Link.VPN in s.links -> null
            Link.WIFI in s.links -> Link.WIFI
            Link.CELL in s.links -> Link.CELL
            else -> null
        }
        if(current!=transport) {
            pending=when {
                transport==Link.WIFI && current==Link.CELL -> AlarmRule.MOBILE
                transport==Link.CELL && current==Link.WIFI -> AlarmRule.WIFI
                else -> null
            }
            transport=current
        }
        observe(AlarmRule.MOBILE,pending==AlarmRule.MOBILE)
        observe(AlarmRule.WIFI,pending==AlarmRule.WIFI)
        observe(AlarmRule.WEAK,s.radio?.rssi?.let { it<p.weak }==true)
        if(available==true) access=true
        if(available==null) access=null
        observe(AlarmRule.ACCESS,access==true && available==false)
    }
}
