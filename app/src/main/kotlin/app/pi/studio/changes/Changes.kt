package app.pi.studio.changes

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import app.pi.remote.StudioApi
import app.pi.remote.StudioHttpException
import app.pi.studio.bench.BenchChats
import app.pi.studio.bench.SpecChat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable internal data class Issue(val id: String, val title: String, val status: String)
@Serializable internal data class Event(val label: String, val target: String, val at: Long, val failed: Boolean = false, val commit: String = "")
@Serializable internal data class Need(val file: String, val text: String, val key: String, val surface: String? = null, val check: String? = null, val advice: String? = null, val release: String? = null)
@Serializable internal data class Change(
    val id: String, val name: String, val title: String, val project: String, val stage: String,
    val at: Long = 0, val folded: String? = null, val queue: String? = null, val order: Int? = null,
    val ready: String? = null, val build: String? = null, val version: String? = null,
    val ahead: Int = 0, val files: Int = 0, val branch: String? = null, val commit: String? = null,
    val failed: Boolean = false, val blocked: Boolean = false, val fixing: Boolean = false,
    val done: Int = 0, val total: Int = 0, val open: Int = 0, val needs: Int = 0, val request: String? = null,
    val planned: Long? = null, val landed: Long? = null, val archived: Long? = null,
    val left: List<String> = emptyList(), val required: List<String> = emptyList(), val skip: Boolean = false,
    val verified: List<String> = emptyList(), val built: Boolean = false, val installed: Boolean = false, val docs: List<String> = emptyList(),
    val issues: List<Issue> = emptyList(), val events: List<Event> = emptyList(), val requests: List<Need> = emptyList(), /** Answered, and its chat has not dealt with it yet. */ val sent: List<Need> = emptyList(),
    val chatCount: Int = 0,
)
@Serializable internal data class ChangePage(
    val revision: Long = 0, val loading: Boolean = false, val projects: List<String> = emptyList(), val errors: List<String> = emptyList(),
    val requests: Set<String> = emptySet(), val counts: Map<String, Int> = emptyMap(), val needs: Int = 0, val total: Int = 0,
    val items: List<Change> = emptyList(), val closedToday: Int = 0,
)
internal data class Filter(val scope: String = "open", val project: String = "", val query: String = "")
internal object ChangeRules {
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    fun page(value: JsonObject) = json.decodeFromJsonElement<ChangePage>(value)
    fun group(c: Change, filter: Filter) = when {
        c.stage == "main" && c.queue != null -> "queue"
        filter.scope == "open" && filter.query.isBlank() -> c.folded ?: c.stage
        else -> c.stage
    }
    fun fresh(current: Set<String>, seen: Set<String>) = current.any { it !in seen }
}

/** Restored only on Back from a linked chat. Never keep the project documents or conversations here. */
internal data class ChangeReturn(val host: String, val filter: Filter, val id: String?, val first: Int, val offset: Int, val expanded: Set<String>, val pages: Int)
internal object ChangeNavigation {
    var returning: ChangeReturn? = null
    var from by mutableStateOf<String?>(null)
    var saved: ChangeReturn? = null
    fun leave() { from = null; saved = null }
}

internal class ChangesState(val host: String, restore: ChangeReturn? = null) {
    var filter by mutableStateOf(restore?.filter ?: Filter()); private set
    var selected by mutableStateOf(restore?.id)
    var document by mutableStateOf<String?>(null)
    var expanded by mutableStateOf(restore?.expanded.orEmpty())
    var pages by mutableIntStateOf(restore?.pages ?: 1)
    val scroll = LazyListState(restore?.first ?: 0, restore?.offset ?: 0)
    var page by mutableStateOf<ChangePage?>(null)
    var stale by mutableStateOf(false)
    fun unavailable(c: Change) = stale || c.project in page?.errors.orEmpty() || "unknown" in c.left
    var legacy by mutableStateOf(false)
    var fresh by mutableStateOf(false)
    var retry by mutableIntStateOf(0)
    var search by mutableStateOf(filter.query.isNotBlank())
    fun save() = ChangeReturn(host, filter, selected, scroll.firstVisibleItemIndex, scroll.firstVisibleItemScrollOffset, expanded, pages)
    fun choose(next: Filter) {
        if (filter == next) return
        filter = next; pages = 1; page = null; selected = null; document = null; expanded = emptySet(); scroll.requestScrollToItem(0)
    }
    fun back(): Boolean = when {
        document != null -> { document = null; true }
        selected != null -> { selected = null; true }
        search -> { search = false; choose(filter.copy(query = "")); true }
        else -> false
    }
}

@Composable
internal fun ChangesState.Watch(api: StudioApi, shown: Boolean, context: Context, line: Any, ready: Any) {
    val prefs = remember(context) { context.getSharedPreferences("change-requests", Context.MODE_PRIVATE) }
    LaunchedEffect(api, filter, shown, retry, pages, line, ready) {
        val f = filter
        if (f.query.isNotEmpty()) delay(220)
        while (true) {
            try {
                val result = withContext(Dispatchers.IO) {
                    val pagesToRead = if (shown) pages else 1
                    var p = ChangeRules.page(api.changes(f.scope, f.project, f.query, 0))
                    for (i in 1 until pagesToRead) {
                        if (p.items.size >= p.total || p.loading) break
                        val more = ChangeRules.page(api.changes(f.scope, f.project, f.query, p.items.size))
                        if (more.revision != p.revision) { p = p.copy(loading = true); break }
                        p = p.copy(items = p.items + more.items)
                    }
                    p
                }
                if (result.loading) { delay(750); continue }
                legacy = false; stale = false; page = result
                if (result.errors.isNotEmpty()) { delay(8_000); continue }
                val seen = prefs.getStringSet(host, emptySet()).orEmpty()
                fresh = !shown && ChangeRules.fresh(result.requests, seen)
                if (shown && seen != result.requests) prefs.edit().putStringSet(host, result.requests).apply()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { legacy = (e as? StudioHttpException)?.status == 404; stale = !legacy }
            delay(if (shown) 8_000 else 20_000)
        }
    }
}

/** One checklist of a change, as far as it is about this change. */
internal data class Checks(val file: String, val surface: String?, val release: String?, val items: List<Need>) {
    /** Where the marks are kept until they are sent: where the card in the chat keeps them. */
    val draft: String get() = surface ?: "text:$file:$release"
    companion object {
        fun of(needs: List<Need>) = needs.filter { it.check != null }.groupBy { it.file to it.surface }.map { (at, items) -> Checks(at.first, at.second, items.first().release, items) }
    }
}

internal data class ChangeDetail(val item: Change, val chats: List<SpecChat>)
internal fun StudioApi.detail(id: String, pages: Int): ChangeDetail {
    val data = change(id)
    val item = ChangeRules.json.decodeFromJsonElement<Change>(data)
    fun chats(obj: JsonObject) = (obj["chats"] as? JsonArray).orEmpty().mapNotNull(BenchChats::chat)
    val all = chats(data).toMutableList()
    for (i in 1 until pages) {
        if (all.size >= item.chatCount) break
        all += chats(change(id, i * 40))
    }
    return ChangeDetail(item, all.distinctBy { it.key })
}
