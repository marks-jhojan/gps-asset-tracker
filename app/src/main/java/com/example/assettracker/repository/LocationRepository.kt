package com.example.assettracker.repository
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.room.withTransaction
import com.example.assettracker.data.*
import com.example.assettracker.location.SmartLocationFilter
import com.example.assettracker.network.*
import com.example.assettracker.service.TrackingState
import com.example.assettracker.util.*
import com.example.assettracker.worker.SyncWorker
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
enum class SyncOutcome { COMPLETE, RETRY, CONFIGURATION }
class LocationRepository(
    private val context:Context,
    private val db:AppDatabase=AppDatabase.getInstance(context),
    private val enqueueSync:(Context)->Unit=SyncWorker::enqueueOneTimeSync
) {
    private val dao=db.locationDao()
    private val prefs=PreferencesManager(context)
    val latestLocation=dao.getLatestLocationFlow()
    val unsyncedCount=dao.getUnsyncedCountFlow()
    val totalCount=dao.getTotalCountFlow()
    suspend fun saveLocation(loc:Location)=withContext(Dispatchers.IO) {
        saveMutex.withLock {
            if(!SmartLocationFilter.shouldRecordLocation(loc)) return@withLock null
            val battery=BatteryUtils.getBatteryStatus(context)
            val entity=LocationEntity(uuid=UUID.randomUUID().toString(),deviceId=DeviceInfoProvider.getDeviceId(context),
                deviceModel=DeviceInfoProvider.getDeviceModel(),androidVersion=DeviceInfoProvider.getAndroidVersion(),
                latitude=loc.latitude,longitude=loc.longitude,accuracy=loc.accuracy,speed=if(loc.hasSpeed()) loc.speed.coerceIn(0f,400f) else 0f,
                bearing=if(loc.hasBearing()) loc.bearing.coerceIn(0f,360f) else 0f,altitude=if(loc.hasAltitude()) loc.altitude else 0.0,
                batteryLevel=battery.levelPercentage,isCharging=battery.isCharging,networkType=NetworkMonitor.getNetworkType(context),
                provider=loc.provider ?: "unknown",timestamp=loc.time.takeIf { it>0 } ?: System.currentTimeMillis())
            dao.insertLocation(entity);SmartLocationFilter.recorded(loc)
            enqueueSync(context);entity
        }
    }
    suspend fun sendStatusEvent(type:String,message:String)=withContext(Dispatchers.IO) {
        val battery=BatteryUtils.getBatteryStatus(context)
        val lm=context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val dto=DeviceStatusEventDto(UUID.randomUUID().toString(),DeviceInfoProvider.getDeviceId(context),DeviceInfoProvider.getDeviceModel(),
            DeviceInfoProvider.getAndroidVersion(),type,message,System.currentTimeMillis(),battery.levelPercentage,battery.isCharging,
            NetworkMonitor.getNetworkType(context),runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false),TrackingState.running.value)
        db.withTransaction {
            if(type=="HEARTBEAT") dao.deleteHeartbeats()
            dao.insertEvent(StatusEventEntity(dto.uuid,type,Gson().toJson(dto),dto.timestamp))
        }
        enqueueSync(context)
    }
    suspend fun syncUnsyncedLocations():SyncOutcome=withContext(Dispatchers.IO) {
        syncMutex.withLock {
            if(prefs.deviceToken.isBlank()) { prefs.syncMessage="Configure la credencial del dispositivo"; return@withLock SyncOutcome.CONFIGURATION }
            if(!NetworkMonitor.isOnline(context)) { prefs.syncMessage="Sin red; datos guardados en el equipo";return@withLock SyncOutcome.RETRY }
            try {
                val api=ApiClient.getApiService(prefs.baseUrl,prefs.deviceToken)
                // Always process status before history so presence never waits for a large backlog.
                for(event in dao.pendingEvents()) {
                    val response=api.postDeviceStatus(Gson().fromJson(event.payload,DeviceStatusEventDto::class.java))
                    if(!response.isSuccessful) return@withLock failure(response.code())
                    if(response.body()?.status!="success" || response.body()?.syncedUuids!=listOf(event.uuid)) { prefs.syncMessage="Confirmación de evento incompleta";return@withLock SyncOutcome.RETRY }
                    dao.deleteEvents(listOf(event.uuid))
                }
                repeat(20) {
                    val batch=dao.getUnsyncedLocations(100)
                    if(batch.isEmpty()) {
                        if(dao.pendingEvents().isNotEmpty()) return@withLock SyncOutcome.RETRY
                        dao.deleteOldSyncedLocations(System.currentTimeMillis()-30L*86400000)
                        prefs.lastSyncTimestamp=System.currentTimeMillis();prefs.syncMessage="Sincronización completa"
                        return@withLock SyncOutcome.COMPLETE
                    }
                    val dtos=batch.map { e->LocationRecordDto(e.uuid,e.deviceId,e.deviceModel,e.androidVersion,e.latitude,e.longitude,
                        e.accuracy,e.speed,e.bearing,e.altitude,e.batteryLevel,e.isCharging,e.networkType,e.provider,e.timestamp) }
                    val response=api.postBatchLocations(LocationBatchRequest(dtos))
                    if(!response.isSuccessful) return@withLock failure(response.code())
                    val body=response.body()
                    val ack=body?.syncedUuids?.toSet().orEmpty()
                    if(body?.status!="success" || !batch.map { it.uuid }.containsAll(ack)) {
                        prefs.syncMessage="Confirmación del servidor inválida";return@withLock SyncOutcome.RETRY
                    }
                    dao.markAsSynced(batch.filter { it.uuid in ack }.map { it.id })
                    if(ack.size!=batch.size) { prefs.syncMessage="Entrega parcial; pendientes conservados";return@withLock SyncOutcome.RETRY }
                    prefs.lastSyncTimestamp=System.currentTimeMillis()
                }
                prefs.syncMessage="Recuperando historial pendiente";SyncOutcome.RETRY
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { prefs.syncMessage="Servidor no disponible; datos conservados";SyncOutcome.RETRY }
        }
    }
    private fun failure(code:Int):SyncOutcome {
        prefs.syncMessage=when(code) { 401,403->"Credencial inválida o revocada";422->"Registro rechazado: revise reloj y datos del equipo";else->"Error HTTP $code; datos conservados" }
        return if(code in listOf(401,403,400,409,422)) SyncOutcome.CONFIGURATION else SyncOutcome.RETRY
    }
    companion object { private val syncMutex=Mutex();private val saveMutex=Mutex() }
}
