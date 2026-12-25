package app.pi.studio.bench

import app.pi.i18n.tr
import app.pi.protocol.ToolCall
import app.pi.protocol.ToolDiff
import app.pi.protocol.ToolStatus
import app.pi.protocol.TranscriptItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** One card of the live bench. What it draws is read elsewhere; this only says that it is there. */
internal sealed interface BenchCard {
    data class Change(val name: String) : BenchCard
    data object Next : BenchCard
    data object Running : BenchCard
    data object Files : BenchCard
    data object Pages : BenchCard
    data class Surface(val id: String) : BenchCard
}

/** An `a2ui` surface as the bench sees it (D5). Listed in the order the conversation created them. */
internal data class BenchSurface(
    val id: String,
    /** It has something to answer, and is not answered, final, failed or deleted. */
    val question: Boolean,
    /** A later answer has updated it, and it is not finished. */
    val live: Boolean,
    /** Created after the owner's last message. */
    val latest: Boolean,
)

internal data class BenchFile(val path: String, val added: Int, val removed: Int) {
    val name: String get() = path.substringAfterLast('/')
}

internal data class BenchPage(val url: String) {
    val host: String get() = url.substringAfter("://").substringBefore('/').removePrefix("www.")
    val path: String get() = url.substringAfter("://").substringAfter('/', "").substringBefore('?').trim('/')
}

internal data class BenchStep(val callId: String, val tool: String, val target: String, val startedAt: Long) {
    val gradle: Boolean get() = tool == "bash" && GRADLE.containsMatchIn(target)
    private companion object { val GRADLE = Regex("""(^|[\s/;&|(])gradlew?\b""") }
}

/** Everything the bench knows from the conversation itself. */
internal data class BenchFacts(
    val running: BenchStep? = null,
    val files: List<BenchFile> = emptyList(),
    val pages: List<BenchPage> = emptyList(),
    /** Changes whose files the session wrote, and issues it claimed or closed, oldest first. */
    val worked: List<Worked> = emptyList(),
    /** Changes it only read. */
    val read: Set<String> = emptySet(),
    /** It listed changes or issues. */
    val lookedAtPlan: Boolean = false,
    /** Grows with every settled call that may have moved the plan; the plan is read again when it does (D8). */
    val planTouches: Int = 0,
) {
    sealed interface Worked {
        data class OnChange(val name: String) : Worked
        /** Issues updated or closed by one command. */
        data class OnIssues(val ids: Set<String>) : Worked
    }
}

/** What the bench shows and when (openspec add-live-bench D2 to D6). Pure, so every rule is tested. */
internal object LiveBench {
    /** Fewer pages than this is a glance, not research. */
    const val MIN_PAGES = 3
    const val MAX_SURFACES = 3

    private val CHANGE = Regex("""openspec/changes/(?!archive\b)([A-Za-z0-9][A-Za-z0-9._-]*)""")
    private val NO_OUTPUT = Regex("""\d?>\s*(&\d|/dev/null)""")
    private val WRITES = Regex(""">|\bsed\s+-i|\btee\b|\bgit\s+(add|mv|commit)\b|\bmkdir\b|\bopenspec\s+(validate|archive|new)\b""")
    private val BD_WORK = Regex("""\bbd\s+(?:update|close)\s+([^;&|\n]*)""")
    private val BD_LOOK = Regex("""\b(bd\s+(?:--\S+\s+)*(ready|list|blocked|stats|status)|openspec\s+(list|status))\b""")
    private val PLAN = Regex("""\bbd\s|\bopenspec\b|tasks\.md""")
    private val ISSUE = Regex("""[A-Za-z][A-Za-z0-9_]*-[a-z0-9]+(?:\.\d+)*""")

