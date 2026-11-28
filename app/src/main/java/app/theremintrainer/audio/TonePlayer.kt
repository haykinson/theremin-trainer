package app.theremintrainer.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.sin

/**
 * Plays a sine reference tone through the phone's built-in speaker, even when a USB
 * audio interface is plugged in.
 *
 * Starting and stopping fade over [FADE_SECONDS] so there's no click. Changing the
 * frequency keeps the wave's phase continuous, so switching notes is seamless.
 */
class TonePlayer(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val lock = Any()

    @Volatile private var frequency = 440.0
    @Volatile private var targetGain = 0f
    private var thread: Thread? = null

    /** Tone loudness, 0 to 1. Takes effect immediately if a tone is playing. */
    @Volatile var volume = 0.5f
        set(value) {
            field = value.coerceIn(0f, 1f)
            synchronized(lock) { if (targetGain > 0f) targetGain = field }
        }

    fun play(hz: Double) {
        synchronized(lock) {
            frequency = hz
            targetGain = volume
            if (thread == null) {
                thread = Thread(::run, "tone-out").also { it.start() }
            }
        }
    }

    fun stop() {
        targetGain = 0f
    }

    private fun run() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        val track = try {
            buildTrack()
        } catch (e: Exception) {
            Log.e(TAG, "Could not create AudioTrack", e)
            synchronized(lock) { thread = null }
            return
        }
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?.let { track.setPreferredDevice(it) }

        val block = FloatArray(BLOCK)
        // Fades run at the rate that takes full scale to silence in FADE_SECONDS.
        val gainStep = 1f / (FADE_SECONDS * SAMPLE_RATE)
        var phase = 0.0
        var gain = 0f
        try {
            track.play()
            while (true) {
                synchronized(lock) {
                    if (targetGain == 0f && gain == 0f) {
                        thread = null
                        return
                    }
                }
                val increment = 2.0 * PI * frequency / SAMPLE_RATE
                val target = targetGain
                for (i in 0 until BLOCK) {
                    gain = when {
                        gain < target -> minOf(target, gain + gainStep)
                        gain > target -> maxOf(target, gain - gainStep)
                        else -> gain
                    }
                    block[i] = (sin(phase) * gain).toFloat()
                    phase += increment
                    if (phase >= 2.0 * PI) phase -= 2.0 * PI
                }
                track.write(block, 0, BLOCK, AudioTrack.WRITE_BLOCKING)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Tone playback failed", e)
            synchronized(lock) { thread = null }
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    private fun buildTrack(): AudioTrack {
        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT
        )
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuffer, BLOCK * 4 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
    }

    companion object {
        private const val TAG = "TonePlayer"
        private const val SAMPLE_RATE = 48_000
        private const val BLOCK = 256
        private const val FADE_SECONDS = 0.02f
    }
}
