package app.pi.ui.a2ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiType
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.genui.GenBlockView
import app.pi.ui.genui.GenParse
import app.pi.ui.genui.parseGenBlock
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.rememberAction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The Gen blocks as `pi.chat/v1` components (D4, task 2.1). Each reads its props (literal
 * or bound), rebuilds the block's `pi-ui` JSON and draws it with the very composable the
 * `pi-ui` fence uses ([GenBlockView]), so both grammars look identical. Each gains its typed
 * action as a row of choices under the block.
 */
internal object A2uiGenComposites {
    val renderers: Map<String, ComponentRenderer> = mapOf(
        "Comparison" to ComponentRenderer { s, m -> GenWrapped(s, m, "comparison", listOf("columns", "rows", "recommended", "note", "sources")) { b, scope -> ComparisonPick(scope, b) } },
        "Steps" to ComponentRenderer { s, m -> GenWrapped(s, m, "steps", listOf("items"), ::stepsJson) { _, scope -> StepsActions(scope) } },
        "Chart" to ComponentRenderer { s, m -> GenWrapped(s, m, "chart", listOf("kind", "points", "unit", "xLabel", "yLabel", "note")) { b, scope -> LabelPick(scope, "select", "label", (b as? GenBlock.Chart)?.points?.map { it.label }.orEmpty(), tr("问问这一项", "Ask about")) } },
        "Flow" to ComponentRenderer { s, m -> GenWrapped(s, m, "flow", listOf("nodes", "edges")) { b, scope -> LabelPick(scope, "select", "id", (b as? GenBlock.Flow)?.nodes?.map { it.id }.orEmpty(), tr("问问这一步", "Ask about"), (b as? GenBlock.Flow)?.nodes?.map { it.label }) } },
        "Sketch" to ComponentRenderer { s, m -> GenWrapped(s, m, "sketch", listOf("elements", "note")) { _, _ -> } },
        "Brief" to ComponentRenderer { s, m -> GenWrapped(s, m, "brief", listOf("repo", "change", "summary", "decisions", "tasks", "sources"), ::briefJson) { _, _ -> } },
        "Sources" to ComponentRenderer { s, m -> GenWrapped(s, m, "sources", listOf("items")) { _, _ -> } },
        "Choice" to ComponentRenderer { s, m -> A2Choice(s, m) },
    )
}

/** Reads [keys] (literal or bound) into a `pi-ui` object of [type]; [adapt] rewrites it where the grammars differ. */
private fun genJson(scope: A2uiComponentScope, type: String, keys: List<String>, adapt: (A2uiComponentScope, MutableMap<String, JsonElement>) -> Unit): String {
    val map = LinkedHashMap<String, JsonElement>()
    map["type"] = JsonPrimitive(type)
    scope.property("title")?.let { t -> scope.dynamicString(t)?.let { map["title"] = JsonPrimitive(it) } }
    for (k in keys) scope.value(k)?.let { map[k] = it }
    adapt(scope, map)
    return JsonObject(map).toString()
}

@Composable
private fun GenWrapped(
    scope: A2uiComponentScope,
    modifier: Modifier,
    type: String,
    keys: List<String>,
    adapt: (A2uiComponentScope, MutableMap<String, JsonElement>) -> Unit = { _, _ -> },
    actions: @Composable (GenBlock, A2uiComponentScope) -> Unit,
) {
    // Re-derived only when the props or the data they bind change.
    val drag = LocalAnswerDrag.current
    val parsed by remember(scope, drag) {
        derivedStateOf {
            val json = genJson(scope, type, keys) { source, map ->
                adapt(source, map)
                if (drag != null && type == "chart") {
                    val points = source.property("points") as? JsonArray
                    if (points != null) map["points"] = JsonArray(points.mapNotNull { point ->
                        val row = point as? JsonObject ?: return@mapNotNull null
                        val value = row["value"]
                        if (value !is JsonObject) return@mapNotNull row
                        val number = source.answerNumber(value, drag) ?: return@mapNotNull null
                        JsonObject(row + ("value" to JsonPrimitive(number)))
                    })
                }
            }
            parseGenBlock(json, closed = true)
        }
    }
    when (val p = parsed) {
        is GenParse.Ok -> Column(modifier.fillMaxWidth()) {
            GenBlockView(p.block, Modifier.fillMaxWidth())
            actions(p.block, scope)
        }
        is GenParse.Failed -> A2uiSkeleton(app.pi.protocol.a2ui.PiChatCatalog.minHeightDp(scope.component.component).dp, modifier)
        is GenParse.Pending -> A2uiSkeleton(app.pi.protocol.a2ui.PiChatCatalog.minHeightDp(scope.component.component).dp, modifier)
    }
}

