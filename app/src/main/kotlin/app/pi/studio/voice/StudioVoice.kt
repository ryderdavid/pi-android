package app.pi.studio.voice

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.i18n.tr
import app.pi.remote.StudioApi
import app.pi.remote.StudioVoiceCall
import app.pi.remote.StudioVoiceException
import app.pi.remote.voiceAvailable
import app.pi.remote.voiceHear
import app.pi.remote.voiceSpeak
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The message box, as voice uses it. */
internal class VoiceBox(val text: () -> String, val fill: (String) -> Unit, val send: () -> Unit)

/** Carries out what [VoiceTalk] decides. Main thread only; at most one sound, recording or request at a time. */
internal object StudioVoice {
    /** Long enough to read a sentence and to press Stop. */
    private const val SHOW_MS = 1_200L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val talk = VoiceTalk()
    private var api: StudioApi? = null
    private var focus: VoiceFocus? = null
    private var job: Job? = null
    private var recorder: VoiceRecorder? = null
    private var recording: ByteArray? = null
    private var player: VoicePlayer? = null
    private var hearing: StudioVoiceCall? = null

    var state by mutableStateOf<VoiceState>(VoiceState.Quiet); private set
    /** Whether the Mac on the other side has voice. */
    var available by mutableStateOf(false); private set

    var box: VoiceBox? = null
    var connected: () -> Boolean = { true }
    var tell: (VoiceNote) -> Unit = {}

    suspend fun ask(context: Context, next: StudioApi?) {
        if (api !== next) { stop(); available = false }
        api = next
        if (focus == null) focus = VoiceFocus(context.applicationContext) { scope.launch { stop() } }
        available = next != null && try { withContext(Dispatchers.IO) { next.voiceAvailable() } } catch (e: CancellationException) { throw e } catch (e: Exception) { available }
    }

    fun listen(key: String, text: String) = run(talk.listen(key, text))
    fun press() = run(talk.press())
    fun stop() = run(talk.stop())
    fun see(scene: VoiceScene) = run(talk.see(scene))
    fun settled() = run(talk.settled())
    fun lost() = run(talk.lost())
    fun silent() = run(talk.silent())

    private fun run(does: List<VoiceDo>) {
        state = talk.state
        for (one in does) carry(one)
        if (talk.state == VoiceState.Quiet) focus?.release()
    }

    private fun carry(one: VoiceDo) {
        when (one) {
            VoiceDo.Hush -> hush()
            VoiceDo.Record -> work {
                val mine = VoiceRecorder().also { recorder = it }
                recording = mine.record()
                run(talk.recorded(mine.speech))
            }
            VoiceDo.Finish -> recorder?.finish()
            VoiceDo.Understand -> work { mac ->
                val sound = recording ?: return@work
                recording = null
                val text = withContext(Dispatchers.IO) { mac.voiceHear(sound).also { hearing = it }.text() }
                run(talk.understood(text, free = box?.text().isNullOrBlank(), connected()))
                if (talk.state !is VoiceState.Understood) return@work
                delay(SHOW_MS)
                run(talk.shown(box?.text().orEmpty(), connected()))
            }
            is VoiceDo.Fill -> box?.let { it.fill(listOf(it.text().trimEnd(), one.text).filter(String::isNotEmpty).joinToString(" ")) }
            VoiceDo.Send -> box?.send?.invoke()
            is VoiceDo.Say -> say(one.text)
            VoiceDo.SayCardWaits -> say(tr("有一张卡片在等你确认，请在屏幕上操作。", "A card is waiting for you. Please answer it on the screen."))
            is VoiceDo.Tell -> tell(one.note)
        }
    }

    private fun say(text: String) = work { mac ->
        val mine = VoicePlayer(mac.voiceSpeak(text)).also { player = it }
        mine.play()
        run(talk.said())
    }

    /** One piece of work. A later [hush] or another piece ends it, and then nothing more is heard from it. */
    private fun work(what: suspend (StudioApi) -> Unit) {
        val next = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val mac = api ?: throw StudioVoiceException("off")
                if (focus?.take() != true) throw NoSoundException()
                what(mac)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                // Cancelling a request ends it with an ordinary error.
                if (job !== coroutineContext[Job]) return@launch
                run(talk.failed(note(e)))
            }
        }
        job = next
        next.start()
    }

    private fun hush() {
        val was = job
        job = null
        player?.stop(); player = null
        hearing?.cancel(); hearing = null
        recorder = null; recording = null
        was?.cancel()
    }

    private fun note(e: Exception): VoiceNote = when {
        e is StudioVoiceException -> when (e.reason) {
            "off" -> VoiceNote.Off
            "limit" -> VoiceNote.Limit
            "key" -> VoiceNote.Key
            "busy" -> VoiceNote.Busy
            else -> VoiceNote.Unreachable
        }
        e is NoSoundException -> VoiceNote.NoSound
        e is IOException -> VoiceNote.Lost
        else -> VoiceNote.Unreachable
    }
}
