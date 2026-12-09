package com.edu.eyetracking.measurement

import kotlin.math.sqrt

/** One explicitly paired normalized image feature and screen target. */
data class CalibrationPair(val feature: NormalizedPoint, val target: NormalizedPoint)

class AffineCalibration private constructor(
    override val calibrationId: String,
    private val screenX: Coefficients,
    private val screenY: Coefficients,
) : CalibrationModel {
    private data class Coefficients(val origin: Double, val x: Double, val y: Double) {
        fun map(point: NormalizedPoint): Double = origin + x * point.x + y * point.y
    }

    override fun map(rawPoint: NormalizedPoint): NormalizedPoint =
        requireNotNull(mapOrNull(rawPoint)) { "Calibrated position lies outside the screen." }

    // Reject extrapolated off-screen coordinates rather than clamping them into valid data.
    fun mapOrNull(feature: NormalizedPoint): NormalizedPoint? {
        val x = screenX.map(feature)
        val y = screenY.map(feature)
        return if (x in -ROUNDING_TOLERANCE..(1.0 + ROUNDING_TOLERANCE) &&
            y in -ROUNDING_TOLERANCE..(1.0 + ROUNDING_TOLERANCE)
        ) {
            NormalizedPoint(x.coerceIn(0.0, 1.0), y.coerceIn(0.0, 1.0))
        } else {
            null
        }
    }

    companion object {
        const val ALGORITHM_VERSION = "centered-affine-v1"
        private const val ROUNDING_TOLERANCE = 1e-12
        private const val MIN_FEATURE_VARIANCE = 1e-8
        private const val MIN_RELATIVE_DETERMINANT = 1e-6

        fun fit(calibrationId: String, pairs: List<CalibrationPair>): AffineCalibration {
            require(calibrationId.isNotBlank())
            require(pairs.size >= 3) { "At least three paired points are required." }
            val meanX = pairs.map { it.feature.x }.average()
            val meanY = pairs.map { it.feature.y }.average()
            val xx = pairs.sumOf { (it.feature.x - meanX) * (it.feature.x - meanX) }
            val yy = pairs.sumOf { (it.feature.y - meanY) * (it.feature.y - meanY) }
            val xy = pairs.sumOf { (it.feature.x - meanX) * (it.feature.y - meanY) }
            val determinant = xx * yy - xy * xy
            require(minOf(xx, yy) / pairs.size >= MIN_FEATURE_VARIANCE &&
                determinant > xx * yy * MIN_RELATIVE_DETERMINANT
            ) { "Calibration features must span two independent dimensions." }

            fun fitAxis(axis: (NormalizedPoint) -> Double): Coefficients {
                val mean = pairs.map { axis(it.target) }.average()
                val xt = pairs.sumOf { (it.feature.x - meanX) * (axis(it.target) - mean) }
                val yt = pairs.sumOf { (it.feature.y - meanY) * (axis(it.target) - mean) }
                val x = (yy * xt - xy * yt) / determinant
                val y = (xx * yt - xy * xt) / determinant
                return Coefficients(mean - x * meanX - y * meanY, x, y)
            }

            return AffineCalibration(calibrationId, fitAxis { it.x }, fitAxis { it.y })
        }
    }
}

object SyntheticCalibrationCheck {
    private fun pair(x: Double, y: Double) = CalibrationPair(
        NormalizedPoint(x, y),
        NormalizedPoint(0.11 + 0.63 * x + 0.12 * y, 0.17 - 0.10 * x + 0.69 * y),
    )

    fun heldOutRmse(): Double {
        val fit = AffineCalibration.fit(
            "synthetic-v1",
            listOf(pair(0.1, 0.1), pair(0.9, 0.1), pair(0.1, 0.9), pair(0.9, 0.9)),
        )
        val evaluation = listOf(pair(0.4, 0.7), pair(0.5, 0.5), pair(0.8, 0.3))
        return sqrt(evaluation.map {
            val error = normalizedEuclideanError(fit.map(it.feature), it.target)
            error * error
        }.average())
    }
}
