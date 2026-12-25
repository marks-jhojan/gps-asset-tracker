package com.example.assettracker.location
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.location.*
class LocationHelper(context:Context) {
    private val manager=context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fused=if(GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)==ConnectionResult.SUCCESS)
        LocationServices.getFusedLocationProviderClient(context) else null
    private val handler=Handler(Looper.getMainLooper())
    private var callback:LocationCallback?=null
    private var listener:LocationListener?=null
    private var generation=0
    private var lastNanos=0L
    private var lastFixElapsed=0L
    private var fallback=false
    private fun emit(loc:Location,gen:Int,receive:(Location)->Unit) {
        val age=(SystemClock.elapsedRealtimeNanos()-loc.elapsedRealtimeNanos)/1000000
        if(gen!=generation || !loc.hasAccuracy() || !LocationQuality.acceptable(age,loc.accuracy,loc.latitude,loc.longitude)) return
        if(lastNanos!=0L && loc.elapsedRealtimeNanos-lastNanos<2_000_000_000L) return
        lastNanos=loc.elapsedRealtimeNanos;lastFixElapsed=SystemClock.elapsedRealtime();receive(loc)
    }
    @SuppressLint("MissingPermission")
    fun startLocationUpdates(profile:SmartFrequencyProfile,receive:(Location)->Unit) {
        stopLocationUpdates(); val gen=generation;val started=SystemClock.elapsedRealtime();fallback=false
        if(fused!=null) {
            val cb=object:LocationCallback() { override fun onLocationResult(result:LocationResult) {
                for(loc in result.locations) emit(loc,gen,receive)
            } };callback=cb
            val request=LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY,profile.intervalMs)
                .setMinUpdateIntervalMillis(profile.fastestIntervalMs).setMinUpdateDistanceMeters(0f)
                .setWaitForAccurateLocation(true).build()
            try { fused.requestLocationUpdates(request,cb,Looper.getMainLooper()).addOnFailureListener {
                if(gen==generation) native(profile,gen,receive)
            } } catch(_:Exception) { native(profile,gen,receive) }
        } else native(profile,gen,receive)
        handler.postDelayed(object:Runnable {
            override fun run() {
                if(gen!=generation) return
                if(!fallback && SystemClock.elapsedRealtime()-maxOf(lastFixElapsed,started)>maxOf(45000,profile.intervalMs*2)) {
                    callback?.let { runCatching { fused?.removeLocationUpdates(it) } };callback=null
                    native(profile,gen,receive)
                }
                handler.postDelayed(this,15000)
            }
        },15000)
    }
    @SuppressLint("MissingPermission")
    private fun native(profile:SmartFrequencyProfile,gen:Int,receive:(Location)->Unit) {
        if(fallback || gen!=generation) return
        fallback=true
        val l=object:LocationListener {
            override fun onLocationChanged(location:Location) { emit(location,gen,receive) }
            override fun onProviderEnabled(provider:String) {}
            override fun onProviderDisabled(provider:String) {}
            @Deprecated("Legacy") override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?) {}
        };listener=l
        for(provider in listOf(LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER)) {
            if(manager.allProviders.contains(provider)) runCatching {
                manager.requestLocationUpdates(provider,profile.intervalMs,0f,l,Looper.getMainLooper())
            }
        }
    }
    fun stopLocationUpdates() {
        generation++;handler.removeCallbacksAndMessages(null)
        callback?.let { runCatching { fused?.removeLocationUpdates(it) } };callback=null
        listener?.let { runCatching { manager.removeUpdates(it) } };listener=null
    }
    fun isGpsEnabled()=runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
    fun isNetworkLocationEnabled()=runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
}
