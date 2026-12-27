package app.pi.studio.voice

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import app.pi.remote.StudioVoiceCall
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private val SPEECH: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

/** This phone cannot record or play now. */
internal class NoSoundException : IOException("no sound")

/** One recording. It is held in memory only and goes with this object. */
internal class VoiceRecorder {
    @Volatile private var finished = false
    var speech = false; private set

    /** The owner says that he is done. */
    fun finish() { finished = true }

    @SuppressLint("MissingPermission") // Asked for by VoiceTalkButton; without it this fails as NoSoundException.
    suspend fun record(): ByteArray = withContext(Dispatchers.IO) {
        val frame = ShortArray(StudioVoiceCall.HEAR_RATE * SilenceWatch.FRAME_MS / 1000)
        val least = AudioRecord.getMinBufferSize(StudioVoiceCall.HEAR_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val mic = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, StudioVoiceCall.HEAR_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(least, frame.size * 2 * 10))
        } catch (e: RuntimeException) { throw NoSoundException() }
        try {
            if (mic.state != AudioRecord.STATE_INITIALIZED) throw NoSoundException()
            mic.startRecording()
            if (mic.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw NoSoundException()
            val sound = ByteArrayOutputStream()
            val bytes = ByteBuffer.allocate(frame.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            val watch = SilenceWatch()
            while (!finished) {
                currentCoroutineContext().ensureActive()
                val n = mic.read(frame, 0, frame.size)
                if (n < 0) throw NoSoundException()
                bytes.clear()
                for (i in 0 until n) bytes.putShort(frame[i])
                sound.write(bytes.array(), 0, n * 2)
                val verdict = watch.hear(SilenceWatch.level(frame, n))
                speech = watch.speech
                if (verdict != SilenceWatch.Verdict.Go) break
            }
            // He pressed: then a low voice counts as well.
            if (finished) speech = true
            sound.toByteArray()
        } catch (e: IllegalStateException) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            throw NoSoundException()
        } finally {
            runCatching { mic.stop() }
            mic.release()
        }
    }
}

/** Plays one answer while it still arrives. */
internal class VoicePlayer(private val call: StudioVoiceCall) {
    @Volatile private var track: AudioTrack? = null
    @Volatile private var stopped = false

    /** Silent at once, from any thread. The Mac stops asking for more. */
    fun stop() {
        stopped = true
        track?.let { runCatching { it.pause(); it.flush() } }
        call.cancel()
    }

    /** Returns when the last word was heard. */
    suspend fun play() = withContext(Dispatchers.IO) {
        val sound = call.sound() ?: return@withContext
        sound.use {
            val rate = StudioVoiceCall.SPEAK_RATE
            val least = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val out = try {
                AudioTrack.Builder().setAudioAttributes(SPEECH)
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    // One second, so that a short gap in the connection is not heard.
                    .setBufferSizeInBytes(maxOf(least, rate * 2)).setTransferMode(AudioTrack.MODE_STREAM).build()
            } catch (e: RuntimeException) { throw NoSoundException() }
            track = out
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) out.setStartThresholdInFrames(rate / 4)
                if (stopped) return@use
                out.play()
                val buffer = ByteArray(4096)
                var frames = 0L
                var odd = 0
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = sound.read(buffer, odd, buffer.size - odd)
                    if (n < 0) break
                    // Only whole samples: half of one stays for the next round.
                    val whole = (odd + n) / 2 * 2
                    var at = 0
                    while (at < whole && !stopped) {
                        val wrote = out.write(buffer, at, whole - at)
                        if (wrote < 0) throw NoSoundException()
                        at += wrote
                    }
                    odd = odd + n - whole
                    if (odd == 1) buffer[0] = buffer[whole]
                    frames += whole / 2
                }
                // What is still in the buffer is played out.
                out.stop()
                var left = (frames * 1000 / rate).coerceAtMost(1_500) + 500
                while (!stopped && left > 0 && out.playbackHeadPosition.toLong() and 0xffffffffL < frames) { delay(40); left -= 40 }
            } catch (e: IllegalStateException) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                throw NoSoundException()
            } finally {
                track = null
                runCatching { out.pause(); out.flush() }
                out.release()
            }
        }
    }
}

/** The phone's sound is ours until [release]. [onTaken]: a call, another app, or the headphones were pulled out. */
internal class VoiceFocus(private val context: Context, private val onTaken: () -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(SPEECH)
        // The sound of a notification only makes ours quieter.
        .setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onTaken() }.build()
    private var noisy: BroadcastReceiver? = null

    fun take(): Boolean {
        if (noisy != null) return true
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        noisy = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) = onTaken() }
            .also { ContextCompat.registerReceiver(context, it, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED) }
        return true
    }
    fun release() {
        val was = noisy ?: return
        noisy = null
        runCatching { context.unregisterReceiver(was) }
        audio.abandonAudioFocusRequest(request)
    }
}
