package com.example.assettracker.ui
import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.assettracker.location.LocationHelper
import com.example.assettracker.repository.LocationRepository
import com.example.assettracker.service.*
import com.example.assettracker.util.*
import com.example.assettracker.worker.SyncWorker
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
class MainViewModel(app:Application):AndroidViewModel(app) {
    private val context=app.applicationContext
    private val repo=LocationRepository(context)
    private val prefs=PreferencesManager(context)
    private val helper=LocationHelper(context)
    private val state=MutableStateFlow(MainUiState(deviceModel=DeviceInfoProvider.getDeviceModel(),androidVersion=DeviceInfoProvider.getAndroidVersion(),deviceId=DeviceInfoProvider.getDeviceId(context)))
    val uiState=state.asStateFlow()
    private fun format(t:Long)=if(t>0) SimpleDateFormat("HH:mm:ss dd/MM/yyyy",Locale.getDefault()).format(Date(t)) else "Nunca"
    init {
        viewModelScope.launch { repo.latestLocation.collect { loc->
            if(loc!=null && TrackingState.latest.value==null) state.update { it.copy(latitude=loc.latitude,longitude=loc.longitude,
                accuracyMeters=loc.accuracy,speedKmh=loc.speed*3.6f,provider=loc.provider,lastUpdateTime=format(loc.timestamp),hasLocationData=true) }
        } }
        viewModelScope.launch { repo.unsyncedCount.collect { n->state.update { it.copy(unsyncedCount=n) } } }
        viewModelScope.launch { repo.totalCount.collect { n->state.update { it.copy(totalRecordsCount=n) } } }
        viewModelScope.launch { while(isActive) { refreshSystemStatus();delay(2000) } }
    }
    fun refreshSystemStatus() {
        val battery=BatteryUtils.getBatteryStatus(context);val loc=TrackingState.latest.value
        val running=TrackingState.running.value
        val fresh=loc!=null && (SystemClock.elapsedRealtimeNanos()-loc.elapsedRealtimeNanos)/1000000<180000
        val fine=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
        val status=when {
            prefs.startError.isNotBlank()->prefs.startError
            !LocationForegroundService.hasLocation(context)->"Permiso de ubicación pendiente"
            !running->if(prefs.isTrackingEnabled) "Servicio detenido; pulse Reanudar" else "Seguimiento detenido"
            !helper.isGpsEnabled()->"Ubicación GPS deshabilitada"
            !fine->"Ubicación aproximada; active precisión en Ajustes"
            !fresh->"Servicio activo; sin posición reciente"
            else->"Seguimiento activo · posición reciente"
        }
        state.update { old->
            val current=if(loc==null) old else old.copy(latitude=loc.latitude,longitude=loc.longitude,accuracyMeters=loc.accuracy,
                speedKmh=loc.speed*3.6f,provider=loc.provider ?: "-",hasLocationData=true,lastUpdateTime=format(loc.time))
            current.copy(isTrackingActive=running,status=status,batteryPercentage=battery.levelPercentage,isCharging=battery.isCharging,
                networkType=NetworkMonitor.getNetworkType(context),baseUrl=prefs.baseUrl,syncStatus=prefs.syncMessage,lastSync=format(prefs.lastSyncTimestamp),profile=prefs.frequencyProfile)
        }
    }
    fun startForegroundTracking() { prefs.isTrackingEnabled=true;LocationForegroundService.startService(context);refreshSystemStatus() }
    fun stopForegroundTracking() { prefs.isTrackingEnabled=false;LocationForegroundService.stopService(context) }
    fun forceSyncNow() {
        SyncWorker.enqueueOneTimeSync(context)
        viewModelScope.launch { repo.syncUnsyncedLocations();refreshSystemStatus() }
    }
}