/** The library's step states map onto the Gen block's three; failed and skipped keep a word in the detail. */
private fun stepsJson(scope: A2uiComponentScope, map: MutableMap<String, JsonElement>) {
    val items = map["items"] as? JsonArray ?: return
    map["items"] = JsonArray(items.map { item ->
        val o = item as? JsonObject ?: return@map item
        val state = (o["state"] as? JsonPrimitive)?.contentOrNull
        val note = when (state) {
            "failed" -> tr("失败", "Failed")
            "skipped" -> tr("已跳过", "Skipped")
            else -> null
        } ?: return@map o
        val detail = (o["detail"] as? JsonPrimitive)?.contentOrNull
        JsonObject(o + mapOf(
            "state" to JsonPrimitive(if (state == "skipped") "done" else "todo"),
            "detail" to JsonPrimitive(if (detail.isNullOrBlank()) note else "$note · $detail"),
        ))
    })
}

/** A Brief may carry its fields flat or as one bound object (`"brief":{"@path":"/brief"}`). */
private fun briefJson(scope: A2uiComponentScope, map: MutableMap<String, JsonElement>) {
    val whole = scope.value("brief") as? JsonObject ?: return
    for ((k, v) in whole) if (k !in map) map[k] = v
}

@Composable
private fun ComparisonPick(scope: A2uiComponentScope, block: GenBlock) {
    val cmp = block as? GenBlock.Comparison ?: return
    LabelPick(scope, "pick", "column", cmp.columns.indices.map { it.toString() }, tr("选择", "Pick"), cmp.columns, numeric = true)
}

/**
 * A row of choices under a Gen block that fires [actionName] with `{contextKey: value}`;
 * shown only when the surface declares that action. [labels] are what the chips say.
 */
@Composable
private fun LabelPick(
    scope: A2uiComponentScope,
    actionName: String,
    contextKey: String,
    values: List<String>,
    lead: String,
    labels: List<String>? = null,
    numeric: Boolean = false,
) {
    val action = scope.rememberAction(actionName) ?: return
    val env = LocalA2uiEnv.current
    if (values.isEmpty() || env?.interactive != true) return
    val view = LocalView.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = PiSpacing.inline).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(lead, style = PiType.caption, color = PiTheme.palette.muted)
        values.take(MAX_PICKS).forEachIndexed { i, v ->
            val label = labels?.getOrNull(i) ?: v
            PiChip(
                text = label,
                enabled = env.canSend,
                onClick = {
                    val value: JsonElement = if (numeric) JsonPrimitive(v.toInt()) else JsonPrimitive(v)
                    scope.fire(action, "$lead $label", env, view, mapOf(contextKey to value))
                },
            )
        }
    }
    A2uiSendCaption(env)
}

