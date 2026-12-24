package app.pi.studio.chat

import app.pi.i18n.tr
import app.pi.remote.Workspace

/**
 * Handing off one brief (openspec fix-openspec-brief-handoff). The Mac decides everything here again
 * (`pi-remote-daemon/src/handoff-spec.ts`); both sides are tested against
 * `pi-remote-daemon/test/fixtures/handoff-contract.json`.
 */

/** One reason a brief cannot be set up yet. [field] is a path such as `requirements[1].when`. */
internal data class HandoffDiagnostic(val code: String, val field: String, val limit: Int? = null)

/** An identifier the destination replaces. [accept]: the owner has to agree before anything is created. */
internal data class HandoffCorrection(val field: String, val from: String?, val to: String, val accept: Boolean)

/** A file exactly as it will be written, relative to the new worktree. */
internal data class HandoffArtifact(val path: String, val body: String)

/** The project a brief means, by folder name or by its current or former path on the Mac. */
internal fun resolveRepository(value: String?, offered: List<Workspace>): Workspace? {
    val wanted = value?.trim()?.let { if (it.length > 1) it.trimEnd('/') else it }.orEmpty()
    if (wanted.isEmpty()) return null
    if (wanted.startsWith("/")) return offered.firstOrNull { it.path == wanted || wanted in it.aliases }
    return offered.firstOrNull { it.name == wanted }
        ?: offered.filter { it.name.equals(wanted, ignoreCase = true) }.singleOrNull()
}

private val REQUIREMENT = Regex("""^requirements\[(\d+)](?:\.(\w+))?$""")
private val ITEM = Regex("""^(\w+)\[(\d+)]$""")

private fun fieldName(key: String): String = when (key) {
    "brief" -> tr("简报", "The brief")
    "title" -> tr("标题", "Title")
    "summary" -> tr("变更摘要", "Summary of changes")
    "why" -> tr("原因", "Why")
    "impact" -> tr("影响", "Impact")
    "decisions" -> tr("决定", "Decisions")
    "exclusions" -> tr("不包含的内容", "Exclusions")
    "requirements" -> tr("需求", "Requirements")
    "tasks" -> tr("任务", "Tasks")
    "repo" -> tr("仓库", "Repository")
    "change" -> tr("变更名称", "Change name")
    "name" -> tr("名称", "name")
    "behavior" -> tr("行为", "behavior")
    "when" -> tr("验收条件（when）", "acceptance condition (when)")
    "then" -> tr("预期结果（then）", "expected result (then)")
    "capability" -> tr("能力名称", "capability name")
    else -> key
}

/** [field] in words, counting from one: `requirements[1].when` is requirement 2's acceptance condition. */
internal fun handoffFieldLabel(field: String): String {
    REQUIREMENT.matchEntire(field)?.let { m ->
        val number = m.groupValues[1].toInt() + 1
        val part = m.groupValues[2]
        return if (part.isEmpty()) tr("需求 $number", "Requirement $number")
        else tr("需求 $number 的${fieldName(part)}", "Requirement $number, ${fieldName(part)}")
    }
    ITEM.matchEntire(field)?.let { m ->
        return "${fieldName(m.groupValues[1])} ${m.groupValues[2].toInt() + 1}"
    }
    return fieldName(field)
}

/** What is wrong and what to do about it, in one line. */
internal fun handoffDiagnosticText(d: HandoffDiagnostic): String {
    val field = handoffFieldLabel(d.field)
    return when (d.code) {
        "not_found" -> tr("这张简报已不在当前对话里。请让 Pi 重新写一份。", "This brief is no longer in the conversation. Ask Pi to write it again.")
        "superseded" -> tr("这个计划后来有了新版本。请从对话里较新的那张卡片开始。", "A newer version of this plan is further down. Start from that card instead.")
        "malformed" -> tr("简报的数据不完整或无法读取。", "The brief’s data is cut off or can’t be read.")
        "too_large" -> tr("简报太大。请把它拆成几个变更。", "The brief is too large. Split it into several changes.")
        "missing", "empty" -> tr("$field：没有填写。", "$field: missing.")
        "too_long" -> d.limit?.let { tr("$field：太长，最多 $it 个字符。", "$field: too long, at most $it characters.") }
            ?: tr("$field：太长。", "$field: too long.")
        "too_many" -> d.limit?.let { tr("$field：太多，最多 $it 项。", "$field: too many, at most $it.") }
            ?: tr("$field：太多。", "$field: too many.")
        "unsafe_text" -> tr("$field：只能是一行纯文字，不能有尖括号。", "$field: must be one line of plain text without angle brackets.")
        "duplicate" -> tr("$field：与前面的需求重复。", "$field: repeats an earlier requirement.")
        "invalid_name" -> tr("$field：只用小写字母、数字和单个短横线。", "$field: use lowercase letters, numbers and single dashes.")
        else -> tr("$field：格式不对。", "$field: has the wrong form.")
    }
}

