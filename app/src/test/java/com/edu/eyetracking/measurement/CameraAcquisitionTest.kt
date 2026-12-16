package com.edu.eyetracking.measurement

import org.junit.Assert.*
import org.junit.Test

class CameraAcquisitionTest {
    private val provenance = CameraStreamProvenance("abcdef123456", "1.1.0", "v1-android-api-36-test")
    private fun session() = CameraAcquisitionAdapter(provenance).apply { start() }
    private fun CameraAcquisitionAdapter.frame(
        ts: Long, rotation: Int = 0, width: Int = 640, height: Int = 480, readable: Boolean = true,
    ) = acceptFrame(ts, rotation, width, height, readable)

    @Test
    fun rejectsInvalidTimestampsAndExportsOnlyAggregateValues() {
        val acquisition = session()
        listOf(-1L, 123456789100L, 123456789100L, 123456789001L, 123556789100L, 123656789100L)
            .forEach { acquisition.frame(it) }
        val result = acquisition.report()
        assertEquals(3L, result.acceptedFrames)
        assertEquals(3L, result.ignoredTimestamps)
        assertEquals(200_000_000L, result.spanNanos)
        assertEquals(10.0, result.deliveredFramesPerSecond!!, 0.0001)
        assertEquals(setOf("schema_version", "kind", "accepted_frame_count", "ignored_timestamp_count",
            "rejected_geometry_count", "rejected_image_count", "first_to_last_span_ns",
            "delivered_frames_per_second", "stream_state"),
            Regex("(?m)^\\s*\"([^\"]+)\":").findAll(result.toJson()).map { it.groupValues[1] }.toSet())
        assertFalse(result.toJson().contains("123456789100"))
        assertFalse(result.toJson().contains(provenance.appGitSha))
        assertFalse(result.toJson().contains(provenance.engineeringDeviceProfileId))
    }

    @Test
    fun emptyAndSingleFrameReportsHaveNoCadence() {
        val acquisition = session()
        assertNull(acquisition.report().deliveredFramesPerSecond)
        acquisition.frame(42L)
        val result = acquisition.report()
        assertEquals(1L, result.acceptedFrames)
        assertNull(result.spanNanos)
        assertTrue(result.toJson().contains("\"delivered_frames_per_second\": null"))
    }

    @Test
    fun rotationAndSensorGeometryAreExplicitAndNotPreviewMirroring() {
        val acquisition = session()
        val first = acquisition.frame(100, 90)
        assertEquals(90, first?.rotationDegrees)
        assertEquals(640, first?.width)
        assertEquals(480, first?.height)
        assertFalse(first!!.analysisBufferMirrored)
        assertNull(acquisition.frame(101, 45))
        assertEquals(FrameRejection.INVALID_GEOMETRY, acquisition.snapshot().lastRejection)
        assertNull(acquisition.snapshot().latestMetadata)
        assertNull(acquisition.frame(102, width = 0))
        assertEquals(270, acquisition.frame(103, 270)?.rotationDegrees)
        assertEquals(CameraStreamState.ACTIVE, acquisition.snapshot().state)
        assertNull(acquisition.snapshot().lastRejection)
        assertEquals(2L, acquisition.report().acceptedFrames)
        assertEquals(2L, acquisition.report().rejectedGeometry)
    }

    @Test
    fun invalidImageDoesNotExposeStaleMetadataAndNextReadableFrameRecovers() {
        val acquisition = session()
        assertNotNull(acquisition.frame(100))
        assertNull(acquisition.frame(101, readable = false))
        val failed = acquisition.snapshot()
        assertEquals(CameraStreamState.INVALID_FRAME, failed.state)
        assertEquals(FrameRejection.INVALID_IMAGE, failed.lastRejection)
        assertNull(failed.latestMetadata)
        assertNotNull(acquisition.frame(102))
        assertEquals(CameraStreamState.ACTIVE, acquisition.snapshot().state)
        assertEquals(1L, acquisition.report().rejectedImages)
        // A readable frame can be optically occluded. Acquisition does not infer gaze or visibility.
    }

    @Test
    fun stoppedPausedDeniedAndUnavailableStreamsRejectLateFrames() {
        val acquisition = CameraAcquisitionAdapter(provenance)
        assertNull(acquisition.frame(100))
        acquisition.start()
        acquisition.frame(100)
        acquisition.pause()
        assertEquals(CameraStreamState.PAUSED, acquisition.report().streamState)
        assertNull(acquisition.frame(101))
        assertNull(acquisition.snapshot().latestMetadata)
        acquisition.stop()
        assertEquals(CameraStreamState.STOPPED, acquisition.report().streamState)
        assertNull(acquisition.frame(102))
        acquisition.denyPermission()
        assertNull(acquisition.frame(103))
        assertEquals(CameraStreamState.PERMISSION_DENIED, acquisition.report().streamState)
        acquisition.markUnavailable()
        assertNull(acquisition.frame(104))
        assertEquals(CameraStreamState.CAMERA_UNAVAILABLE, acquisition.report().streamState)
        assertEquals(1L, acquisition.report().acceptedFrames)
    }

    @Test
    fun restartingUsesNewCountersAndTimestampDomain() {
        val acquisition = session()
        acquisition.frame(500)
        acquisition.frame(499)
        acquisition.stop()
        acquisition.start()
        assertNull(acquisition.snapshot().latestMetadata)
        assertNotNull(acquisition.frame(10))
        assertEquals(1L, acquisition.report().acceptedFrames)
        assertEquals(0L, acquisition.report().ignoredTimestamps)
        assertNull(acquisition.report().spanNanos)
    }

    @Test
    fun provenanceIsRequiredAndNoImageDataIsStored() {
        assertThrows(IllegalArgumentException::class.java) {
            CameraStreamProvenance("", "1.1.0", "device-v1")
        }
        val snapshot = CameraAcquisitionAdapter(provenance).snapshot()
        assertEquals(provenance, snapshot.provenance)
        assertNull(snapshot.latestMetadata)
    }
}
