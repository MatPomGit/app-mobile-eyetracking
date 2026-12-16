package com.edu.eyetracking.measurement

import android.graphics.ImageFormat
import androidx.camera.core.ImageProxy

/** Consume the proxy synchronously on the main executor, without retaining its buffers. */
internal fun CameraAcquisitionAdapter.analyzeImage(image: ImageProxy, active: Boolean) {
    try {
        if (!active || !isAcquiring) return

        val info = image.imageInfo
        val readable = if (image.format == ImageFormat.YUV_420_888) {
            val planes = image.planes
            planes.size == 3 && planes.all { it.buffer.hasRemaining() }
        } else {
            false
        }
        acceptFrame(
            info.timestamp,
            info.rotationDegrees,
            image.width,
            image.height,
            readable,
        )
    } catch (_: IllegalStateException) {
        // CameraX may no longer expose a readable image or plane.
        rejectUnreadableImage()
    } finally {
        image.close()
    }
}
