package app.pi.studio.agent

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the Mac says about the agent's computer. [lease]: the owner's control, if he has it. */
internal data class ComputerStatus(val state: String, val screen: Boolean, val lease: String? = null)

/** The Mac refused: control ended, somebody else has it, or the request is over. Asking again would not help. */
internal class ComputerRefused : IOException("refused")

/** The calls behind his screen. Each throws [ComputerRefused], or another [IOException] while the Mac is out of reach. */
internal interface ComputerLink {
    suspend fun status(): ComputerStatus
    suspend fun wake(): ComputerStatus
    /** The address of the screen, which is a pass for it: never written anywhere. Null while there is nothing to see. */
    suspend fun screen(lease: String?): String?
    suspend fun take(): String
    suspend fun keep(lease: String?, used: Boolean)
    /** Gives control back; with [run] it answers his request as well. */
    suspend fun give(lease: String?, run: String? = null, done: Boolean = true)
}

/**
 * The agent's screen while the owner looks at it (openspec agent-live-view D4 to D6): waking, reconnecting,
 * and the owner's control, which must neither be lost by accident nor kept by a phone that is gone.
 * Touched on one thread only.
 */
internal class AgentComputer(
    private val scope: CoroutineScope,
    private val link: ComputerLink,
    private val now: () -> Long = android.os.SystemClock::elapsedRealtime,
    private val wait: suspend (Long) -> Unit = { delay(it) },
) {
    enum class Phase { Waking, Connecting, Live, Failed }
    enum class Trouble { Refused, Ended, TooLate, Unreached }
    /** One load of the screen. Two loads can have the same address, so [serial] tells them apart. */
    data class Page(val url: String, val serial: Int, val control: Boolean)

    var phase by mutableStateOf(Phase.Connecting); private set
    var page by mutableStateOf<Page?>(null); private set
    var lease by mutableStateOf<String?>(null); private set
    /** An action of the owner is on its way. */
    var busy by mutableStateOf(false); private set
    var trouble by mutableStateOf<Trouble?>(null); private set
    var isOpen by mutableStateOf(false); private set

    private var loading: Job? = null
    private var beat: Job? = null
    private var tries = 0
    private var serial = 0
    private var liveSince = 0L
    private var used = false
    private var awaySince: Long? = null
    private var glance = false

    /** [glance]: only a look at what he does right now. It neither wakes his computer nor keeps it awake. */
    fun open(glance: Boolean = false) {
        if (isOpen) return
        this.glance = glance
        isOpen = true; awaySince = null; trouble = null; phase = Phase.Connecting
        restart()
        if (!glance) beat = scope.launch { while (true) { wait(BEAT_MS); beat() } }
    }

    /** Closing gives control back and answers nothing. */
    fun close() {
        if (!isOpen) return
        isOpen = false
        loading?.cancel(); beat?.cancel()
        val held = lease
        lease = null; page = null; busy = false; trouble = null
        // If this does not arrive, control ends by itself with Rakazo's lease.
        if (held != null) scope.launch { attempt { link.give(held) } }
    }

    /** The app left the front. Watching stops; control goes on, for a password or a code from elsewhere. */
    fun away() {
        if (!isOpen || awaySince != null) return
        awaySince = now()
        if (lease == null) { loading?.cancel(); page = null }
    }
    fun back() {
        if (!isOpen || awaySince == null) return
        awaySince = null
        if (page == null) restart() else scope.launch { beat() }
    }

    fun restart() { tries = 0; connect() }

    private fun connect() {
        loading?.cancel()
        loading = scope.launch {
            page = null
            if (phase != Phase.Waking) phase = Phase.Connecting
            try {
                var status = link.status()
                if (glance) {
                    // He has just begun, and his computer may still be starting for him.
                    for (i in 1..GLANCES) if (status.state != "running") { wait(RETRY_MS); status = link.status() }
                    if (status.state != "running") return@launch fail()
                } else if (status.state != "running") { phase = Phase.Waking; status = link.wake() }
                var url = if (status.screen) address() else null
                // A computer that has just started may need a moment before it has a picture.
                for (i in 1..5) if (url == null) { wait(RETRY_MS); url = address() }
                if (url == null) return@launch fail()
                phase = Phase.Connecting
                page = Page(url, ++serial, control = lease != null)
                wait(SILENT_MS)
                if (phase != Phase.Live) lost()
            } catch (e: IOException) { lost() }
        }
    }
    private suspend fun address(): String? {
        val held = lease ?: return link.screen(null)
        return try { link.screen(held) } catch (_: ComputerRefused) { ended(); link.screen(null) }
    }
    private fun fail() { page = null; phase = Phase.Failed }
    private fun lost() {
        if (!isOpen) return
        if (phase == Phase.Live && now() - liveSince > STEADY_MS) tries = 0
        phase = Phase.Connecting
        if (++tries > TRIES) return fail()
        loading?.cancel()
        loading = scope.launch { page = null; wait(RETRY_MS); connect() }
    }
    private fun ended() { lease = null; trouble = Trouble.Ended }

    /** A state word of the page with [serial]. What an earlier page still says does not count. */
    fun heard(serial: Int, word: String) {
        if (!isOpen || page?.serial != serial) return
        when (word) {
            "connected" -> { phase = Phase.Live; liveSince = now() }
            "failed", "disconnected" -> lost()
            "input" -> used = true
        }
    }

    private suspend fun beat() {
        val away = awaySince
        val held = lease
        if (away != null) {
            if (held == null) return
            if (now() - away > AWAY_MS) {
                lease = null; page = null; trouble = Trouble.Ended
                attempt { link.give(held) }
                return
            }
        }
        val touched = used; used = false
        try { link.keep(held, touched) }
        catch (_: ComputerRefused) { if (held != null && lease == held) { ended(); if (awaySince == null) restart() else page = null } }
        catch (_: IOException) { used = used || touched }
    }

    fun take() = act {
        val got = link.take()
        // Closed meanwhile: nobody would give this control back.
        if (isOpen) { lease = got; restart() } else link.give(got)
    }
    fun handBack() = act { link.give(lease); lease = null; if (isOpen) restart() }
    /** Answers his request [run] and closes the screen. */
    fun answer(run: String, done: Boolean, onDone: () -> Unit) = act(refused = Trouble.TooLate) {
        link.give(lease, run, done)
        lease = null
        onDone()
    }
    private fun act(refused: Trouble = Trouble.Refused, work: suspend () -> Unit) {
        if (!isOpen || busy) return
        busy = true; trouble = null
        scope.launch {
            try { work() }
            catch (_: ComputerRefused) { if (isOpen) trouble = refused }
            catch (_: IOException) { if (isOpen) trouble = Trouble.Unreached }
            busy = false
        }
    }
    private suspend fun attempt(work: suspend () -> Unit) = try { work() } catch (e: CancellationException) { throw e } catch (_: IOException) { }

    companion object {
        /** A third of Rakazo's lease. */
        const val BEAT_MS = 30_000L
        const val AWAY_MS = 10 * 60_000L
        const val RETRY_MS = 2_000L
        const val SILENT_MS = 15_000L
        const val STEADY_MS = 10_000L
        const val TRIES = 3
        const val GLANCES = 15
    }
}
