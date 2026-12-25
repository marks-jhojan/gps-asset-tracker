package com.example.assettracker.ui
import com.example.assettracker.BuildConfig
data class MainUiState(
    val deviceModel:String="",val androidVersion:String="",val deviceId:String="",
    val latitude:Double=0.0,val longitude:Double=0.0,val accuracyMeters:Float=0f,val speedKmh:Float=0f,
    val provider:String="-",val lastUpdateTime:String="Sin lecturas",val hasLocationData:Boolean=false,
    val isTrackingActive:Boolean=false,val batteryPercentage:Int=-1,val isCharging:Boolean=false,
    val networkType:String="DISCONNECTED",val unsyncedCount:Int=0,val totalRecordsCount:Int=0,
    val baseUrl:String="",val status:String="Detenido",val syncStatus:String="",val lastSync:String="Nunca",
    val profile:String="CAMINANDO",val appBuildTag:String="${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
)
