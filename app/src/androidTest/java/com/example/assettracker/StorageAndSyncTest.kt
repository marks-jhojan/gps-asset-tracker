package com.example.assettracker

import android.content.Context
import android.content.ContextWrapper
import android.location.Location
import android.os.SystemClock
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.assettracker.data.*
import com.example.assettracker.location.SmartLocationFilter
import com.example.assettracker.repository.*
import com.example.assettracker.util.PreferencesManager
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class StorageAndSyncTest {
    private val app=InstrumentationRegistry.getInstrumentation().targetContext
    private val prefix="test_"+UUID.randomUUID().toString()
    private val context=object:ContextWrapper(app) {
        override fun getSharedPreferences(name:String,mode:Int)=app.getSharedPreferences(prefix+name,mode)
    }
    private lateinit var db:AppDatabase
    private lateinit var server:MockWebServer
    private lateinit var repo:LocationRepository
    @Before fun setup() {
        db=Room.inMemoryDatabaseBuilder(app,AppDatabase::class.java).build()
        server=MockWebServer();server.start()
        PreferencesManager(context).apply { baseUrl=server.url("/").toString();deviceToken="local-test-only" }
        repo=LocationRepository(context,db) { }
        SmartLocationFilter.reset()
    }
    @After fun cleanup() { db.close();server.shutdown() }
    private fun row()=LocationEntity(uuid=UUID.randomUUID().toString(),deviceId="TEST",deviceModel="Emulator",androidVersion="35",
        latitude=0.0,longitude=20.0,accuracy=5f,speed=0f,bearing=0f,batteryLevel=80,isCharging=false,
        networkType="WIFI",provider="gps",timestamp=System.currentTimeMillis())
    private fun reply(ids:List<String>)=MockResponse().setHeader("Content-Type","application/json")
        .setBody(JSONObject().put("status","success").put("received_count",ids.size).put("synced_uuids",JSONArray(ids)).toString())
    @Test fun capturePersistsBeforeAnyNetworkRequest()=runBlocking {
        val loc=Location("gps").apply { latitude=0.0;longitude=20.0;accuracy=5f;time=System.currentTimeMillis();elapsedRealtimeNanos=SystemClock.elapsedRealtimeNanos() }
        repo.saveLocation(loc)
        assertEquals(1,db.locationDao().getUnsyncedLocations().size)
        assertEquals(0,server.requestCount)
    }
    @Test fun drainsMultipleBatchesAndAuthenticates()=runBlocking {
        db.locationDao().insertLocations(List(205) { row() })
        server.dispatcher=object:Dispatcher() {
            override fun dispatch(request:RecordedRequest):MockResponse {
                assertEquals("Bearer local-test-only",request.getHeader("Authorization"))
                val records=JSONObject(request.body.readUtf8()).getJSONArray("records")
                return reply((0 until records.length()).map { records.getJSONObject(it).getString("uuid") })
            }
        }
        assertEquals(SyncOutcome.COMPLETE,repo.syncUnsyncedLocations())
        assertEquals(3,server.requestCount)
        assertTrue(db.locationDao().getUnsyncedLocations().isEmpty())
    }
    @Test fun partialAcknowledgementPreservesUnconfirmedRows()=runBlocking {
        val rows=List(3) { row() };db.locationDao().insertLocations(rows)
        server.enqueue(reply(listOf(rows[0].uuid)))
        assertEquals(SyncOutcome.RETRY,repo.syncUnsyncedLocations())
        assertEquals(setOf(rows[1].uuid,rows[2].uuid),db.locationDao().getUnsyncedLocations().map { it.uuid }.toSet())
    }
    @Test fun invalidAcknowledgementDoesNotDeleteRows()=runBlocking {
        db.locationDao().insertLocation(row());server.enqueue(reply(listOf(UUID.randomUUID().toString())))
        assertEquals(SyncOutcome.RETRY,repo.syncUnsyncedLocations())
        assertEquals(1,db.locationDao().getUnsyncedLocations().size)
    }
    @Test fun rejectedCredentialPreservesQueue()=runBlocking {
        db.locationDao().insertLocation(row());server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(SyncOutcome.CONFIGURATION,repo.syncUnsyncedLocations())
        assertEquals(1,db.locationDao().getUnsyncedLocations().size)
    }
    @Test fun heartbeatCoalescesButStopEventSurvivesFailure()=runBlocking {
        repo.sendStatusEvent("HEARTBEAT","one");repo.sendStatusEvent("HEARTBEAT","two")
        repo.sendStatusEvent("TRACKING_STOPPED","stopped")
        assertEquals(2,db.locationDao().pendingEvents().size)
        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(SyncOutcome.RETRY,repo.syncUnsyncedLocations())
        assertEquals(2,db.locationDao().pendingEvents().size)
    }
    @Test fun migrationFromVersionOnePreservesPendingPosition()=runBlocking {
        val name=prefix+"_migration"
        app.openOrCreateDatabase(name,Context.MODE_PRIVATE,null).use { legacy->
            legacy.execSQL("CREATE TABLE IF NOT EXISTS `locations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `deviceId` TEXT NOT NULL, `deviceModel` TEXT NOT NULL, `androidVersion` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `accuracy` REAL NOT NULL, `speed` REAL NOT NULL, `bearing` REAL NOT NULL, `altitude` REAL NOT NULL, `batteryLevel` INTEGER NOT NULL, `isCharging` INTEGER NOT NULL, `networkType` TEXT NOT NULL, `provider` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `synced` INTEGER NOT NULL)")
            legacy.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_locations_uuid` ON `locations` (`uuid`)")
            legacy.execSQL("CREATE INDEX IF NOT EXISTS `index_locations_synced` ON `locations` (`synced`)")
            legacy.execSQL("CREATE INDEX IF NOT EXISTS `index_locations_timestamp` ON `locations` (`timestamp`)")
            legacy.execSQL("INSERT INTO locations (id,uuid,deviceId,deviceModel,androidVersion,latitude,longitude,accuracy,speed,bearing,altitude,batteryLevel,isCharging,networkType,provider,timestamp,synced) VALUES (1,'old-uuid','TEST','EXAMPLE900','13',0,20,5,0,0,0,80,0,'NONE','gps',1000,0)")
            legacy.version=1
        }
        val migrated=Room.databaseBuilder(app,AppDatabase::class.java,name).addMigrations(AppDatabase.MIGRATION_1_2).build()
        try {
            assertEquals("old-uuid",migrated.locationDao().getUnsyncedLocations().single().uuid)
            migrated.locationDao().insertEvent(StatusEventEntity("event","HEARTBEAT","{}",1001))
            assertEquals(1,migrated.locationDao().pendingEvents().size)
        } finally { migrated.close();app.deleteDatabase(name) }
    }
}
