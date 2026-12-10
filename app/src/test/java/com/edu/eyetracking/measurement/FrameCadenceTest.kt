package com.edu.eyetracking.measurement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameCadenceTest {
    @Test
    fun rejectsInvalidTimestampsAndExportsOnlyAggregateValues() {
        val cadence = FrameCadence()
        listOf(-1L, 123456789100L, 123456789100L, 123456789001L, 123556789100L, 123656789100L)
            .forEach(cadence::record)
        val result = cadence.snapshot()
        assertEquals(3L, result.acceptedFrames)
        assertEquals(3L, result.ignoredTimestamps)
        assertEquals(200_000_000L, result.spanNanos)
        assertEquals(10.0, result.deliveredFramesPerSecond!!, 0.0001)
        assertTrue(result.toJson().contains("\"accepted_frame_count\": 3"))
        assertFalse(result.toJson().contains("123456789100"))
        assertFalse(result.toJson().contains("device_id"))
    }

    @Test
    fun emptyAndSingleFrameReportsHaveNoCadence() {
        val cadence = FrameCadence()
        assertNull(cadence.snapshot().deliveredFramesPerSecond)
        cadence.record(42L)
        val result = cadence.snapshot()
        assertEquals(1L, result.acceptedFrames)
        assertNull(result.spanNanos)
        assertTrue(result.toJson().contains("\"delivered_frames_per_second\": null"))
    }
}
