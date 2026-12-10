package com.edu.eyetracking.measurement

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
