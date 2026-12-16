package com.edu.eyetracking.measurement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class CameraAcquisitionTest {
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

    @Test
    fun acquisitionTracksMonotonicRotationMirrorAndLifecycleStates() {
        val provenance = CameraStreamProvenance(
            appGitSha = "0123456789abcdef",
            appVersionName = "1.0",
            engineeringDeviceProfileId = "android-api-36-test",
        )
        val acquisition = CameraAcquisitionAdapter(provenance)
        acquisition.start()
        val first = acquisition.acceptFrame(100L, 90)
        val duplicate = acquisition.acceptFrame(100L, 90)
        val invalidRotation = acquisition.acceptFrame(101L, 45)
        val second = acquisition.acceptFrame(102L, 270)

        assertEquals(90, first?.rotationDegrees)
        assertTrue(first?.frontCameraMirrored == true)
        assertNull(duplicate)
        assertNull(invalidRotation)
        assertEquals(270, second?.rotationDegrees)

        val active = acquisition.snapshot()
        assertEquals(2L, active.acceptedFrames)
        assertEquals(2L, active.ignoredFrames)
        assertEquals(CameraStreamState.ACTIVE, active.state)

        acquisition.pause()
        assertEquals(CameraStreamState.PAUSED, acquisition.snapshot().state)
        assertNull(acquisition.acceptFrame(103L, 0))
        acquisition.stop()
        assertEquals(CameraStreamState.STOPPED, acquisition.snapshot().state)
    }

    @Test
    fun deniedUnavailableAndInvalidStatesNeverExposeRawFrames() {
        val provenance = CameraStreamProvenance("abc123", "1.0", "device-v1")
        val acquisition = CameraAcquisitionAdapter(provenance)

        acquisition.denyPermission()
        assertEquals(CameraStreamState.PERMISSION_DENIED, acquisition.snapshot().state)
        acquisition.markUnavailable()
        assertEquals(CameraStreamState.CAMERA_UNAVAILABLE, acquisition.snapshot().state)
        acquisition.markInvalidFrame()
        assertEquals(CameraStreamState.INVALID_FRAME, acquisition.snapshot().state)
        assertEquals(1L, acquisition.snapshot().ignoredFrames)
        assertNull(acquisition.snapshot().latestMetadata)

        acquisition.markBackpressure()
        assertEquals(CameraStreamState.FRAME_QUEUE_OVERFLOW, acquisition.snapshot().state)
        assertEquals(2L, acquisition.snapshot().ignoredFrames)
    }

    @Test
    fun provenanceIsRequiredAndNoImageDataIsStored() {
        assertThrows(IllegalArgumentException::class.java) {
            CameraStreamProvenance("", "1.0", "device-v1")
        }
        val provenance = CameraStreamProvenance("abc123", "1.0", "device-v1")
        val snapshot = CameraAcquisitionAdapter(provenance).snapshot()
        assertEquals(provenance, snapshot.provenance)
        assertNull(snapshot.latestMetadata)
    }
}
