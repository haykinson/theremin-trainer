package app.theremintrainer.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Records mono audio and hands overlapping analysis windows to [onWindow].
 *
 * A USB audio interface (such as the iRig) is used whenever one is plugged in. Otherwise
 * the phone's built-in mic is used. Plugging or unplugging the interface while recording
 * switches over automatically.
 */
class AudioInput(
    context: Context,
    private val windowSize: Int,
    private val hopSize: Int,
    /** Called on the recording thread with the latest [windowSize] samples. */
    private val onWindow: (FloatArray) -> Unit,
    /** Called on the recording thread whenever recording (re)starts on a device. */
    private val onSourceChanged: (Source) -> Unit,
) {
    data class Source(val name: String, val isUsb: Boolean, val sampleRate: Int)

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var running = false
    private var worker: Worker? = null
    private var currentDeviceId: Int? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = reselect()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = reselect()
    }

    /** When false, the phone mic is used even if a USB interface is plugged in. Main thread only. */
    var allowUsb = true
        set(value) {
            if (field == value) return
            field = value
            reselect()
        }

    /** Must be called on the main thread, with RECORD_AUDIO already granted. */
    fun start() {
        if (running) return
        running = true
        // Registering delivers an initial onAudioDevicesAdded, which starts recording.
        audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        reselect()
    }

    fun stop() {
        if (!running) return
        running = false
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
        stopWorker()
    }

    private fun reselect() {
        if (!running) return
        val device = pickDevice()
        if (worker != null && device?.id == currentDeviceId) return
        stopWorker()
        currentDeviceId = device?.id
        worker = Worker(device).also { it.start() }
    }

    private fun pickDevice(): AudioDeviceInfo? {
        val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        return inputs.firstOrNull { allowUsb && it.type in USB_TYPES }
            ?: inputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
    }

    private fun stopWorker() {
        worker?.let {
            it.active = false
            it.join(500)
        }
        worker = null
    }

    private inner class Worker(private val device: AudioDeviceInfo?) : Thread("audio-in") {
        @Volatile var active = true

        @SuppressLint("MissingPermission")
        override fun run() {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
            val record = createRecord() ?: return
            try {
                device?.let { record.setPreferredDevice(it) }
                record.startRecording()
                val isUsb = device?.type in USB_TYPES
                val name = if (isUsb) {
                    device?.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB audio"
                } else {
                    "Phone mic"
                }
                onSourceChanged(Source(name, isUsb, record.sampleRate))

                val window = FloatArray(windowSize)
                val hop = FloatArray(hopSize)
                var filled = 0
                while (active) {
                    val n = record.read(hop, 0, hopSize, AudioRecord.READ_BLOCKING)
                    if (n <= 0) {
                        if (n < 0) Log.w(TAG, "AudioRecord.read error $n")
                        continue
                    }
                    // Slide the window left and append the new samples.
                    System.arraycopy(window, n, window, 0, windowSize - n)
                    System.arraycopy(hop, 0, window, windowSize - n, n)
                    filled = minOf(windowSize, filled + n)
                    if (filled == windowSize) onWindow(window)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Recording failed", e)
            } finally {
                runCatching { record.stop() }
                record.release()
            }
        }

        @SuppressLint("MissingPermission")
        private fun createRecord(): AudioRecord? {
            // UNPROCESSED turns off automatic gain and noise suppression, which would
            // otherwise distort the pitch. VOICE_RECOGNITION is the next-cleanest option.
            val unprocessed = audioManager.getProperty(
                AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED
            ) == "true"
            val sources = listOfNotNull(
                MediaRecorder.AudioSource.UNPROCESSED.takeIf { unprocessed },
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC,
            )
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT
            )
            val bufferBytes = maxOf(minBuffer, hopSize * 4 * 4)
            for (source in sources) {
                try {
                    val record = AudioRecord.Builder()
                        .setAudioSource(source)
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(bufferBytes)
                        .build()
                    if (record.state == AudioRecord.STATE_INITIALIZED) return record
                    record.release()
                } catch (e: Exception) {
                    Log.w(TAG, "Audio source $source unavailable", e)
                }
            }
            Log.e(TAG, "No usable audio source")
            return null
        }
    }

    companion object {
        private const val TAG = "AudioInput"
        const val SAMPLE_RATE = 48_000
        private val USB_TYPES = setOf(
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
        )
    }
}
