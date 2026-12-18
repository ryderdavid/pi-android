package app.pi.ui.a2ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.genui.GenTag
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.ClipboardCheck
import com.composables.icons.lucide.FileDiff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PenLine
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.hasError
import dev.ynagai.a2ui.compose.firstMessage
import dev.ynagai.a2ui.compose.rememberAction
import dev.ynagai.a2ui.compose.rememberCheckFailures
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * Decision composites (task 2.4): plan review, text diff, type-to-confirm, pick-a-draft.
 * A surface tap is input to the agent, never consent (D14): these send the owner's
 * decision; any side effect still meets the native confirmation when the agent acts.
 */
internal object A2uiDecisions {
    val renderers: Map<String, ComponentRenderer> = mapOf(
        "PlanReview" to ComponentRenderer { s, m -> A2PlanReview(s, m) },
        "TextDiff" to ComponentRenderer { s, m -> A2TextDiff(s, m) },
        "Confirm" to ComponentRenderer { s, m -> A2Confirm(s, m) },
        "Drafts" to ComponentRenderer { s, m -> A2Drafts(s, m) },
    )
}

internal fun JsonElement?.str(key: String): String? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull
internal fun JsonElement?.bool(key: String): Boolean? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.booleanOrNull
private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

internal fun A2uiComponentScope.text(name: String): String? = property(name)?.let { dynamicString(it) }

@Composable
internal fun A2uiComponentScope.rememberArray(name: String): List<JsonObject> {
    val v by remember(this, name) { derivedStateOf { (value(name) as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty() } }
    return v
}

/** Footer: optional secondary action, then the primary one; the send caption under them. */
@Composable
private fun DecisionFooter(
    env: A2uiSurfaceEnv?,
    primary: String,
    primaryEnabled: Boolean,
    onPrimary: () -> Unit,
    secondary: String? = null,
    onSecondary: (() -> Unit)? = null,
    destructive: Boolean = false,
    message: String? = null,
) {
    Column(Modifier.fillMaxWidth().padding(top = PiSpacing.inline)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (secondary != null && onSecondary != null) {
                PiTextAction(label = secondary, onClick = onSecondary, enabled = env?.canSend == true, tone = PiTheme.palette.muted)
            }
            PiPrimaryButton(label = primary, compact = true, enabled = primaryEnabled && env?.canSend == true, destructive = destructive, onClick = onPrimary)
        }
        if (message != null) Text(message, style = PiType.caption, color = PiTheme.palette.error, modifier = Modifier.align(Alignment.End).padding(top = PiSpacing.tiny))
        else A2uiSendCaption(env, Modifier.align(Alignment.End))
    }
}

// ------------------------------------------------------------------ PlanReview

