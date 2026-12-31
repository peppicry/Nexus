package app.nexus

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.database.sqlite.SQLiteDatabase
import android.content.Context
import app.nexus.core.*
import app.nexus.data.*
import app.nexus.surface.*
import app.nexus.session.*
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StorageTest {
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private val name="migration-${java.util.UUID.randomUUID()}.db"
    private val row=Record(date=System.currentTimeMillis(),duration=6200,host="example.com",port=443,
        method=Protocol.TCP,segments=listOf(Segment(0,setOf(Link.WIFI),"wlan0")),
        points=listOf(Point(50,0,Issue.OK,20.0,signal=-56),Point(4200,0,Issue.TIMEOUT)),
        game=true,events=listOf(Mark(200,Event.LAG,0,signal=-56,latency=20.0,valid=true)))
    @After fun cleanup(){context.deleteDatabase(name)}

    @Test fun v1TableAndBlob() {
        val date=row.date
        val header="""{"start_epoch_ms":$date,"duration_ms":60,"protocol":"TCP","diagnostic":false,"interval_s":5,"timeout_s":5,"host":"my.example","port":443,"tests":[],"segments":[{"segment":0,"links":"WIFI","iface":"wlan0"}]}"""
        val blob=ByteArrayOutputStream()
        GZIPOutputStream(blob).bufferedWriter().use {it.write("""[{"t_ms":44,"segment":0,"outcome":"OK","value_ms":30.14}]""")}
        context.openOrCreateDatabase(name,Context.MODE_PRIVATE,null).use {db->
            db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, dt INTEGER, header TEXT, samples BLOB)")
            db.execSQL("INSERT INTO history VALUES(?,?,?,?)",arrayOf(45,date,header,blob.toByteArray()))
            db.version=1
        }
        History(context,name).use {db->
            val old=db.list(30).single()
            assertEquals(45L,old.id);assertEquals(60L,old.duration);assertEquals("my.example",old.host)
            assertEquals(30.14,old.preview!!.mean!!,0.0)
            assertEquals(Point(44,0,Issue.OK,30.14),db.full(old).points.single())
            assertEquals(2,db.readableDatabase.version)
            db.save(row)
            assertEquals(2,db.list(30).size)
        }
    }
    @Test fun interruptionRecoveredExactlyOnce() {
        History(context,name).use {it.checkpoint(row)}
        History(context,name).use {db->
            val r=db.recover()!!
            assertTrue(r.interrupted);assertTrue(r.game)
            assertEquals(Event.INTERRUPTED,r.events.last().type)
            assertEquals(row.points,db.full(db.list(30).single()).points)
            assertNull(db.recover())
        }
    }
    @Test fun discardAndFinishDoNotRecover() {
        History(context,name).use {db->
            db.checkpoint(row);db.save(row);assertNull(db.recover())
            db.checkpoint(row);db.checkpoint(null);assertNull(db.recover())
        }
    }
    @Test fun editAfterGame() {
        History(context,name).use {db->
            val id=db.save(row)
            db.rename(id,0,"private",Event.FREEZE)
            val r=db.full(db.list(30).single())
            assertEquals("private",r.events.first().note);assertEquals(Event.FREEZE,r.events.first().type)
            assertEquals(row.points,r.window(r.events.first(),10));assertEquals(-56,r.events.first().signal)
        }
    }
    @Test fun widgetAndTileRegistration() {
        val pm=context.packageManager
        listOf(MonitorTile::class.java,OverlayTile::class.java).forEach {
            val service=pm.getServiceInfo(android.content.ComponentName(context,it),0)
            assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE",service.permission)
        }
        assertFalse(pm.getActivityInfo(android.content.ComponentName(context,ControlActivity::class.java),0).exported)
        assertFalse(pm.getReceiverInfo(android.content.ComponentName(context,NexusWidget::class.java),0).exported)
    }
    @Test fun bitmapUsesRealReadings() {
        assertNull(graph(emptyList(),-1))
        assertEquals(420,graph(row.points,-1)?.width)
    }
    @Test fun liveLossDoesNotStopPublicSession() {
        val rt=(context.applicationContext as Nexus).runtime
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val m=rt.monitor
            try {
                m.start(Options(),true)
                m.access(true);m.access(false);m.access(true)
                assertEquals(Mode.RUNNING,m.state.value.mode)
                assertTrue(m.state.value.events.any {it.type==Event.ACCESS_LOST})
                assertTrue(m.state.value.events.any {it.type==Event.ACCESS_BACK})
            } finally {m.stop(true)}
        }
    }

    @Test fun widgetFormats() {
        val rt=(context.applicationContext as Nexus).runtime
        val data=Live(mode=Mode.RUNNING,elapsed=358L,points=row.points,stats=row.points.summary())
        val network=Status(setOf(Link.WIFI),validated=true)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            listOf(160 to 100,260 to 150,320 to 245).forEachIndexed { index,size ->
                val views=rt.widgets.views(Widget(),data,network,0,size.first,size.second,null,false)
                val root=views.apply(context,android.widget.FrameLayout(context))
                assertEquals(index==2,root.findViewById<android.view.View>(R.id.control).visibility==android.view.View.VISIBLE)
                assertEquals(index==2,root.findViewById<android.view.View>(R.id.spark).visibility==android.view.View.VISIBLE)
                val text=root.findViewById<android.widget.TextView>(R.id.metrics).text
                assertTrue(text.contains(context.getString(R.string.latency)))
                val left=root.findViewById<android.widget.TextView>(R.id.left)
                val right=root.findViewById<android.widget.TextView>(R.id.right)
                assertEquals(index!=0,root.findViewById<android.view.View>(R.id.secondary).visibility==android.view.View.VISIBLE)
                assertTrue(left.text.contains(context.getString(R.string.jitter)))
                assertTrue(right.text.contains("358"))
            }
        }
    }
}
