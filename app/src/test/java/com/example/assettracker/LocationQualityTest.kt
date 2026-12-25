package com.example.assettracker
import com.example.assettracker.location.LocationQuality
import org.junit.Test
import org.junit.Assert.*
class LocationQualityTest {
    @Test fun rejectsStaleAndInaccurateFixes() {
        assertFalse(LocationQuality.acceptable(120001,5f,0.0,0.0))
        assertFalse(LocationQuality.acceptable(-1,5f,0.0,0.0))
        assertFalse(LocationQuality.acceptable(0,201f,0.0,0.0))
        assertFalse(LocationQuality.acceptable(0,Float.NaN,0.0,0.0))
        assertFalse(LocationQuality.acceptable(0,5f,91.0,0.0))
    }
    @Test fun zeroCoordinatesAreValid() { assertTrue(LocationQuality.acceptable(2000,5f,0.0,0.0)) }
    @Test fun jitterDoesNotCountAsMovement() {
        assertFalse(LocationQuality.shouldRecord(15f,30f,0f,10000))
        assertTrue(LocationQuality.shouldRecord(35f,30f,0f,10000))
        assertTrue(LocationQuality.shouldRecord(0f,5f,0f,600000))
        assertTrue(LocationQuality.shouldRecord(0f,5f,1f,10000))
    }
}
