package app.pi.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.remote.Workspace
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The projects on the Mac, without which a session of another project cannot be opened (openspec build-from-main D6).
 * Kept between openings of the drawer, so that a lost request does not close them off.
 */
internal object StudioProjects {
    private var known by mutableStateOf<Pair<String, StudioWorkspaceIndex>?>(null)
    private val pauses = longArrayOf(1_000, 2_000, 4_000, 8_000, 15_000)

    fun of(host: String): StudioWorkspaceIndex? = known?.takeIf { it.first == host }?.second

    fun update(host: String, workspaces: List<Workspace>) {
        known = host to StudioWorkspaceIndex(workspaces)
    }

    /** Reads the list again, and goes on until the Mac answers. What is known stays until then. */
    suspend fun read(host: String, ask: () -> List<Workspace>) {
        var failures = 0
        while (true) {
            val index = try {
                withContext(Dispatchers.IO) { StudioWorkspaceIndex(ask()) }
            } catch (stopped: CancellationException) {
                throw stopped
            } catch (_: Exception) {
                null
            }
            if (index != null) {
                known = host to index
                return
            }
            delay(pauses[failures++.coerceAtMost(pauses.lastIndex)])
        }
    }
}
