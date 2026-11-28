package app.theremintrainer.pitch

/**
 * Pitch detector based on the YIN algorithm (de Cheveigné and Kawahara, 2002).
 *
 * A theremin produces a near-sine tone, which YIN handles very well. Each call analyses
 * one buffer of [bufferSize] samples. Half the buffer is the comparison window and the
 * other half leaves room for lags down to [minHz].
 */
class YinPitchDetector(
    private val sampleRate: Int,
    val bufferSize: Int = 2048,
    minHz: Double = 50.0,
    maxHz: Double = 2200.0,
    private val threshold: Float = 0.15f,
) {
    data class Result(val frequency: Double, val confidence: Float)

    private val window = bufferSize / 2
    private val tauMin = maxOf(2, (sampleRate / maxHz).toInt())
    private val tauMax = minOf(window - 1, (sampleRate / minHz).toInt())
    private val diff = FloatArray(tauMax + 2)

    init {
        require(tauMin < tauMax) { "Frequency range does not fit the buffer size" }
    }

    /** Returns the detected pitch, or null when the buffer has no clear periodic tone. */
    fun detect(buffer: FloatArray): Result? {
        require(buffer.size >= bufferSize)

        // Step 1-2: difference function d(tau).
        for (tau in 1..tauMax + 1) {
            var sum = 0f
            for (j in 0 until window) {
                val delta = buffer[j] - buffer[j + tau]
                sum += delta * delta
            }
            diff[tau] = sum
        }

        // Step 3: cumulative mean normalised difference d'(tau).
        diff[0] = 1f
        var running = 0f
        for (tau in 1..tauMax + 1) {
            running += diff[tau]
            diff[tau] = if (running > 0f) diff[tau] * tau / running else 1f
        }

        // Step 4: first dip below the threshold, then walk down to its local minimum.
        var tau = tauMin
        var found = -1
        while (tau <= tauMax) {
            if (diff[tau] < threshold) {
                while (tau + 1 <= tauMax && diff[tau + 1] < diff[tau]) tau++
                found = tau
                break
            }
            tau++
        }
        if (found < 0) return null

        // Step 5: parabolic interpolation around the minimum for sub-sample accuracy.
        val refined = if (found in 1 until tauMax + 1) {
            val s0 = diff[found - 1]
            val s1 = diff[found]
            val s2 = diff[found + 1]
            val denom = s0 + s2 - 2f * s1
            if (denom != 0f) found + 0.5 * (s0 - s2) / denom else found.toDouble()
        } else {
            found.toDouble()
        }

        return Result(sampleRate / refined, (1f - diff[found]).coerceIn(0f, 1f))
    }
}
