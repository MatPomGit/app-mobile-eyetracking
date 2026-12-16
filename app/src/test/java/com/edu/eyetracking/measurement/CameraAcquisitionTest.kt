package com.edu.eyetracking.measurement

import android.graphics.ImageFormat
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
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

    @Test
    fun cameraProxyIsClosedWhenAcceptedOrRejectedAndStreamRecovers() {
        val acquisition = session()
        val valid = FakeImage(10L, rotation = 90)
        acquisition.analyzeImage(valid.proxy, active = true)
        assertEquals(1, valid.closeCount)
        val metadata = acquisition.snapshot().latestMetadata!!
        assertEquals(10L, metadata.monotonicTimestampNanos)
        assertEquals(90, metadata.rotationDegrees)
        assertEquals(2, metadata.width)
        assertEquals(2, metadata.height)
        assertFalse(metadata.analysisBufferMirrored)

        val unreadable = FakeImage(11L, throwOnBufferRead = true)
        acquisition.analyzeImage(unreadable.proxy, active = true)
        assertEquals(1, unreadable.closeCount)
        assertEquals(CameraStreamState.INVALID_FRAME, acquisition.snapshot().state)
        assertEquals(FrameRejection.INVALID_IMAGE, acquisition.snapshot().lastRejection)
        assertNull(acquisition.snapshot().latestMetadata)
        assertEquals(1L, acquisition.report().rejectedImages)

        val wrongFormat = FakeImage(12L, format = ImageFormat.JPEG)
        acquisition.analyzeImage(wrongFormat.proxy, active = true)
        assertEquals(1, wrongFormat.closeCount)
        assertEquals(2L, acquisition.report().rejectedImages)

        val emptyPlane = FakeImage(13L, planeSizes = listOf(4, 0, 1))
        acquisition.analyzeImage(emptyPlane.proxy, active = true)
        assertEquals(1, emptyPlane.closeCount)
        assertEquals(3L, acquisition.report().rejectedImages)

        val recovered = FakeImage(14L)
        acquisition.analyzeImage(recovered.proxy, active = true)
        assertEquals(1, recovered.closeCount)
        assertEquals(CameraStreamState.ACTIVE, acquisition.snapshot().state)
        assertEquals(2L, acquisition.report().acceptedFrames)
    }

    @Test
    fun cameraProxyIsClosedWithoutReadingWhenSessionIsInactive() {
        val acquisition = session()
        val disposed = FakeImage(10L, throwOnAnyRead = true)
        acquisition.analyzeImage(disposed.proxy, active = false)
        assertEquals(1, disposed.closeCount)
        assertEquals(0, disposed.readCount)
        acquisition.pause()
        val late = FakeImage(11L, throwOnAnyRead = true)
        acquisition.analyzeImage(late.proxy, active = true)
        assertEquals(1, late.closeCount)
        assertEquals(0, late.readCount)
        assertEquals(CameraStreamState.PAUSED, acquisition.report().streamState)
        assertEquals(0L, acquisition.report().acceptedFrames)
        assertEquals(0L, acquisition.report().rejectedImages)
    }

    /**
     * Synthetic two-by-two YUV buffer. Only the CameraX interface members used
     * by the analyzer are implemented; no Android runtime or camera is called.
     */
    private class FakeImage(
        timestamp: Long,
        format: Int = ImageFormat.YUV_420_888,
        rotation: Int = 0,
        planeSizes: List<Int> = listOf(4, 1, 1),
        throwOnBufferRead: Boolean = false,
        throwOnAnyRead: Boolean = false,
    ) {
        var closeCount = 0
            private set
        var readCount = 0
            private set

        private val info = fake<ImageInfo> { name ->
            when (name) {
                "getTimestamp" -> timestamp
                "getRotationDegrees" -> rotation
                else -> error("Unexpected ImageInfo method: $name")
            }
        }
        private val planes = planeSizes.map { size ->
            fake<ImageProxy.PlaneProxy> { name ->
                when (name) {
                    "getBuffer" -> if (throwOnBufferRead) {
                        throw IllegalStateException("Plane no longer readable")
                    } else {
                        ByteBuffer.allocate(size)
                    }
                    else -> error("Unexpected PlaneProxy method: $name")
                }
            }
        }.toTypedArray()
        val proxy = fake<ImageProxy> { name ->
            if (name == "close") {
                closeCount++
                null
            } else {
                readCount++
                if (throwOnAnyRead) throw AssertionError("Inactive stream read $name")
                when (name) {
                    "getImageInfo" -> info
                    "getWidth", "getHeight" -> 2
                    "getFormat" -> format
                    "getPlanes" -> planes
                    else -> error("Unexpected ImageProxy method: $name")
                }
            }
        }

        companion object {
            private inline fun <reified T> fake(crossinline call: (String) -> Any?): T =
                Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
                    call(method.name)
                } as T
        }
    }
}
