package com.edu.eyetracking.measurement

enum class CameraStreamState {
    STOPPED,
    ACTIVE,
    PAUSED,
    PERMISSION_DENIED,
    CAMERA_UNAVAILABLE,
    FRAME_QUEUE_OVERFLOW,
    INVALID_FRAME,
}

data class CameraStreamProvenance(
    val appGitSha: String,
    val appVersionName: String,
    val engineeringDeviceProfileId: String,
) {
    init {
        require(appGitSha.isNotBlank())
        require(appVersionName.isNotBlank())
        require(engineeringDeviceProfileId.isNotBlank())
    }
}

data class CameraFrameMetadata(
    val monotonicTimestampNanos: Long,
    val rotationDegrees: Int,
    val frontCameraMirrored: Boolean = true,
) {
    init {
        require(monotonicTimestampNanos >= 0)
        require(rotationDegrees in setOf(0, 90, 180, 270))
    }
}

internal class CameraAcquisitionAdapter(private val provenance: CameraStreamProvenance) {
    private var state = CameraStreamState.STOPPED
    private var latestTimestamp: Long? = null
    private var acceptedFrames = 0L
    private var ignoredFrames = 0L
    private var latestMetadata: CameraFrameMetadata? = null

    fun start() {
        state = CameraStreamState.ACTIVE
    }

    fun pause() {
        state = CameraStreamState.PAUSED
    }

    fun stop() {
        state = CameraStreamState.STOPPED
    }

    fun denyPermission() {
        state = CameraStreamState.PERMISSION_DENIED
    }

    fun markUnavailable() {
        state = CameraStreamState.CAMERA_UNAVAILABLE
    }

    fun markBackpressure() {
        ignoredFrames++
        state = CameraStreamState.FRAME_QUEUE_OVERFLOW
    }

    fun markInvalidFrame() {
        ignoredFrames++
        state = CameraStreamState.INVALID_FRAME
    }

    fun acceptFrame(timestampNanos: Long, rotationDegrees: Int): CameraFrameMetadata? {
        if (state != CameraStreamState.ACTIVE) return null
        val previous = latestTimestamp
        if (timestampNanos < 0 || (previous != null && timestampNanos <= previous)) {
            ignoredFrames++
            return null
        }
        if (rotationDegrees !in setOf(0, 90, 180, 270)) {
            ignoredFrames++
            return null
        }

        val metadata = CameraFrameMetadata(timestampNanos, rotationDegrees)
        latestTimestamp = timestampNanos
        latestMetadata = metadata
        acceptedFrames++
        return metadata
    }

    fun snapshot(): CameraAcquisitionSnapshot = CameraAcquisitionSnapshot(
        provenance = provenance,
        state = state,
        acceptedFrames = acceptedFrames,
        ignoredFrames = ignoredFrames,
        latestMetadata = latestMetadata,
    )
}

data class CameraAcquisitionSnapshot(
    val provenance: CameraStreamProvenance,
    val state: CameraStreamState,
    val acceptedFrames: Long,
    val ignoredFrames: Long,
    val latestMetadata: CameraFrameMetadata?,
)

/** Aggregate timestamps of frames delivered to the analyzer; never reads the image planes. */
internal class FrameCadence {
    private var first: Long? = null
    private var latest: Long? = null
    private var accepted = 0L
    private var ignored = 0L

    fun record(timestampNanos: Long) {
        val previous = latest
        if (timestampNanos < 0 || (previous != null && timestampNanos <= previous)) {
            ignored++
            return
        }
        if (first == null) first = timestampNanos
        latest = timestampNanos
        accepted++
    }

    fun snapshot(): CameraDiagnosticReport {
        val start = first
        val end = latest
        return CameraDiagnosticReport(
            accepted, ignored, if (start != null && end != null && end > start) end - start else null,
        )
    }
}

internal data class CameraDiagnosticReport(
    val acceptedFrames: Long,
    val ignoredTimestamps: Long,
    val spanNanos: Long?,
) {
    val deliveredFramesPerSecond: Double?
        get() = spanNanos?.let { (acceptedFrames - 1) * 1_000_000_000.0 / it }

    // Fixed schema and number-only fields. No absolute timestamps, identifiers or image data.
    fun toJson(): String = """
        {
          "schema_version": 1,
          "kind": "front_camera_diagnostics",
          "accepted_frame_count": ${acceptedFrames},
          "ignored_timestamp_count": ${ignoredTimestamps},
          "first_to_last_span_ns": ${spanNanos},
          "delivered_frames_per_second": ${deliveredFramesPerSecond}
        }
    """.trimIndent() + "\n"
}
