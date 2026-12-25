package com.example.assettracker.location
object LocationQuality {
    fun acceptable(ageMs:Long,accuracy:Float,latitude:Double,longitude:Double)=
        ageMs in 0..120000 && accuracy.isFinite() && accuracy>0 && accuracy<=100 &&
        latitude.isFinite() && latitude in -90.0..90.0 && longitude.isFinite() && longitude in -180.0..180.0
    fun shouldRecord(distance:Float,uncertainty:Float,speed:Float,elapsedMs:Long)=
        distance>=maxOf(12f,uncertainty) || speed>=0.83f || elapsedMs>=600000
}
