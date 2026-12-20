package app.pi.studio

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.piInteractiveSurface
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiTheme

/**
 * Persistent ordered list of pinned project folder keys, most recently pinned first
 * (openspec pinned-picker-favorites D2). Studio workspaces store their workspace ID directly
 * (`repo:...`, `worktree:...`, `knowledge`), while on-device workspaces use
 * [localFolderPinKey] (`local:<name>`) so both live cleanly in one store.
 */
internal object PinnedFoldersStore {
    private const val PREFS_NAME = "pi_pinned_folders.v1"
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
            keys = decodePinnedFolderKeys(raw)
            loaded = true
        }
    }

    fun isPinned(key: String): Boolean = key in keys

    fun toggle(context: Context, key: String): Boolean {
        ensureLoaded(context)
        val clean = key.trim()
        val next = togglePinnedFolderKey(keys, clean, MAX_PINNED)
        persist(context, next)
        return clean in next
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
            .putString(KEY_LIST, encodePinnedFolderKeys(next))
            .apply()
    }
}

/** Namespaced key for an on-device workspace so it never collides with Studio workspace IDs. */
internal fun localFolderPinKey(workspaceName: String): String = "local:${workspaceName.trim()}"

/** True when [key] identifies a Mac Studio workspace (Scratch, repo, or worktree). */
internal fun isStudioFolderKey(key: String): Boolean =
    key == SCRATCH_WORKSPACE || isCodeWorkspace(key)

/**
 * Adds [key] to the front if absent (capping at [maxPinned]), or removes it if already present.
 * Pure helper for unit tests.
 */
internal fun togglePinnedFolderKey(
    current: List<String>,
    key: String,
    maxPinned: Int = PinnedFoldersStore.MAX_PINNED,
): List<String> {
    val clean = key.trim()
    if (clean.isEmpty()) return current
    return if (clean in current) {
        current.filterNot { it == clean }
    } else {
        (listOf(clean) + current.filterNot { it == clean }).take(maxPinned.coerceAtLeast(1))
    }
}

internal fun encodePinnedFolderKeys(keys: List<String>): String =
    keys.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")

internal fun decodePinnedFolderKeys(raw: String?, maxPinned: Int = PinnedFoldersStore.MAX_PINNED): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(maxPinned.coerceAtLeast(1))
        .toList()
}

/**
 * Resolves [pinnedKeys] against [items] in pin order (most recently pinned first).
 * Missing or filtered-out folders are omitted without mutating the stored list.
 */
internal fun <T> resolvePinnedFolders(
    pinnedKeys: List<String>,
    items: List<T>,
    keyOf: (T) -> String,
): List<T> {
    if (pinnedKeys.isEmpty() || items.isEmpty()) return emptyList()
    val byKey = HashMap<String, T>(items.size)
    for (item in items) {
        byKey.putIfAbsent(keyOf(item), item)
    }
    return pinnedKeys.mapNotNull { byKey[it] }
}

/**
 * Builds the quick-switch chips shown under the empty-chat greeting: pinned Studio folders first
 * (most recently pinned first), followed by Scratch and recent code workspaces, excluding [current].
 */
internal fun welcomeQuickFolders(
    current: String?,
    pinnedKeys: List<String>,
    recents: List<String>,
    limit: Int = 4,
): List<String> {
    val studioPinned = pinnedKeys.filter { isStudioFolderKey(it) }
    return (studioPinned + listOf(SCRATCH_WORKSPACE) + recents)
        .filter { it != current }
        .distinct()
        .take(limit.coerceAtLeast(0))
}

/** Compact one-tap pin toggle button shared across folder pickers. */
@Composable
internal fun FolderPinButton(
    pinned: Boolean,
    enabled: Boolean = true,
    onToggle: () -> Unit,
) {
    val palette = PiTheme.palette
    Box(
        modifier = Modifier
            .size(30.dp)
            .piInteractiveSurface(
                depth = PiDepth.Flat,
                shape = RoundedCornerShape(8.dp),
                containerColor = if (pinned) palette.accent.copy(alpha = 0.12f) else Color.Transparent,
                borderColor = if (pinned) palette.accent.copy(alpha = 0.30f) else Color.Transparent,
                borderWidth = if (pinned) 0.5.dp else 0.dp,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = if (pinned) tr("取消置顶", "Unpin folder") else tr("置顶文件夹", "Pin folder"),
                pressedScale = PiMotion.pressScaleStrong,
                haptic = PiHaptic.Tick,
                onClick = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        PiIcon(
            icon = PiIcons.Pin,
            size = PiIconSize.Inline,
            tint = if (pinned) palette.accent else palette.dim,
            contentDescription = if (pinned) tr("取消置顶", "Unpin") else tr("置顶", "Pin"),
        )
    }
}

/** Compact Pinned section header shared across Studio folder pickers. */
@Composable
internal fun PinnedFolderHeader(count: Int, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PiIcon(
            icon = PiIcons.Pin,
            size = PiIconSize.Inline,
            tint = palette.accent,
            contentDescription = null,
        )
        Text(
            tr("已置顶", "Pinned") + " · $count",
            style = PiTheme.text.meta.copy(fontWeight = FontWeight.SemiBold),
            color = palette.accent,
        )
    }
}
