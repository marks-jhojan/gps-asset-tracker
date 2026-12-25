package com.example.assettracker.service
import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.assettracker.MainActivity
import com.example.assettracker.R
import com.example.assettracker.location.*
import com.example.assettracker.repository.LocationRepository
import com.example.assettracker.util.*
import com.example.assettracker.worker.SyncWorker
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
class LocationForegroundService:Service() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private lateinit var helper:LocationHelper
    private lateinit var repository:LocationRepository
    private lateinit var prefs:PreferencesManager
    private val positions=Channel<Location>(Channel.UNLIMITED)
    private var started=false
    private var stopping=false
    private var profile=SmartFrequencyProfile.CAMINANDO
    private var candidate=profile
    private var candidateCount=0
    private var changedAt=0L
    private val receiver=object:BroadcastReceiver() {
        override fun onReceive(context:Context,intent:Intent) {
            if(intent.action==Intent.ACTION_APPLICATION_RESTRICTIONS_CHANGED && !prefs.isTrackingEnabled) { stopTracking();return }
            if(started) {
                helper.startLocationUpdates(profile) { positions.trySend(it) }
                scope.launch { persistStatus(if(helper.isGpsEnabled()) "GPS_ENABLED" else "GPS_DISABLED","Cambio del proveedor de ubicación") }
            }
        }
    }
    override fun onCreate() {
        super.onCreate();prefs=PreferencesManager(this);repository=LocationRepository(this);helper=LocationHelper(this)
        val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID,"Seguimiento de equipos",NotificationManager.IMPORTANCE_LOW))
        ContextCompat.registerReceiver(this,receiver,IntentFilter().apply {
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION);addAction(Intent.ACTION_APPLICATION_RESTRICTIONS_CHANGED)
        },ContextCompat.RECEIVER_NOT_EXPORTED)
        SyncWorker.schedulePeriodicSync(this)
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(stopping) return START_NOT_STICKY
        if(intent?.action==ACTION_STOP_SERVICE) { stopTracking();return START_NOT_STICKY }
        if(!prefs.isTrackingEnabled) { stopSelf();return START_NOT_STICKY }
        try {
            if(!hasLocation(this)) { prefs.startError="Permiso de ubicación pendiente";stopSelf();return START_NOT_STICKY }
            if(Build.VERSION.SDK_INT>=29) startForeground(NOTIFICATION_ID,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(NOTIFICATION_ID,notification())
        } catch(_:Exception) { prefs.startError="Android impidió iniciar ubicación. Abra la app y revise permisos.";stopSelf();return START_NOT_STICKY }
        if(started) return START_STICKY
        started=true;prefs.isTrackingEnabled=true;prefs.startError="";TrackingState.running.value=true
        SmartLocationFilter.reset();changedAt=SystemClock.elapsedRealtime()
        helper.startLocationUpdates(profile) { positions.trySend(it) }
        scope.launch {
            for(loc in positions) {
                if(!started) continue
                TrackingState.latest.value=loc
                try { repository.saveLocation(loc) } catch(e:CancellationException) { throw e }
                catch(_:Exception) { prefs.startError="No se pudo guardar posición; revise almacenamiento" }
                if(!started) continue
                val next=SmartLocationFilter.calculateDynamicProfile(loc)
                if(next==candidate) candidateCount++ else { candidate=next;candidateCount=1 }
                if(next!=profile && candidateCount>=3 && SystemClock.elapsedRealtime()-changedAt>=120000) {
                    profile=next;prefs.frequencyProfile=next.name;changedAt=SystemClock.elapsedRealtime()
                    helper.startLocationUpdates(profile) { positions.trySend(it) }
                }
            }
        }
        scope.launch {
            persistStatus("TRACKING_STARTED","Seguimiento iniciado")
            while(isActive) {
                delay(60000)
                if(!hasLocation(this@LocationForegroundService)) { prefs.startError="Permiso de ubicación revocado";stopTracking();break }
                persistStatus("HEARTBEAT","Servicio de seguimiento en ejecución")
            }
        }
        scope.launch { NetworkMonitor.observeNetworkStatus(this@LocationForegroundService).collect {
            if(it!="DISCONNECTED") {
                SyncWorker.enqueueOneTimeSync(this@LocationForegroundService)
                repository.syncUnsyncedLocations()
            }
        } }
        return START_STICKY
    }
    private suspend fun persistStatus(type:String,message:String) {
        try { repository.sendStatusEvent(type,message) }
        catch(e:CancellationException) { throw e }
        catch(_:Exception) { prefs.startError="No se pudo guardar estado; revise almacenamiento" }
    }
    private fun stopTracking() {
        if(stopping) return
        stopping=true
        helper.stopLocationUpdates();TrackingState.running.value=false;prefs.isTrackingEnabled=false;started=false
        scope.launch {
            try { persistStatus("TRACKING_STOPPED","Seguimiento detenido") }
            finally { stopForeground(STOP_FOREGROUND_REMOVE);stopSelf() }
        }
    }
    private fun notification():Notification {
        val pending=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this,CHANNEL_ID).setContentTitle("AssetTracker")
            .setContentText("Seguimiento de ubicación activo · abra para ver el estado")
            .setSmallIcon(R.drawable.ic_location_on).setOngoing(true).setContentIntent(pending).setPriority(NotificationCompat.PRIORITY_LOW).build()
    }
    override fun onDestroy() {
        helper.stopLocationUpdates();TrackingState.running.value=false;positions.close();scope.cancel()
        runCatching { unregisterReceiver(receiver) };super.onDestroy()
    }
    override fun onBind(intent:Intent?):IBinder?=null
    companion object {
        const val CHANNEL_ID="asset_tracking_v2"
        const val NOTIFICATION_ID=1001
        const val ACTION_STOP_SERVICE="com.example.assettracker.ACTION_STOP_SERVICE"
        fun hasLocation(c:Context)=ContextCompat.checkSelfPermission(c,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(c,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
        fun startService(c:Context):Boolean=try {
            ContextCompat.startForegroundService(c,Intent(c,LocationForegroundService::class.java));true
        } catch(_:Exception) { PreferencesManager(c).startError="Abra la app para reanudar el seguimiento";false }
        fun stopService(c:Context) { c.startService(Intent(c,LocationForegroundService::class.java).setAction(ACTION_STOP_SERVICE)) }
    }
}
