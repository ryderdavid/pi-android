package app.pi.studio.bench

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** A project's OpenSpec changes and Beads issues, from `GET workspaces/:id/plan` (openspec add-live-bench D7). */
internal data class BenchPlan(
    val changes: List<Change>,
    val issues: Map<String, Issue>,
    val ready: List<Issue>,
    val readyTotal: Int,
    /** Beads in progress, newest claim first. Empty from a Mac service that does not say. */
    val claimed: List<Issue> = emptyList(),
) {
    data class Task(val text: String, val done: Boolean)
    data class Section(val title: String, val tasks: List<Task>, val issues: List<String>) {
        val done: Int get() = tasks.count { it.done }
        val complete: Boolean get() = tasks.all { it.done }
    }
    data class Issue(val id: String, val title: String, val status: String, val priority: Int?, val claimedAt: Long? = null) {
        val closed: Boolean get() = status == "closed"
    }
    enum class Disagreement { TasksOpen, IssuesOpen }
    data class Change(
        val name: String,
        val completed: Int,
        val total: Int,
        val sections: List<Section>,
        val issues: List<String>,
        val openIssues: Int,
        val disagreement: Disagreement?,
    ) {
        val complete: Boolean get() = total > 0 && completed == total
        val inProgress: Boolean get() = total > 0 && completed < total
        val nextTask: Task? get() = sections.firstNotNullOfOrNull { s -> s.tasks.firstOrNull { !it.done } }
    }

    fun change(name: String?): Change? = changes.firstOrNull { it.name == name }

    /** The open change a claimed bead is listed under, or null when it stands alone. */
    fun openChangeOf(issue: String): String? = changeOf(issue)?.takeIf { change(it)?.inProgress == true }

    /** The one change an issue belongs to, or null when there is none or more than one. */
    fun changeOf(issue: String): String? = changes.filter { issue in it.issues }.singleOrNull()?.name

    companion object {
        /** Null when the project has neither OpenSpec nor Beads. Unreadable entries are left out. */
        fun parse(obj: JsonObject): BenchPlan? {
            if (obj.flag("openspec") != true && obj.flag("beads") != true) return null
            fun issue(e: JsonElement): Issue? = (e as? JsonObject)?.let { o ->
                Issue(o.text("id") ?: return null, o.text("title").orEmpty(), o.text("status").orEmpty(), o.int("priority"),
                    (o["claimedAt"] as? JsonPrimitive)?.longOrNull)
            }
            val changes = obj.list("changes").mapNotNull { e ->
                val c = e as? JsonObject ?: return@mapNotNull null
                Change(
                    name = c.text("name") ?: return@mapNotNull null,
                    completed = c.int("completedTasks") ?: 0,
                    total = c.int("totalTasks") ?: 0,
                    sections = c.list("sections").mapNotNull { s ->
                        (s as? JsonObject)?.let {
                            Section(
                                title = it.text("title").orEmpty(),
                                tasks = it.list("tasks").mapNotNull { t ->
                                    (t as? JsonObject)?.let { o -> Task(o.text("text").orEmpty(), o.flag("done") == true) }
                                },
                                issues = it.strings("issues"),
                            )
                        }
                    },
                    issues = c.strings("issues"),
                    openIssues = c.int("openIssues") ?: 0,
                    disagreement = when (c.text("disagreement")) {
                        "tasks_open" -> Disagreement.TasksOpen
                        "issues_open" -> Disagreement.IssuesOpen
                        else -> null
                    },
                )
            }
            val ready = obj.list("ready").mapNotNull(::issue)
            return BenchPlan(changes, obj.list("issues").mapNotNull(::issue).associateBy { it.id }, ready, obj.int("readyTotal") ?: ready.size,
                obj.list("claimed").mapNotNull(::issue))
        }

        private fun JsonObject.list(key: String): List<JsonElement> = (get(key) as? JsonArray).orEmpty()
        private fun JsonObject.strings(key: String) = list(key).mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        private fun JsonObject.int(key: String) = (get(key) as? JsonPrimitive)?.intOrNull
        private fun JsonObject.flag(key: String) = (get(key) as? JsonPrimitive)?.booleanOrNull
    }
}

/** The newest Gradle test task of the session, from `GET sessions/:id/tests` (D12). */
internal data class BenchTests(
    val task: String,
    val passed: Int,
    val failed: Int,
    val skipped: Int,
    val total: Int?,
    val finished: Boolean,
    val startedMsAgo: Long,
) {
    val done: Int get() = passed + failed + skipped
    /** More tests than last time: the old total says nothing any more. */
    val knownTotal: Int? get() = total?.takeIf { it >= done }

    companion object {
        fun parse(obj: JsonObject): BenchTests? {
            val run = obj["run"] as? JsonObject ?: return null
            fun int(key: String) = (run[key] as? JsonPrimitive)?.intOrNull
            return BenchTests(
                task = (run["task"] as? JsonPrimitive)?.contentOrNull ?: return null,
                passed = int("passed") ?: 0,
                failed = int("failed") ?: 0,
                skipped = int("skipped") ?: 0,
                total = int("total"),
                finished = (run["finished"] as? JsonPrimitive)?.booleanOrNull == true,
                startedMsAgo = (run["startedMsAgo"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0,
            )
        }
    }
}
