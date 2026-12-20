package app.pi.ui.models

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Persistent ordered list of pinned model keys (`<provider>/<id>`), most recently pinned first
 * (openspec pinned-picker-favorites D1). Backed by SharedPreferences so pinned models survive app
 * restarts and stay synchronized between Chat's ModelPickerSheet and ModelsScreen's picker.
 */
internal object PinnedModelsStore {
    private const val PREFS_NAME = "pi_pinned_models.v1"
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
            keys = decodePinnedModelKeys(raw)
            loaded = true
        }
    }

    fun isPinned(provider: String?, id: String): Boolean = modelPinKey(provider, id) in keys

    fun toggle(context: Context, provider: String?, id: String): Boolean {
        ensureLoaded(context)
        val key = modelPinKey(provider, id)
        val next = togglePinnedModelKey(keys, key, MAX_PINNED)
        persist(context, next)
        return key in next
    }

    fun unpin(context: Context, provider: String?, id: String) {
        ensureLoaded(context)
        val key = modelPinKey(provider, id)
        if (key !in keys) return
        persist(context, keys.filterNot { it == key })
    }

    private fun persist(context: Context, next: List<String>) {
        keys = next
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, encodePinnedModelKeys(next))
            .apply()
    }
}

/** Canonical stable key for a model across Chat and Models pickers. */
internal fun modelPinKey(provider: String?, id: String): String {
    val cleanId = id.trim()
    val cleanProvider = provider.orEmpty().trim()
    return if (cleanProvider.isEmpty()) cleanId else "$cleanProvider/$cleanId"
}

/**
 * Adds [key] to the front if absent (capping at [maxPinned]), or removes it if already present.
 * Pure helper for unit tests.
 */
internal fun togglePinnedModelKey(
    current: List<String>,
    key: String,
    maxPinned: Int = PinnedModelsStore.MAX_PINNED,
): List<String> {
    val clean = key.trim()
    if (clean.isEmpty()) return current
    return if (clean in current) {
        current.filterNot { it == clean }
    } else {
        (listOf(clean) + current.filterNot { it == clean }).take(maxPinned.coerceAtLeast(1))
    }
}

internal fun encodePinnedModelKeys(keys: List<String>): String =
    keys.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")

internal fun decodePinnedModelKeys(raw: String?, maxPinned: Int = PinnedModelsStore.MAX_PINNED): List<String> {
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
 * Missing or currently unavailable models are omitted without mutating the stored list.
 */
internal fun <T> resolvePinnedModels(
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
