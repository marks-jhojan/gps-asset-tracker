package com.example.assettracker.location
import android.location.Location
import android.os.SystemClock
object SmartLocationFilter {
    private var last:Location?=null
    private var savedAt=0L
    fun shouldRecordLocation(loc:Location):Boolean {
        val previous=last ?: return true
        val uncertainty=maxOf(previous.accuracy,loc.accuracy)
        return LocationQuality.shouldRecord(previous.distanceTo(loc),uncertainty,
            if(loc.hasSpeed()) loc.speed else 0f,SystemClock.elapsedRealtime()-savedAt)
    }
    fun recorded(loc:Location) { last=Location(loc);savedAt=SystemClock.elapsedRealtime() }
    fun calculateDynamicProfile(loc:Location):SmartFrequencyProfile {
        if(!loc.hasSpeed()) return SmartFrequencyProfile.CAMINANDO
        val kmh=loc.speed*3.6f
        return when { kmh>60->SmartFrequencyProfile.INTENSIVO;kmh>15->SmartFrequencyProfile.VEHICULO;
            kmh>2.5->SmartFrequencyProfile.CAMINANDO;else->SmartFrequencyProfile.QUIETO }
    }
    fun reset() { last=null;savedAt=0 }
}