@Composable
private fun StepsActions(scope: A2uiComponentScope) {
    val retry = scope.rememberAction("retry")
    val skip = scope.rememberAction("skip")
    if (retry == null && skip == null) return
    val failed by remember(scope) {
        derivedStateOf {
            (scope.value("items") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                .filter { (it["state"] as? JsonPrimitive)?.contentOrNull == "failed" }
                .map { ((it["id"] ?: it["label"]) as? JsonPrimitive)?.contentOrNull.orEmpty() to (it["label"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
        }
    }
    val env = LocalA2uiEnv.current ?: return
    val view = LocalView.current
    for ((id, label) in failed) {
        Row(Modifier.fillMaxWidth().padding(top = PiSpacing.inline), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
            Text(label, style = PiType.caption, color = PiTheme.palette.error, modifier = Modifier.weight(1f))
            if (skip != null) PiChip(text = tr("跳过", "Skip"), enabled = env.canSend, onClick = { scope.fire(skip, tr("跳过：$label", "Skip: $label"), env, view, mapOf("id" to JsonPrimitive(id))) })
            if (retry != null) PiChip(text = tr("重试", "Retry"), enabled = env.canSend, onClick = { scope.fire(retry, tr("重试：$label", "Retry: $label"), env, view, mapOf("id" to JsonPrimitive(id))) })
        }
    }
}

/**
 * The `pi-ui` choice block as a component (D4): the same option rows, but Send fires its
 * typed `submit` action with `{labels}` instead of typing the labels as chat text.
 */
@Composable
private fun A2Choice(scope: A2uiComponentScope, modifier: Modifier) {
    val title by remember(scope) { derivedStateOf { scope.property("title")?.let { scope.dynamicString(it) } } }
    val multi by remember(scope) { derivedStateOf { (scope.value("multi") as? JsonPrimitive)?.contentOrNull == "true" } }
    val options by remember(scope) {
        derivedStateOf {
            (scope.value("options") as? JsonArray).orEmpty().mapNotNull { o ->
                val obj = o as? JsonObject ?: return@mapNotNull null
                val label = (obj["label"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                app.pi.ui.genui.GenBlock.Choice.Option(label, obj.str("detail"), obj.str("fact"), obj.str("image")?.takeIf { it.startsWith("https://") })
            }
        }
    }
    val submit = scope.rememberAction("submit")
    val env = LocalA2uiEnv.current
    val view = LocalView.current
    var key by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    val selected = key.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    val editable = env?.interactive == true
    GenBlockCard(
        glyph = Lucide.SlidersHorizontal,
        name = title ?: tr("选择", "Choice"),
        meta = if (multi) tr("可多选", "pick any") else tr("选一项", "pick one"),
        modifier = modifier,
        footer = if (submit != null && editable) ({
            Column(Modifier.weight(1f)) {
                Text(tr("作为你的回答发送", "Sends as your answer"), style = PiType.caption, color = PiTheme.palette.muted)
                A2uiSendCaption(env)
            }
            PiPrimaryButton(
                label = tr("发送", "Send"),
                compact = true,
                enabled = selected.isNotEmpty() && env?.canSend == true,
                onClick = {
                    val labels = options.filterIndexed { i, _ -> i in selected }.map { it.label }
                    scope.fire(submit, labels.joinToString(", "), env, view, mapOf("labels" to JsonArray(labels.map { JsonPrimitive(it) })))
                },
            )
        }) else null,
    ) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val pictures = options.any { it.image != null }
            options.forEachIndexed { i, option ->
                val tap = {
                    PiTactile.tick(view)
                    val next = when {
                        !multi -> setOf(i)
                        i in selected -> selected - i
                        else -> selected + i
                    }
                    key = next.sorted().joinToString(",")
                }
                if (pictures) {
                    val on = i in selected
                    val selection = if (multi) Modifier.toggleable(on, enabled = editable, role = Role.Checkbox) { tap() } else Modifier.selectable(on, enabled = editable, role = Role.RadioButton, onClick = tap)
                    app.pi.ui.genui.GenPictureOption(option.label, option.detail, option.fact, option.image, on, selection) { if (multi) A2uiCheckMark(on) else A2uiRadioMark(on) }
                } else {
                    A2uiOptionRow(option.label, listOfNotNull(option.detail, option.fact).joinToString(" · ").ifEmpty { null }, i in selected, multi, editable, tap)
                }
            }
        }
    }
}

private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

private const val MAX_PICKS = 12
