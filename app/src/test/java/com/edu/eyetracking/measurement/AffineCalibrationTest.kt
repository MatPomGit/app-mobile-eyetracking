package com.edu.eyetracking.measurement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AffineCalibrationTest {
    private fun identity(x: Double, y: Double) =
        NormalizedPoint(x, y).let { CalibrationPair(it, it) }

    @Test
    fun recoversKnownCrossAxisMappingOnHeldOutPoints() {
        assertTrue(SyntheticCalibrationCheck.heldOutRmse() < 1e-12)
    }

    @Test
    fun rejectsInsufficientAndCollinearFeatures() {
        assertThrows(IllegalArgumentException::class.java) {
            AffineCalibration.fit("test", listOf(identity(0.0, 0.0), identity(1.0, 1.0)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AffineCalibration.fit("test", listOf(identity(0.0, 0.0), identity(0.5, 0.5), identity(1.0, 1.0)))
        }
    }

    @Test
    fun rejectsOffscreenPredictionWithoutInventingAReading() {
        val model = AffineCalibration.fit("test", listOf(
            CalibrationPair(NormalizedPoint(0.25, 0.25), NormalizedPoint(0.0, 0.0)),
            CalibrationPair(NormalizedPoint(0.75, 0.25), NormalizedPoint(1.0, 0.0)),
            CalibrationPair(NormalizedPoint(0.25, 0.75), NormalizedPoint(0.0, 1.0)),
        ))
        assertNull(model.mapOrNull(NormalizedPoint(0.0, 0.0)))
        assertEquals(NormalizedPoint(1.0, 1.0), model.map(NormalizedPoint(0.75, 0.75)))
    }
}
