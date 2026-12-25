package com.example.assettracker.service
import android.location.Location
import kotlinx.coroutines.flow.MutableStateFlow
object TrackingState {
    val running=MutableStateFlow(false)
    val latest=MutableStateFlow<Location?>(null)
}
