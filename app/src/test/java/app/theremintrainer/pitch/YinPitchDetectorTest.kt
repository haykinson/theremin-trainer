package app.theremintrainer.pitch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class YinPitchDetectorTest {
    private val sr = 48_000
    private val detector = YinPitchDetector(sr)

    private fun sine(hz: Double, amp: Double = 0.5, noise: Double = 0.0, seed: Int = 1): FloatArray {
        val rnd = Random(seed)
        return FloatArray(2048) { i ->
            (amp * sin(2 * PI * hz * i / sr) + noise * (rnd.nextDouble() * 2 - 1)).toFloat()
        }
    }

    private fun centsBetween(a: Double, b: Double) = abs(1200 * kotlin.math.ln(a / b) / kotlin.math.ln(2.0))

    @Test
    fun detectsSinesAcrossThereminRangeWithinTwoCents() {
        for (hz in listOf(55.0, 65.41, 110.0, 220.0, 261.63, 440.0, 466.16, 880.0, 1318.5, 2093.0)) {
            val result = detector.detect(sine(hz))
            assertNotNull("no pitch for $hz Hz", result)
            val err = centsBetween(result!!.frequency, hz)
            assert(err < 2.0) { "$hz Hz detected as ${result.frequency} ($err cents off)" }
        }
    }

    @Test
    fun toleratesModerateNoise() {
        val result = detector.detect(sine(330.0, amp = 0.3, noise = 0.05))
        assertNotNull(result)
        assert(centsBetween(result!!.frequency, 330.0) < 5.0)
    }

    @Test
    fun quietSignalStillDetected() {
        val result = detector.detect(sine(440.0, amp = 0.01))
        assertEquals(440.0, result!!.frequency, 0.5)
    }

    @Test
    fun whiteNoiseHasNoPitch() {
        val rnd = Random(42)
        val noise = FloatArray(2048) { (rnd.nextDouble() * 2 - 1).toFloat() * 0.3f }
        assertNull(detector.detect(noise))
    }
}
