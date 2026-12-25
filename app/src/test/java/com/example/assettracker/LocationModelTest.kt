package com.example.assettracker

import com.example.assettracker.data.LocationEntity
import com.example.assettracker.location.SmartFrequencyProfile
import com.example.assettracker.network.LocationBatchRequest
import com.example.assettracker.network.LocationRecordDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.UUID

class LocationModelTest {

    @Test
    fun testLocationEntityCreation() {
        val uuid = UUID.randomUUID().toString()
        val entity = LocationEntity(
            id = 1L,
            uuid = uuid,
            deviceId = "DEVICE_TEST123",
            deviceModel = "Example Device",
            androidVersion = "Android 13 (API 33)",
            latitude = 10.123456,
            longitude = 20.654321,
            accuracy = 4.5f,
            speed = 1.2f,
            bearing = 180f,
            altitude = 2800.0,
            batteryLevel = 85,
            isCharging = false,
            networkType = "WIFI",
            provider = "fused",
            timestamp = System.currentTimeMillis(),
            synced = false
        )

        assertEquals("DEVICE_TEST123", entity.deviceId)
        assertEquals(10.123456, entity.latitude, 0.000001)
        assertEquals(20.654321, entity.longitude, 0.000001)
        assertFalse(entity.synced)
    }

    @Test
    fun testSmartFrequencyProfileSelection() {
        val quiet = SmartFrequencyProfile.fromName("QUIETO")
        val walking = SmartFrequencyProfile.fromName("CAMINANDO")
        val vehicle = SmartFrequencyProfile.fromName("VEHICULO")
        val intensive = SmartFrequencyProfile.fromName("INTENSIVO")

        assertEquals(SmartFrequencyProfile.QUIETO, quiet)
        assertEquals(SmartFrequencyProfile.CAMINANDO, walking)
        assertEquals(SmartFrequencyProfile.VEHICULO, vehicle)
        assertEquals(SmartFrequencyProfile.INTENSIVO, intensive)

        // Fallback for unknown profile
        assertEquals(SmartFrequencyProfile.CAMINANDO, SmartFrequencyProfile.fromName("UNKNOWN"))
    }

    @Test
    fun testBatchRequestDtoMapping() {
        val dto = LocationRecordDto(
            uuid = UUID.randomUUID().toString(),
            deviceId = "DEVICE_DEV1",
            deviceModel = "Example Device",
            androidVersion = "Android 13",
            latitude = -0.22,
            longitude = 20.51,
            accuracy = 3.0f,
            speed = 0.0f,
            bearing = 0.0f,
            altitude = 2800.0,
            batteryLevel = 90,
            isCharging = true,
            networkType = "MOBILE_DATA",
            provider = "fused",
            timestamp = 1700000000000L
        )

        val batch = LocationBatchRequest(records = listOf(dto))
        assertNotNull(batch.records)
        assertEquals(1, batch.records.size)
        assertEquals("DEVICE_DEV1", batch.records[0].deviceId)
    }
}