@Composable
private fun A2PlanReview(scope: A2uiComponentScope, modifier: Modifier) {
    val steps = scope.rememberArray("steps")
    val approve = scope.rememberAction("approve")
    val revise = scope.rememberAction("revise")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    // Local edits: which steps are on, in what order. Seeded from the agent's plan.
    var orderKey by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    var offKey by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf<String?>(null) }
    var note by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    val ids = steps.mapIndexed { i, s -> s.str("id") ?: "s$i" }
    val order = orderKey.split('\u0001').filter { it in ids }.let { kept -> kept + ids.filter { it !in kept } }
    val off = offKey?.split('\u0001')?.toSet() ?: steps.mapIndexedNotNull { i, s -> if (s.bool("enabled") == false) ids[i] else null }.toSet()
    val byId = ids.zip(steps).toMap()
    val enabledCount = order.count { it !in off }
    fun move(id: String, delta: Int) {
        val i = order.indexOf(id); val j = i + delta
        if (i < 0 || j !in order.indices) return
        PiTactile.tick(view)
        orderKey = order.toMutableList().also { it.add(j, it.removeAt(i)) }.joinToString("\u0001")
    }
    GenBlockCard(
        glyph = Lucide.ClipboardCheck,
        name = scope.text("title") ?: tr("计划", "Plan"),
        meta = tr("$enabledCount / ${order.size} 步", "$enabledCount of ${order.size} steps"),
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            order.forEachIndexed { index, id ->
                val step = byId[id] ?: return@forEachIndexed
                val on = id !in off
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PiShapes.cardInner)
                        .background(PiTheme.palette.pageBg)
                        .toggleable(value = on, enabled = editable, role = Role.Checkbox) {
                            PiTactile.tick(view)
                            offKey = (if (it) off - id else off + id).joinToString("\u0001")
                        }
                        .padding(start = PiSpacing.cardPadding, top = PiSpacing.inline, bottom = PiSpacing.inline),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
                ) {
                    A2uiCheckMark(on)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "${index + 1}. ${step.str("label").orEmpty()}",
                                style = PiType.body.copy(fontWeight = FontWeight.Medium, textDecoration = if (on) null else TextDecoration.LineThrough),
                                color = if (on) PiTheme.palette.text else PiTheme.palette.dim,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (step.bool("risky") == true) GenTag(tr("有风险", "risky"), color = PiTheme.palette.warning)
                        }
                        step.str("detail")?.let { Text(it, style = PiType.caption, color = PiTheme.palette.muted) }
                        step.str("tool")?.let { Text(it, style = PiTheme.text.monoSmall, color = PiTheme.palette.dim) }
                    }
                    // Arrow buttons reorder (and stay for TalkBack); no drag here, so the chat always scrolls (D15).
                    if (editable) Column {
                        MoveButton(Lucide.ArrowUp, tr("上移", "Move up"), index > 0) { move(id, -1) }
                        MoveButton(Lucide.ArrowDown, tr("下移", "Move down"), index < order.lastIndex) { move(id, +1) }
                    }
                }
            }
            if (editable && (approve != null || revise != null)) {
                PiTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = tr("给 Pi 的备注（可选）", "Note for Pi (optional)"),
                    singleLine = false,
                    minHeight = 44.dp,
                    modifier = Modifier.fillMaxWidth().padding(top = PiSpacing.small),
                )
            }
            if (editable && approve != null) {
                val payload = {
                    mapOf(
                        "steps" to JsonArray(order.map { id -> JsonObject(mapOf("id" to JsonPrimitive(id), "enabled" to JsonPrimitive(id !in off))) }),
                        "order" to JsonArray(order.map { JsonPrimitive(it) }),
                        "note" to JsonPrimitive(note),
                    )
                }
                DecisionFooter(
                    env = env,
                    primary = tr("批准 $enabledCount 步", "Approve $enabledCount"),
                    primaryEnabled = enabledCount > 0,
                    onPrimary = { scope.fire(approve, tr("批准了 $enabledCount / ${order.size} 步", "Approved $enabledCount of ${order.size} steps"), env, view, payload()) },
                    secondary = if (revise != null) tr("要求修改", "Revise") else null,
                    onSecondary = revise?.let { r -> { scope.fire(r, tr("要求修改计划", "Asked to revise the plan"), env, view, mapOf("note" to JsonPrimitive(note))) } },
                )
            }
        }
    }
}

@Composable
private fun MoveButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp, 28.dp)
            .clip(PiShapes.tag)
            .then(if (enabled) Modifier.selectable(selected = false, role = Role.Button, onClick = onClick) else Modifier)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) PiTheme.palette.muted else PiTheme.palette.dim.copy(alpha = 0.4f), modifier = Modifier.size(16.dp))
    }
}

// ------------------------------------------------------------------ TextDiff

