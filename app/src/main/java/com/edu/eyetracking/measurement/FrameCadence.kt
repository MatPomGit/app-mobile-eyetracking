package com.edu.eyetracking.measurement

enum class CameraStreamState {
    STOPPED, ACTIVE, PAUSED, PERMISSION_DENIED, CAMERA_UNAVAILABLE, INVALID_FRAME,
}

enum class FrameRejection { INVALID_TIMESTAMP, INVALID_GEOMETRY, INVALID_IMAGE }

data class CameraStreamProvenance(
    val appGitSha: String,
    val appVersionName: String,
    val engineeringDeviceProfileId: String,
    val timestampDomain: String = "camerax-camera-monotonic-ns-v1",
) {
    init {
        require(appGitSha.isNotBlank())
        require(appVersionName.isNotBlank())
        require(engineeringDeviceProfileId.isNotBlank())
        require(timestampDomain.isNotBlank())
    }
}

/** Sensor buffer coordinates, not mirrored preview coordinates. Visibility is not assessed. */
data class CameraFrameMetadata(
    val monotonicTimestampNanos: Long,
    val rotationDegrees: Int,
    val width: Int,
    val height: Int,
    val analysisBufferMirrored: Boolean = false,
) {
    init {
        require(monotonicTimestampNanos >= 0)
        require(rotationDegrees in setOf(0, 90, 180, 270))
        require(width > 0 && height > 0)
    }
}

/** One camera stream. All calls are confined to the main executor. No images are retained. */
internal class CameraAcquisitionAdapter(private val provenance: CameraStreamProvenance) {
    private var state = CameraStreamState.STOPPED
    private var firstTimestamp: Long? = null
    private var latestTimestamp: Long? = null
    private var acceptedFrames = 0L
    private var rejectedTimestamps = 0L
    private var rejectedGeometry = 0L
    private var rejectedImages = 0L
    private var latestMetadata: CameraFrameMetadata? = null
    private var lastRejection: FrameRejection? = null

    val isAcquiring: Boolean
        get() = state == CameraStreamState.ACTIVE || state == CameraStreamState.INVALID_FRAME

    fun start() {
        firstTimestamp = null
        latestTimestamp = null
        acceptedFrames = 0
        rejectedTimestamps = 0
        rejectedGeometry = 0
        rejectedImages = 0
        latestMetadata = null
        lastRejection = null
        state = CameraStreamState.ACTIVE
    }

    private fun finish(next: CameraStreamState) {
        state = next
        latestMetadata = null
    }

    fun pause() = finish(CameraStreamState.PAUSED)
    fun stop() = finish(CameraStreamState.STOPPED)
    fun denyPermission() = finish(CameraStreamState.PERMISSION_DENIED)
    fun markUnavailable() = finish(CameraStreamState.CAMERA_UNAVAILABLE)

    private fun reject(reason: FrameRejection): CameraFrameMetadata? {
        when (reason) {
            FrameRejection.INVALID_TIMESTAMP -> rejectedTimestamps++
            FrameRejection.INVALID_GEOMETRY -> rejectedGeometry++
            FrameRejection.INVALID_IMAGE -> rejectedImages++
        }
        lastRejection = reason
        finish(CameraStreamState.INVALID_FRAME)
        return null
    }

    fun rejectUnreadableImage() {
        if (isAcquiring) reject(FrameRejection.INVALID_IMAGE)
    }

    fun acceptFrame(
        timestampNanos: Long,
        rotationDegrees: Int,
        width: Int,
        height: Int,
        readableImage: Boolean,
    ): CameraFrameMetadata? {
        if (!isAcquiring) return null
        val previous = latestTimestamp
        if (timestampNanos < 0 || (previous != null && timestampNanos <= previous)) {
            return reject(FrameRejection.INVALID_TIMESTAMP)
        }
        if (rotationDegrees !in setOf(0, 90, 180, 270) || width <= 0 || height <= 0) {
            return reject(FrameRejection.INVALID_GEOMETRY)
        }
        if (!readableImage) return reject(FrameRejection.INVALID_IMAGE)

        val metadata = CameraFrameMetadata(timestampNanos, rotationDegrees, width, height)
        if (firstTimestamp == null) firstTimestamp = timestampNanos
        latestTimestamp = timestampNanos
        latestMetadata = metadata
        acceptedFrames++
        state = CameraStreamState.ACTIVE
        lastRejection = null
        return metadata
    }

    fun snapshot(): CameraAcquisitionSnapshot = CameraAcquisitionSnapshot(
        provenance, state, latestMetadata, lastRejection, report(),
    )

    fun report(): CameraDiagnosticReport {
        val start = firstTimestamp
        val end = latestTimestamp
        return CameraDiagnosticReport(
            acceptedFrames, rejectedTimestamps, rejectedGeometry, rejectedImages,
            if (start != null && end != null && end > start) end - start else null,
            state,
        )
    }
}

internal data class CameraAcquisitionSnapshot(
    val provenance: CameraStreamProvenance,
    val state: CameraStreamState,
    val latestMetadata: CameraFrameMetadata?,
    val lastRejection: FrameRejection?,
    val report: CameraDiagnosticReport,
)

internal data class CameraDiagnosticReport(
    val acceptedFrames: Long,
    val ignoredTimestamps: Long,
    val rejectedGeometry: Long,
    val rejectedImages: Long,
    val spanNanos: Long?,
    val streamState: CameraStreamState,
) {
    val deliveredFramesPerSecond: Double?
        get() = spanNanos?.let { (acceptedFrames - 1) * 1_000_000_000.0 / it }

    // Fixed aggregate schema. No absolute timestamps, identifiers or image data.
    fun toJson(): String = """
        {
          "schema_version": 2,
          "kind": "front_camera_diagnostics",
          "accepted_frame_count": ${acceptedFrames},
          "ignored_timestamp_count": ${ignoredTimestamps},
          "rejected_geometry_count": ${rejectedGeometry},
          "rejected_image_count": ${rejectedImages},
          "first_to_last_span_ns": ${spanNanos},
          "delivered_frames_per_second": ${deliveredFramesPerSecond},
          "stream_state": "${streamState.name}"
        }
    """.trimIndent() + "\n"
}
