package com.example.assettracker.network

import com.google.gson.annotations.SerializedName

data class LocationRecordDto(
    @SerializedName("uuid") val uuid: String,
    @SerializedName("device_id") val deviceId: String,
    @SerializedName("device_model") val deviceModel: String,
    @SerializedName("android_version") val androidVersion: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("accuracy") val accuracy: Float,
    @SerializedName("speed") val speed: Float,
    @SerializedName("bearing") val bearing: Float,
    @SerializedName("altitude") val altitude: Double,
    @SerializedName("battery_level") val batteryLevel: Int,
    @SerializedName("is_charging") val isCharging: Boolean,
    @SerializedName("network_type") val networkType: String,
    @SerializedName("provider") val provider: String,
    @SerializedName("timestamp") val timestamp: Long
)

data class LocationBatchRequest(
    @SerializedName("records") val records: List<LocationRecordDto>
)

data class DeviceStatusEventDto(
    @SerializedName("uuid") val uuid: String,
    @SerializedName("device_id") val deviceId: String,
    @SerializedName("device_model") val deviceModel: String,
    @SerializedName("android_version") val androidVersion: String,
    @SerializedName("status_event") val statusEvent: String,
    @SerializedName("message") val message: String,
    @SerializedName("timestamp") val timestamp: Long,
    @SerializedName("battery_level") val batteryLevel: Int,
    @SerializedName("is_charging") val isCharging: Boolean,
    @SerializedName("network_type") val networkType: String,
    @SerializedName("gps_enabled") val gpsEnabled: Boolean,
    @SerializedName("tracking_enabled") val trackingEnabled: Boolean
)

data class SyncResponse(
    @SerializedName("status") val status: String,
    @SerializedName("received_count") val receivedCount: Int,
    @SerializedName("synced_uuids") val syncedUuids: List<String>? = null
)

data class DeviceSummaryDto(
    @SerializedName("device_id") val deviceId: String,
    @SerializedName("device_model") val deviceModel: String,
    @SerializedName("android_version") val androidVersion: String,
    @SerializedName("last_seen") val lastSeen: Long,
    @SerializedName("last_latitude") val lastLatitude: Double,
    @SerializedName("last_longitude") val lastLongitude: Double,
    @SerializedName("battery_level") val batteryLevel: Int,
    @SerializedName("is_charging") val isCharging: Boolean,
    @SerializedName("network_type") val networkType: String,
    @SerializedName("is_online") val isOnline: Boolean,
    @SerializedName("last_status_event") val lastStatusEvent: String? = null,
    @SerializedName("last_status_message") val lastStatusMessage: String? = null
)
