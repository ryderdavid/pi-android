package app.pi.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pi.runtime.WorkspaceChoice
import app.pi.session.SessionSummary
import app.pi.studio.library.ARCHIVE_UNDO_MS
import app.pi.studio.library.LibraryChange
import app.pi.studio.library.LibraryChanges
import app.pi.studio.library.SessionLibrarySync
import app.pi.studio.library.sessionRecordKey

/**
 * Local archive state for the Sessions drawer (openspec sessions-archive-and-chat-pin D1).
 *
 * Mirrors [PinnedSessionsStore]: a SharedPreferences-backed singleton with Compose state and pure,
 * JVM-testable helpers. It only records which project folders and session files the owner hid and
 * the auto-archive policy; session `.jsonl` files, `settings.json` and the Mac daemon are never
 * touched. In a Mac session the Mac keeps the record instead ([SessionLibrarySync]). Loaded lazily by the screens that need it, so cold start pays nothing.
 *
 * Keys:
 * - `archived_project_cwds`: newline-delimited canonical folder paths ([WorkspaceChoice.canonicalSessionCwd]).
 * - `archived_session_keys`: newline-delimited session keys (`summary.file.absolutePath`).
 * - `auto_archive_days`: `0` (Off, default), `7`, `14`, `30` or `90`.
 * - `auto_archive_keep_named`: named sessions stay visible under auto-archive (default `true`).
 *
 * - `drawer_view_mode`: the drawer's `Recent` / `By project` view ([DrawerViewMode], D8; default By project).
 */
internal object ArchivedSessionsStore {
    internal const val PREFS_NAME = "pi_archived_sessions.v1"
    private const val KEY_PROJECTS = "archived_project_cwds"
    private const val KEY_SESSIONS = "archived_session_keys"
    private const val KEY_AUTO_DAYS = "auto_archive_days"
    private const val KEY_KEEP_NAMED = "auto_archive_keep_named"
    // A new key: the list by what is happening is where everybody starts (openspec app-tabs D6).
    private const val KEY_VIEW_MODE = "sessions_view_mode"

    @Volatile
    private var loaded = false

    // The phone's own record: used for chats of the phone's engine, and copied to the Mac once.
    internal var ownProjects by mutableStateOf<Set<String>>(emptySet())
        private set
    internal var ownSessions by mutableStateOf<Set<String>>(emptySet())
        private set
    internal var ownDays by mutableStateOf(AUTO_ARCHIVE_OFF)
        private set
    internal var ownKeepNamed by mutableStateOf(true)
        private set

    // In a Mac session the Mac's record is shown (openspec archive-on-mac).
    val archivedProjectCwds: Set<String> get() = SessionLibrarySync.record?.projects ?: ownProjects
    /** Session IDs ([sessionRecordKey]). */
    val archivedSessionKeys: Set<String> get() = if (SessionLibrarySync.record != null) SessionLibrarySync.archivedSessions else ownSessions
    val autoArchiveDays: Int get() = SessionLibrarySync.record?.let { normalizeAutoArchiveDays(it.policyDays ?: AUTO_ARCHIVE_OFF) } ?: ownDays
    val autoArchiveKeepNamed: Boolean get() = SessionLibrarySync.record?.keepNamed ?: ownKeepNamed
    private val onMac: Boolean get() = SessionLibrarySync.record != null
    var drawerViewMode by mutableStateOf(DrawerViewMode.Recent)
        private set

    fun ensureLoaded(context: Context) {
        loadOwn(context)
        SessionLibrarySync.prime(context)
    }

