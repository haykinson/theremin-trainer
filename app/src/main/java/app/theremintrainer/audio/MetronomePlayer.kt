package app.theremintrainer.audio

import android.content.Context
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Plays a click on every beat through the phone's speaker.
 *
 * Beats are placed by counting samples in a continuous audio stream, so the timing is
 * exact regardless of how busy the phone is. A tempo change takes effect from the next
 * beat. The click is mostly noise rather than a pitched tone, so if the phone mic hears
 * it, the pitch detector doesn't mistake it for a note.
 */
class MetronomePlayer(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)

    @Volatile var bpm: Int = 80

    /** Called on the audio thread as each beat is queued, with a running beat count. */
    @Volatile var onBeat: ((Long) -> Unit)? = null

    @Volatile private var running = false
    private var thread: Thread? = null

    val isRunning: Boolean get() = running

    fun start() {
        if (running) return
        running = true
        thread = Thread(::run, "metronome").also { it.start() }
    }

    fun stop() {
        running = false
        thread?.join(300)
        thread = null
    }

    private fun run() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        val track = try {
            buildSpeakerTrack(audioManager, SAMPLE_RATE, BLOCK)
        } catch (e: Exception) {
            Log.e(TAG, "Could not create AudioTrack", e)
            running = false
            return
        }
        val block = FloatArray(BLOCK)
        var untilBeat = 0.0 // samples until the next click; 0 means click right away
        var clickPos = CLICK.size
        var beats = 0L
        try {
            track.play()
            while (running) {
                for (i in 0 until BLOCK) {
                    if (untilBeat <= 0.0) {
                        clickPos = 0
                        untilBeat += SAMPLE_RATE * 60.0 / bpm.coerceAtLeast(1)
                        onBeat?.invoke(++beats)
                    }
                    block[i] = if (clickPos < CLICK.size) CLICK[clickPos++] else 0f
                    untilBeat -= 1.0
                }
                track.write(block, 0, BLOCK, AudioTrack.WRITE_BLOCKING)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Metronome playback failed", e)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    companion object {
        private const val TAG = "MetronomePlayer"
        private const val SAMPLE_RATE = 48_000
        private const val BLOCK = 256
        const val MIN_BPM = 30
        const val MAX_BPM = 240
        const val DEFAULT_BPM = 80

        /** A short woodblock-like click: a noise burst plus a brief 1.8 kHz ping, fast decay. */
        private val CLICK: FloatArray = run {
            val length = (0.03 * SAMPLE_RATE).toInt()
            val rnd = Random(7)
            FloatArray(length) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val noise = rnd.nextDouble() * 2 - 1
                val ping = sin(2 * PI * 1800 * t)
                (0.9 * (0.6 * noise * exp(-t / 0.004) + 0.4 * ping * exp(-t / 0.006))).toFloat()
            }
        }
    }
}