    fun facts(items: List<TranscriptItem>, streaming: Boolean): BenchFacts {
        var running: BenchStep? = null
        val files = LinkedHashMap<String, BenchFile>()
        val pages = LinkedHashSet<String>()
        val worked = ArrayList<BenchFacts.Worked>()
        val read = LinkedHashSet<String>()
        var looked = false
        var touches = 0
        fun changed(path: String, added: Int, removed: Int) {
            val old = files.remove(path)
            files[path] = BenchFile(path, (old?.added ?: 0) + added, (old?.removed ?: 0) + removed)
        }
        for (item in items) when (item) {
            is ToolDiff -> if (item.path.isNotBlank() && item.toolName != "write") changed(item.path, item.added, item.removed)
            is ToolCall -> {
                val path = item.arg("path", "file_path", "filePath")
                val command = item.arg("command", "cmd")
                if (item.status == ToolStatus.Pending && streaming) {
                    running = BenchStep(item.toolCallId, item.toolName, command ?: path ?: item.arg("query", "pattern", "url").orEmpty(), item.ts)
                }
                if (item.status == ToolStatus.Error && command == null) continue
                when (item.toolName) {
                    "read" -> CHANGE.find(path.orEmpty())?.let { read += it.groupValues[1] }
                    "edit", "write" -> {
                        if (item.status != ToolStatus.Success) continue
                        CHANGE.find(path.orEmpty())?.let { worked += BenchFacts.Worked.OnChange(it.groupValues[1]); touches++ }
                        if (item.toolName == "write" && path != null) changed(path, item.arg("content")?.let(::lines) ?: 0, 0)
                    }
                    "bash" -> if (command != null) {
                        val names = CHANGE.findAll(command).map { it.groupValues[1] }.toSet()
                        // A command that names several changes is a bulk look, not work on any of them.
                        if (WRITES.containsMatchIn(command.replace(NO_OUTPUT, ""))) names.singleOrNull()?.let { worked += BenchFacts.Worked.OnChange(it) }
                        else read += names
                        val ids = BD_WORK.findAll(command).flatMapTo(LinkedHashSet()) { m ->
                            // Only the ids before the first option: a reason may name other issues.
                            m.groupValues[1].trim().split(Regex("\\s+")).takeWhile { !it.startsWith("-") }.filter(ISSUE::matches)
                        }
                        if (ids.isNotEmpty()) worked += BenchFacts.Worked.OnIssues(ids)
                        if (BD_LOOK.containsMatchIn(command)) looked = true
                        if (item.status != ToolStatus.Pending && PLAN.containsMatchIn(command)) touches++
                    }
                    else -> if (item.status == ToolStatus.Success) pages += item.urls()
                }
            }
            else -> Unit
        }
        return BenchFacts(running, files.values.reversed(), pages.map(::BenchPage), worked, read, looked, touches)
    }

    /** The change being worked on, never a guess (D6). [workspace] names a worktree made for one change. */
    fun activeChange(facts: BenchFacts, plan: BenchPlan?, workspace: String?): BenchPlan.Change? {
        if (plan == null) return null
        for (w in facts.worked.asReversed()) {
            val name = when (w) {
                is BenchFacts.Worked.OnChange -> w.name
                is BenchFacts.Worked.OnIssues -> w.ids.mapNotNullTo(HashSet(), plan::changeOf).singleOrNull()
            }
            plan.change(name)?.let { return it }
        }
        workspace?.takeIf { it.startsWith("worktree:") }?.let { id -> plan.change(id.substringAfterLast(':'))?.let { return it } }
        return facts.read.mapNotNull(plan::change).singleOrNull()
    }

    /** The section being worked on: the last claimed issue's, else one with an issue in progress, else the first unfinished. */
    fun currentSection(change: BenchPlan.Change, facts: BenchFacts, plan: BenchPlan): Int? {
        val open = change.sections.withIndex().filter { !it.value.complete }
        if (open.isEmpty()) return null
        for (w in facts.worked.asReversed()) if (w is BenchFacts.Worked.OnIssues) {
            open.firstOrNull { s -> s.value.issues.any { it in w.ids } }?.let { return it.index }
        }
        return (open.firstOrNull { s -> s.value.issues.any { plan.issues[it]?.status == "in_progress" } } ?: open.first()).index
    }