@Composable
private fun A2TextDiff(scope: A2uiComponentScope, modifier: Modifier) {
    val hunks = scope.rememberArray("hunks")
    val apply = scope.rememberAction("apply")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    var rejectedKey by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    val ids = hunks.mapIndexed { i, h -> h.str("id") ?: "h$i" }
    val rejected = rejectedKey.split('\u0001').filter { it.isNotEmpty() }.toSet()
    val accepted = ids.count { it !in rejected }
    GenBlockCard(
        glyph = Lucide.FileDiff,
        name = scope.text("title") ?: tr("修改建议", "Suggested edits"),
        meta = tr("${hunks.size} 处", "${hunks.size} edits"),
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            hunks.forEachIndexed { i, h ->
                val id = ids[i]
                val on = id !in rejected
                Column(
                    Modifier.fillMaxWidth().clip(PiShapes.cardInner).background(PiTheme.palette.pageBg).padding(PiSpacing.inner),
                    verticalArrangement = Arrangement.spacedBy(PiSpacing.small),
                ) {
                    h.str("before")?.takeIf { it.isNotEmpty() }?.let {
                        Text(it, style = PiType.body.copy(textDecoration = TextDecoration.LineThrough), color = PiTheme.palette.toolDiffRemoved)
                    }
                    h.str("after")?.takeIf { it.isNotEmpty() }?.let {
                        Text(it, style = PiType.body, color = if (on) PiTheme.palette.toolDiffAdded else PiTheme.palette.dim)
                    }
                    h.str("reason")?.let { Text(it, style = PiType.caption, color = PiTheme.palette.muted) }
                    if (editable) Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                        PiChip(text = tr("接受", "Accept"), selected = on, onClick = { PiTactile.tick(view); rejectedKey = (rejected - id).joinToString("\u0001") })
                        PiChip(text = tr("拒绝", "Reject"), selected = !on, onClick = { PiTactile.tick(view); rejectedKey = (rejected + id).joinToString("\u0001") })
                    }
                }
            }
            if (editable && apply != null) {
                DecisionFooter(
                    env = env,
                    primary = tr("应用 $accepted 处", "Apply $accepted"),
                    primaryEnabled = true,
                    onPrimary = {
                        val decisions = JsonObject(ids.associateWith { JsonPrimitive(if (it in rejected) "reject" else "accept") })
                        scope.fire(apply, tr("接受了 $accepted / ${ids.size} 处修改", "Accepted $accepted of ${ids.size} edits"), env, view, mapOf("decisions" to decisions))
                    },
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Confirm

@Composable
private fun A2Confirm(scope: A2uiComponentScope, modifier: Modifier) {
    val title = scope.text("title") ?: tr("确认", "Confirm")
    val risk = scope.text("risk") ?: "normal"
    val phrase = scope.text("phrase")?.takeIf { it.isNotBlank() }
    val reversible by remember(scope) { derivedStateOf { (scope.value("reversible") as? JsonPrimitive)?.booleanOrNull } }
    val consequences by remember(scope) { derivedStateOf { (scope.value("consequences") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty() } }
    val facts by remember(scope) {
        derivedStateOf {
            (scope.value("facts") as? JsonArray).orEmpty().mapNotNull { f ->
                when (f) {
                    is JsonObject -> (f.str("label") ?: return@mapNotNull null) to f.str("value").orEmpty()
                    is JsonPrimitive -> "" to (f.contentOrNull ?: return@mapNotNull null)
                    else -> null
                }
            }
        }
    }
    val approve = scope.rememberAction("approve")
    val deny = scope.rememberAction("deny")
    val failures = scope.rememberCheckFailures()
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val palette = PiTheme.palette
    val high = risk == "high"
    var typed by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    val phraseOk = phrase == null || typed.trim() == phrase
    GenBlockCard(
        glyph = if (high) PiIcons.ShieldAlert else PiIcons.Warning,
        name = title,
        meta = if (reversible == false) tr("无法撤销", "can't be undone") else null,
        glyphTint = if (high) palette.error else palette.warning,
        accentOutline = high,
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            scope.text("summary")?.let { Text(it, style = PiType.body, color = palette.text) }
            facts.forEach { (label, value) ->
                Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    Text(label, style = PiType.caption, color = palette.muted, modifier = Modifier.weight(0.4f))
                    Text(value, style = PiType.body.copy(fontWeight = FontWeight.Medium), color = palette.text, modifier = Modifier.weight(0.6f))
                }
            }
            consequences.forEach { c ->
                Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                    Text("•", style = PiType.body, color = palette.muted)
                    Text(c, style = PiType.body, color = palette.text)
                }
            }
            if (phrase != null && editable) {
                // Never focused by itself: the owner chooses to type.
                PiTextField(
                    value = typed,
                    onValueChange = { typed = it; scope.writeValue("typed", JsonPrimitive(it)) },
                    label = tr("输入 “$phrase” 以继续", "Type “$phrase” to continue"),
                    placeholder = phrase,
                    modifier = Modifier.fillMaxWidth().padding(top = PiSpacing.small),
                )
            }
            if (editable && approve != null) {
                DecisionFooter(
                    env = env,
                    primary = tr("确认", "Confirm"),
                    primaryEnabled = phraseOk && !failures.hasError(),
                    destructive = high,
                    onPrimary = { scope.fire(approve, tr("已确认：$title", "Confirmed: $title"), env, view) },
                    secondary = if (deny != null) tr("取消", "Cancel") else null,
                    onSecondary = deny?.let { d -> { scope.fire(d, tr("已取消：$title", "Declined: $title"), env, view) } },
                    message = if (phrase != null && typed.isNotEmpty() && !phraseOk) failures.firstMessage()?.message ?: tr("与要求的文字不一致", "That doesn't match") else null,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Drafts

@Composable
private fun A2Drafts(scope: A2uiComponentScope, modifier: Modifier) {
    val drafts = scope.rememberArray("drafts")
    val use = scope.rememberAction("use")
    val allowEdit by remember(scope) { derivedStateOf { (scope.value("allowEdit") as? JsonPrimitive)?.booleanOrNull == true } }
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val palette = PiTheme.palette
    var chosen by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf<String?>(null) }
    var edited by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf<String?>(null) }
    val ids = drafts.mapIndexed { i, d -> d.str("id") ?: "d$i" }
    GenBlockCard(
        glyph = Lucide.PenLine,
        name = scope.text("title") ?: tr("草稿", "Drafts"),
        meta = tr("${drafts.size} 份", "${drafts.size} drafts"),
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            drafts.forEachIndexed { i, d ->
                val id = ids[i]
                val selected = chosen == id
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(PiShapes.cardInner)
                        .background(if (selected) palette.selectedBg else palette.pageBg)
                        .border(if (selected) PiSpacing.hairline else PiSpacing.hairlineThin, if (selected) palette.accent else MaterialTheme.colorScheme.outlineVariant, PiShapes.cardInner)
                        .selectable(selected = selected, enabled = editable, role = Role.RadioButton) {
                            PiTactile.tick(view)
                            if (chosen != id) { chosen = id; edited = null }
                        }
                        .padding(PiSpacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(PiSpacing.small),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                        A2uiRadioMark(selected)
                        Text(d.str("label") ?: tr("草稿 ${i + 1}", "Draft ${i + 1}"), style = PiType.body.copy(fontWeight = FontWeight.SemiBold), color = palette.text)
                    }
                    if (selected && allowEdit && editable) {
                        PiTextField(
                            value = edited ?: d.str("text").orEmpty(),
                            onValueChange = { edited = it },
                            singleLine = false,
                            minHeight = 96.dp,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                        )
                    } else {
                        Text(d.str("text").orEmpty(), style = PiType.body, color = palette.text, maxLines = if (selected) Int.MAX_VALUE else 4)
                    }
                }
            }
            if (editable && use != null) {
                DecisionFooter(
                    env = env,
                    primary = tr("用这份", "Use this draft"),
                    primaryEnabled = chosen != null,
                    onPrimary = {
                        val id = chosen ?: return@DecisionFooter
                        val label = drafts.getOrNull(ids.indexOf(id))?.str("label") ?: id
                        val payload = buildMap<String, JsonElement> {
                            put("draftId", JsonPrimitive(id))
                            edited?.let { put("editedText", JsonPrimitive(it)) }
                        }
                        scope.fire(use, tr("选用了草稿：$label", "Used draft: $label") + if (edited != null) tr("（已修改）", " (edited)") else "", env, view, payload)
                    },
                )
            }
        }
    }
}