    internal fun loadOwn(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = prefs(context)
            ownProjects = decodeArchivedProjectCwds(prefs.getString(KEY_PROJECTS, null))
            ownSessions = decodeArchivedSessionKeys(prefs.getString(KEY_SESSIONS, null))
            ownDays = normalizeAutoArchiveDays(prefs.getInt(KEY_AUTO_DAYS, AUTO_ARCHIVE_OFF))
            ownKeepNamed = prefs.getBoolean(KEY_KEEP_NAMED, true)
            drawerViewMode = decodeDrawerViewMode(prefs.getString(KEY_VIEW_MODE, null))
            loaded = true
        }
    }

    fun isProjectArchived(cwd: String): Boolean = WorkspaceChoice.canonicalSessionCwd(cwd) in archivedProjectCwds

    fun isSessionArchived(key: String): Boolean = sessionRecordKey(key) in archivedSessionKeys

    fun archiveProject(context: Context, cwd: String) {
        ensureLoaded(context)
        if (onMac) return send(LibraryChanges.project(SessionLibrarySync.newOp(), "archiveProject", cwd, System.currentTimeMillis()), context)
        val next = withArchivedProject(ownProjects, cwd)
        if (next != ownProjects) persistProjects(context, next)
    }

    fun unarchiveProject(context: Context, cwd: String) {
        ensureLoaded(context)
        if (onMac) return send(LibraryChanges.project(SessionLibrarySync.newOp(), "unarchiveProject", cwd, System.currentTimeMillis()), context)
        val next = withoutArchivedProject(ownProjects, cwd)
        if (next != ownProjects) persistProjects(context, next)
    }

    /** [undoable]: on the Mac the archive only takes effect after the Undo time, even if this phone is gone by then. */
    fun archiveSession(context: Context, key: String, undoable: Boolean = false) {
        ensureLoaded(context)
        if (onMac) return send(LibraryChanges.session(SessionLibrarySync.newOp(), "archive", key, System.currentTimeMillis(),
            if (undoable) ARCHIVE_UNDO_MS else 0L), context)
        val next = withArchivedSession(ownSessions, key)
        if (next != ownSessions) persistSessions(context, next)
    }

    /** Also called when a session is deleted, matching [PinnedSessionsStore.unpin]. */
    fun unarchiveSession(context: Context, key: String) {
        ensureLoaded(context)
        if (onMac) {
            if (SessionLibrarySync.record?.sessions?.containsKey(sessionRecordKey(key)) != true) return
            return send(LibraryChanges.session(SessionLibrarySync.newOp(), "unarchive", key, System.currentTimeMillis()), context)
        }
        val next = withoutArchivedSession(ownSessions, key)
        if (next != ownSessions) persistSessions(context, next)
    }

    fun setAutoArchiveDays(context: Context, days: Int) {
        ensureLoaded(context)
        val clean = normalizeAutoArchiveDays(days)
        if (onMac) return send(LibraryChanges.policy(SessionLibrarySync.newOp(), clean, autoArchiveKeepNamed, System.currentTimeMillis()), context)
        ownDays = clean
        prefs(context).edit().putInt(KEY_AUTO_DAYS, clean).apply()
    }

    fun setKeepNamed(context: Context, keep: Boolean) {
        ensureLoaded(context)
        if (onMac) return send(LibraryChanges.policy(SessionLibrarySync.newOp(), autoArchiveDays, keep, System.currentTimeMillis()), context)
        ownKeepNamed = keep
        prefs(context).edit().putBoolean(KEY_KEEP_NAMED, keep).apply()
    }

    fun setDrawerViewMode(context: Context, mode: DrawerViewMode) {
        ensureLoaded(context)
        drawerViewMode = mode
        prefs(context).edit().putString(KEY_VIEW_MODE, encodeDrawerViewMode(mode)).apply()
    }

    private fun send(change: LibraryChange?, context: Context) = SessionLibrarySync.change(context, change)

    private fun persistProjects(context: Context, next: Set<String>) {
        ownProjects = next
        prefs(context).edit().putString(KEY_PROJECTS, encodeArchivedEntries(next)).apply()
    }

    private fun persistSessions(context: Context, next: Set<String>) {
        ownSessions = next
        prefs(context).edit().putString(KEY_SESSIONS, encodeArchivedEntries(next)).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

internal const val AUTO_ARCHIVE_OFF = 0

/** The Sessions drawer's list layout (openspec sessions-archive-and-chat-pin D8). */
internal enum class DrawerViewMode(val wire: String) {
    /** By what is happening: at work, recent, older; each with its project (openspec app-tabs D6). */
    Recent("recent"),

    /** Collapsible project folders (the long-standing layout). */
    ByProject("by_project"),
}

internal fun encodeDrawerViewMode(mode: DrawerViewMode): String = mode.wire

/** Anything unknown or missing reads as [DrawerViewMode.ByProject]. */
internal fun decodeDrawerViewMode(raw: String?): DrawerViewMode {
    val clean = raw?.trim().orEmpty()
    return DrawerViewMode.entries.firstOrNull { it.wire == clean } ?: DrawerViewMode.Recent
}

/** The auto-archive choices offered in Settings, Off first. */
internal val AUTO_ARCHIVE_DAY_OPTIONS: List<Int> = listOf(AUTO_ARCHIVE_OFF, 7, 14, 30, 90)

internal const val ARCHIVE_DAY_MS: Long = 86_400_000L

/** Any value outside [AUTO_ARCHIVE_DAY_OPTIONS] reads as Off. */
internal fun normalizeAutoArchiveDays(days: Int): Int = if (days in AUTO_ARCHIVE_DAY_OPTIONS) days else AUTO_ARCHIVE_OFF

// ------------------------------------------------------------------ codec --

internal fun encodeArchivedEntries(entries: Collection<String>): String =
    entries.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")

private fun decodeLines(raw: String?, map: (String) -> String): Set<String> {
    if (raw.isNullOrBlank()) return emptySet()
    return raw.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map(map)
        .filter { it.isNotEmpty() }
        .toCollection(LinkedHashSet())
}

/** Decodes project folders, canonicalizing each so `/data/user/0` and `/data/data` aliases match. */
internal fun decodeArchivedProjectCwds(raw: String?): Set<String> = decodeLines(raw, WorkspaceChoice::canonicalSessionCwd)

internal fun decodeArchivedSessionKeys(raw: String?): Set<String> = decodeLines(raw, ::sessionRecordKey)

internal fun withArchivedProject(current: Set<String>, cwd: String): Set<String> {
    val clean = WorkspaceChoice.canonicalSessionCwd(cwd)
    return if (clean.isEmpty() || clean in current) current else current + clean
}

internal fun withoutArchivedProject(current: Set<String>, cwd: String): Set<String> =
    current - WorkspaceChoice.canonicalSessionCwd(cwd)

internal fun withArchivedSession(current: Set<String>, key: String): Set<String> {
    val clean = sessionRecordKey(key)
    return if (clean.isEmpty() || clean in current) current else current + clean
}

internal fun withoutArchivedSession(current: Set<String>, key: String): Set<String> = current - sessionRecordKey(key)

/**
 * Whether the session open in chat is hidden from the drawer by a stored archive entry: its own
 * key was archived, or its project folder ([rowCwd], the drawer row's `cwd`) was. Drives the chat
 * menu's optional Unarchive row (openspec sessions-archive-and-chat-pin D6).
 */
internal fun chatSessionArchived(
    pinKey: String,
    rowCwd: String?,
    archivedSessionKeys: Set<String>,
    archivedProjectCwds: Set<String>,
): Boolean {
    if (sessionRecordKey(pinKey) in archivedSessionKeys) return true
    val cwd = rowCwd?.takeIf { it.isNotBlank() } ?: return false
    return WorkspaceChoice.canonicalSessionCwd(cwd) in archivedProjectCwds
}

// -------------------------------------------------------- classification --

/** Why a session is hidden from the default drawer (openspec sessions-archive-and-chat-pin D2). */
internal sealed interface ArchiveReason {
    /** Its project folder was archived by the owner. */
    data object ProjectArchived : ArchiveReason

    /** The owner archived this session. */
    data object ManualSession : ArchiveReason

    /** No activity for longer than the auto-archive threshold of [days]. */
    data class AutoAged(val days: Int) : ArchiveReason
}

/**
 * Classifies one session (openspec sessions-archive-and-chat-pin D2), in this order:
 * current → visible; live/running → visible; pinned, unless the owner archived this very chat → visible;
 * project archived → [ArchiveReason.ProjectArchived]; archived by hand → [ArchiveReason.ManualSession]; then, when
 * auto-archive is on, named sessions stay visible if [keepNamed], and sessions idle for more than
 * [autoArchiveDays] are [ArchiveReason.AutoAged]. A session with no recorded activity time
 * (`lastActivityAt <= 0`) is never auto-archived, because its age is unknown.
 *
 * @param projectArchived the session's canonical folder is archived (always false for Scratch).
 * @return null when the session stays in the default drawer.
 */
internal fun classifySessionArchive(
    summary: SessionSummary,
    isCurrent: Boolean,
    isRunning: Boolean,
    isPinned: Boolean,
    projectArchived: Boolean,
    archivedSessionKeys: Set<String>,
    autoArchiveDays: Int,
    keepNamed: Boolean,
    nowMs: Long,
): ArchiveReason? {
    if (isCurrent) return null
    if (isRunning) return null
    val byHand = sessionRecordKey(summary.file.absolutePath) in archivedSessionKeys
    if (isPinned && !byHand) return null
    if (projectArchived) return ArchiveReason.ProjectArchived
    if (byHand) return ArchiveReason.ManualSession
    val days = normalizeAutoArchiveDays(autoArchiveDays)
    if (days > 0) {
        if (keepNamed && !summary.name.isNullOrBlank()) return null
        if (summary.lastActivityAt <= 0L) return null
        if (nowMs - summary.lastActivityAt > days * ARCHIVE_DAY_MS) return ArchiveReason.AutoAged(days)
    }
    return null
}

/** Why a project folder cannot be archived from its header (openspec sessions-archive-and-chat-pin D2 guardrails). */
internal enum class ProjectArchiveBlock { Scratch, Current, NoFolder }

/** Null when [group] may be archived; otherwise why not. */
internal fun projectArchiveBlock(group: SessionGroup): ProjectArchiveBlock? = when {
    group.scratch -> ProjectArchiveBlock.Scratch
    group.current -> ProjectArchiveBlock.Current
    group.cwd.isBlank() -> ProjectArchiveBlock.NoFolder
    else -> null
}

internal fun canArchiveProject(group: SessionGroup): Boolean = projectArchiveBlock(group) == null