    /** The cards worth showing now, in order. Empty when the chat should keep the whole width (D4). */
    fun wanted(
        facts: BenchFacts,
        plan: BenchPlan?,
        workspace: String?,
        surfaces: List<BenchSurface>,
        pinned: Set<String>,
        streaming: Boolean,
    ): List<BenchCard> {
        val change = activeChange(facts, plan, workspace)
        val shown = surfaces.filter { it.id in pinned || it.live || (it.question && it.latest) }
        val chosen = (shown.filter { it.id in pinned } + shown.filter { it.id !in pinned }.asReversed()).take(MAX_SURFACES)
        val cards = buildList {
            if (change != null) add(BenchCard.Change(change.name))
            chosen.forEach { add(BenchCard.Surface(it.id)) }
            if (change == null && facts.lookedAtPlan && plan != null && (plan.changes.any { it.inProgress } || plan.ready.isNotEmpty() || plan.claimed.isNotEmpty())) add(BenchCard.Next)
            if (facts.files.isNotEmpty()) add(BenchCard.Files)
            if (facts.pages.size >= MIN_PAGES) add(BenchCard.Pages)
        }
        if (cards.isEmpty() || !streaming) return cards
        // What is running now sits above the lists it adds to.
        val at = cards.indexOfFirst { it == BenchCard.Files || it == BenchCard.Pages }.let { if (it < 0) cards.size else it }
        return cards.toMutableList().apply { add(at, BenchCard.Running) }
    }

    /**
     * What to show given what is shown (D3). While Pi works, cards already there hold still: new
     * ones join at the end, and only between steps ([between]), never while text is arriving.
     * When a turn starts or ends, or the owner acts ([settle]), the wanted cards are taken as they are.
     */
    fun commit(shown: List<BenchCard>, wanted: List<BenchCard>, settle: Boolean, between: Boolean, gone: Set<String>): List<BenchCard> {
        if (settle) return wanted
        // A surface the agent deleted, or an active change that became another one, cannot be drawn any more.
        val change = wanted.firstNotNullOfOrNull { it as? BenchCard.Change }
        val kept = shown.filterNot { it is BenchCard.Surface && it.id in gone }
            .map { if (it is BenchCard.Change && change != null) change else it }
        if (!between) return kept
        return kept + wanted.filter { it !in kept }
    }

    /** The bench as pills for the status strip, in its `name: value` form (openspec bench-jump-and-gutter D6). */
    fun pills(
        cards: List<BenchCard>, facts: BenchFacts, change: BenchPlan.Change?, plan: BenchPlan?,
        surfaces: List<BenchSurface>, tests: BenchTests?, runningFor: String?,
    ): List<String> = buildList {
        val shown = cards.mapNotNull { c -> (c as? BenchCard.Surface)?.let { s -> surfaces.firstOrNull { it.id == s.id } } }
        for (card in cards) when (card) {
            is BenchCard.Change -> change?.let { add(tr("规范: ${it.completed}/${it.total}", "spec: ${it.completed}/${it.total}")) }
            is BenchCard.Surface -> if (shown.firstOrNull()?.id == card.id) {
                val asking = shown.count { it.question }
                if (asking > 0) add(tr("待回答: $asking", "questions: $asking")) else add(tr("实时: ${shown.size}", "live: ${shown.size}"))
            }
            BenchCard.Next -> plan?.let { p ->
                val open = p.changes.count { it.inProgress }
                if (open > 0) add(tr("规范: $open 个进行中", "specs: $open open"))
                if (p.claimed.isNotEmpty()) add(tr("处理中: ${p.claimed.size}", "claimed: ${p.claimed.size}"))
                if (p.readyTotal > 0) add(tr("可开始: ${p.readyTotal}", "ready: ${p.readyTotal}"))
            }
            BenchCard.Running -> {
                val run = tests?.takeIf { facts.running?.gradle == true && !it.finished }
                if (run != null) {
                    val count = run.knownTotal?.let { "${run.done}/$it" } ?: "${run.done}"
                    add(tr("测试: $count", "tests: $count") + if (run.failed > 0) tr("，${run.failed} 失败", ", ${run.failed} failed") else "")
                } else if (facts.running != null) {
                    val step = if (facts.running.tool == "bash") tr("命令", "command") else facts.running.tool
                    add(if (runningFor != null) "$step: $runningFor" else step)
                }
            }
            BenchCard.Files -> add(tr("文件: ${facts.files.size}", "files: ${facts.files.size}"))
            BenchCard.Pages -> add(tr("网页: ${facts.pages.size}", "pages: ${facts.pages.size}"))
        }
    }

    private fun lines(text: String): Int = if (text.isEmpty()) 0 else text.trimEnd('\n').count { it == '\n' } + 1

    private fun ToolCall.arg(vararg keys: String): String? = keys.firstNotNullOfOrNull { k ->
        (args?.get(k) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun ToolCall.urls(): List<String> {
        val many = (args?.get("urls") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        return (listOfNotNull(arg("url")) + many).filter { it.startsWith("https://") || it.startsWith("http://") }
    }
}