/** True when asking Pi to rewrite the brief helps. A newer version already exists in the superseded case. */
internal fun canAskForRewrite(diagnostics: List<HandoffDiagnostic>): Boolean =
    diagnostics.isNotEmpty() && diagnostics.none { it.code == "superseded" }

/** The message offered (never sent) when a brief is not complete. */
internal fun briefRewriteDraft(title: String?, change: String?, diagnostics: List<HandoffDiagnostic>): String {
    val named = title?.takeIf { it.isNotBlank() }?.let { "“$it”" }.orEmpty()
    val problems = diagnostics.joinToString("\n") { "- ${handoffDiagnosticText(it)}" }
    val name = change?.takeIf(StudioControlJson::validChange)
    return tr(
        "请把构建简报${named}完整地重写一遍" + (name?.let { "，变更名称仍用 $it" } ?: "") + "。需要修正：\n$problems\n保持已约定的范围。缺少的信息请问我，不要自己编。",
        "Write the build brief $named again as one complete brief block".replace("  ", " ") + (name?.let { ", still named $it" } ?: "") +
            ". To fix:\n$problems\nKeep the agreed scope. Ask me for anything that is missing instead of inventing it.",
    )
}

/** The first message offered (never sent) in the new session when OpenSpec accepted the plan. */
internal fun codeStarter(change: String): String =
    tr(
        "请先阅读 openspec/changes/$change 中的提案、设计、规范、tasks.md 和 handoff.json，并检查仓库。这份计划在设置时已通过 OpenSpec 严格验证；如果与代码不符，请先修正计划。用这个仓库自己的 Beads 看板（bd）跟踪工作；如果没有就创建一个，不要用个人看板。完成 Beads 审核后再实现约定范围并测试。仅在范围或权限不明确时询问。",
        "Read the proposal, design, specs, tasks.md and handoff.json in openspec/changes/$change and inspect the repository. " +
            "The plan passed strict OpenSpec validation when it was set up; if the code contradicts it, correct the plan first. " +
            "Track the work on this repository’s own Beads board (bd); create one if it has none, and don’t use the personal board. " +
            "Resolve the Beads review before implementing and testing the agreed scope. " +
            "Ask only about unclear scope or permissions.",
    )

/** The same, when the change was created but OpenSpec does not accept it yet. */
internal fun codeRepairStarter(change: String, problems: List<String>): String {
    val list = problems.joinToString("\n") { "- $it" }
    return tr(
        "openspec/changes/$change 已创建，但还不能开始实现。OpenSpec 报告：\n$list\n请只修正计划文件，直到 openspec validate $change --strict 通过且可以执行，然后告诉我结果。先不要实现。",
        "openspec/changes/$change was created but is not ready for implementation. OpenSpec reported:\n$list\n" +
            "Correct only the planning files until openspec validate $change --strict passes and apply is ready, then tell me the result. Do not implement anything yet.",
    )
}

/**
 * [message] as a `/goal` (pi-goal-loop), which keeps Pi working until a check of the conversation agrees that the
 * end state holds. Still a draft: the owner sends it.
 */
internal fun asGoal(change: String, message: String): String =
    tr(
        "/goal OpenSpec 变更 $change 已完成：tasks.md 的每项任务都已勾选，openspec validate $change --strict 通过，项目测试通过，对应的 Beads 任务都已关闭，并且对话里能看到这些证据。",
        "/goal The OpenSpec change $change is finished: every task in its tasks.md is checked off, " +
            "openspec validate $change --strict passes, the project’s tests pass and its Beads issues are closed, with the evidence shown in this chat.",
    ) + "\n\n" + message
