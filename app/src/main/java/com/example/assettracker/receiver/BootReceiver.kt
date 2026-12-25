package com.example.assettracker.receiver
import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.assettracker.service.LocationForegroundService
import com.example.assettracker.util.PreferencesManager
import com.example.assettracker.worker.SyncWorker
class BootReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        if(intent.action !in listOf(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED,Intent.ACTION_APPLICATION_RESTRICTIONS_CHANGED)) return
        SyncWorker.schedulePeriodicSync(context);SyncWorker.enqueueOneTimeSync(context)
        val prefs=PreferencesManager(context)
        if(!prefs.isTrackingEnabled) return
        if(!LocationForegroundService.hasLocation(context) || (Build.VERSION.SDK_INT>=29 &&
            ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_BACKGROUND_LOCATION)!=PackageManager.PERMISSION_GRANTED)) {
            prefs.startError="Abra la app y conceda ubicación todo el tiempo para reanudar después de reiniciar";return
        }
        LocationForegroundService.startService(context)
    }
}
