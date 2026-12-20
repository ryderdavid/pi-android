package app.pi.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.session.SessionSummary

/**
 * Persistent ordered list of pinned session keys (`summary.file.absolutePath`), most recently
 * pinned first (openspec sessions-drawer-pinned-section D1). Backed by SharedPreferences so pins
 * survive app restarts, with pure helpers exposed for JVM unit tests.
 */
internal object PinnedSessionsStore {
    private const val PREFS_NAME = "pi_pinned_sessions.v1"
    private const val KEY_LIST = "pinned_keys"
    internal const val MAX_PINNED = 24

    @Volatile
    private var loaded = false

    var keys by mutableStateOf<List<String>>(emptyList())
        private set

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LIST, null)
            keys = decodePinnedKeys(raw)
            loaded = true
        }
    }

    fun isPinned(key: String): Boolean = key in keys

    fun toggle(context: Context, key: String): Boolean {
        ensureLoaded(context)
        val next = togglePinnedKey(keys, key, MAX_PINNED)
        persist(context, next)
        return key in next
    }

    fun unpin(context: Context, key: String) {
        ensureLoaded(context)
        if (key !in keys) return
        persist(context, keys.filterNot { it == key })
    }

    private fun persist(context: Context, next: List<String>) {
        keys = next
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, encodePinnedKeys(next))
            .apply()
    }
}

/** One resolved pinned entry ready for the drawer's top Pinned card. */
internal data class PinnedSessionEntry(
    val summary: SessionSummary,
    val group: SessionGroup,
)

/**
 * Adds [key] to the front if absent (capping at [maxPinned]), or removes it if already present.
 * Pure helper for unit tests.
 */
internal fun togglePinnedKey(current: List<String>, key: String, maxPinned: Int = PinnedSessionsStore.MAX_PINNED): List<String> {
    val clean = key.trim()
    if (clean.isEmpty()) return current
    return if (clean in current) {
        current.filterNot { it == clean }
    } else {
        (listOf(clean) + current.filterNot { it == clean }).take(maxPinned.coerceAtLeast(1))
    }
}

internal fun encodePinnedKeys(keys: List<String>): String =
    keys.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")

internal fun decodePinnedKeys(raw: String?, maxPinned: Int = PinnedSessionsStore.MAX_PINNED): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(maxPinned.coerceAtLeast(1))
        .toList()
}

/** The open session's drawer keys, resolved when the chat command center opens. */
internal data class ChatSessionKeys(val pinKey: String?, val rowCwd: String?)

/**
 * The pin key of the session open in chat (openspec sessions-archive-and-chat-pin D6): the same
 * `summary.file.absolutePath` the Sessions drawer keys on, so pinning from the chat menu and
 * from the drawer stay in sync on both local engines and Mac Studio.
 *
 * 1. A non-blank [sessionFile] (the SDK's guest path) is mapped with [hostFileOf], which is
 *    `SessionLibrary.hostFileOf`, the very mapping that builds every drawer row's `file`.
 * 2. Otherwise (or if it does not map) the row the list marks `isCurrent` is used.
 * 3. Null when neither resolves, e.g. an unsaved brand-new session.
 */
internal fun resolveActiveSessionPinKey(
    sessionFile: String?,
    hostFileOf: (String) -> java.io.File?,
    rows: List<SessionSummary>,
): String? {
    val guest = sessionFile?.trim().orEmpty()
    if (guest.isNotEmpty()) {
        runCatching { hostFileOf(guest) }.getOrNull()?.absolutePath?.let { return it }
    }
    return rows.firstOrNull { it.isCurrent }?.file?.absolutePath
}

/**
 * Resolves [pinnedKeys] against [groups] in pin order (most recently pinned first).
 * Missing or filtered-out sessions are omitted without mutating the stored list.
 */
internal fun resolvePinnedSessions(
    pinnedKeys: List<String>,
    groups: List<SessionGroup>,
): List<PinnedSessionEntry> {
    if (pinnedKeys.isEmpty() || groups.isEmpty()) return emptyList()
    val byPath = HashMap<String, PinnedSessionEntry>()
    for (group in groups) {
        for (row in group.rows) {
            byPath.putIfAbsent(row.file.absolutePath, PinnedSessionEntry(row, group))
        }
    }
    return pinnedKeys.mapNotNull { byPath[it] }
}
