package app.pi.ui.a2ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.a2ui.A2uiCallTracker
import app.pi.ui.components.PiChip
import app.pi.ui.components.PiSearchField
import app.pi.ui.components.PiSkeletonBlock
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.rememberPiShimmerPhase
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserSearch
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.rememberAction
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Agent functions (D11, task 3.4): search-as-you-type over `a2ui.call`, with no model turn
 * and nothing written to the session. A slow source never makes the owner retype: Pi's
 * shimmer rows while pending, older results kept and dimmed, a quiet "Still searching…"
 * after 10 s, and an unavailable state with Retry only on a real failure.
 */
internal object A2uiAgentFunctions {
    val renderers: Map<String, ComponentRenderer> = mapOf(
        "PeoplePick" to ComponentRenderer { s, m -> A2PeoplePick(s, m) },
    )
}

private data class Person(val id: String, val name: String, val detail: String?)

private fun people(value: kotlinx.serialization.json.JsonElement?): List<Person> =
    ((value as? JsonObject)?.get("items") as? JsonArray ?: value as? JsonArray).orEmptyList().mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val name = o.str("name") ?: o.str("email") ?: return@mapNotNull null
        Person(o.str("id") ?: o.str("email") ?: name, name, o.str("email")?.takeIf { it != name })
    }

private fun JsonArray?.orEmptyList(): List<kotlinx.serialization.json.JsonElement> = this ?: emptyList()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A2PeoplePick(scope: A2uiComponentScope, modifier: Modifier) {
    val env = LocalA2uiEnv.current
    val agent = env?.agent
    val editable = env?.interactive == true
    val multi = (scope.value("multi") as? JsonPrimitive)?.content != "false"
    val done = scope.rememberAction("done")
    val view = LocalView.current
    val palette = PiTheme.palette
    val coroutines = rememberCoroutineScope()
    val tracker = remember { A2uiCallTracker(newId = { UUID.randomUUID().toString() }) }
    var version by remember { mutableIntStateOf(0) }
    var query by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(scope.text("query").orEmpty()) }
    var pickedKey by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    val picked = remember(pickedKey) { pickedKey.split('\u0001').filter { it.isNotEmpty() }.map { it.substringBefore('\u0002') to it.substringAfter('\u0002') } }

    fun send(effects: A2uiCallTracker.Effects) {
        effects.cancel?.let { agent?.cancel(it) }
        val s = effects.send ?: return
        coroutines.launch {
            when (val out = agent?.call(scope.surfaceId, s.callId, "searchContacts", JsonObject(mapOf("q" to JsonPrimitive(s.query))))) {
                is A2uiSessionStore.CallOutcome.Value -> if (out.value != null) tracker.result(s.callId, out.value) else tracker.error(s.callId)
                is A2uiSessionStore.CallOutcome.Failed -> if (out.reason != "cancelled") { if (out.reason == "closed" || out.reason == "io") tracker.disconnected() else tracker.error(s.callId) }
                null -> tracker.disconnected()
            }
            version++
        }
        version++
    }
    // The clock that drives the debounce, the slow caption and the 60 s failure.
    LaunchedEffect(tracker, version) {
        val at = tracker.nextTickAt() ?: return@LaunchedEffect
        delay((at - System.currentTimeMillis()).coerceAtLeast(0))
        send(tracker.tick(System.currentTimeMillis()))
        version++
    }
    LaunchedEffect(env?.connected) { if (env?.connected == false && tracker.disconnected()) version++ }
    // The tracker is plain state; [version] is what tells Compose it moved.
    val phase = remember(version) { tracker.phase }
    val results = remember(version) { people(tracker.results) }
    val dimmed = remember(version) { tracker.dimmed }
    GenBlockCard(glyph = Lucide.UserSearch, name = scope.text("label") ?: tr("选人", "Pick people"), meta = if (picked.isNotEmpty()) tr("已选 ${picked.size}", "${picked.size} picked") else null, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            if (picked.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                picked.forEach { (id, name) ->
                    PiChip(text = "$name ×", selected = true, enabled = editable, onClick = {
                        PiTactile.tick(view)
                        val next = picked.filter { it.first != id }
                        pickedKey = next.joinToString("\u0001") { "${it.first}\u0002${it.second}" }
                        scope.writeValue("value", JsonArray(next.map { JsonPrimitive(it.first) }))
                    })
                }
            }
            if (editable && agent != null) {
                PiSearchField(
                    value = query,
                    onValueChange = { q -> query = q; send(tracker.type(q, System.currentTimeMillis())) },
                    placeholder = tr("输入名字或邮箱", "Type a name or email"),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            when (phase) {
                is A2uiCallTracker.Phase.Pending, is A2uiCallTracker.Phase.Waiting -> if (results.isEmpty()) {
                    val shimmer = rememberPiShimmerPhase()
                    repeat(3) { PiSkeletonBlock(Modifier.fillMaxWidth().height(36.dp), PiShapes.cardInner, shimmer) }
                }
                is A2uiCallTracker.Phase.Unavailable -> Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(tr("联系人来源暂时不可用", "Contacts are unavailable right now"), style = PiType.caption, color = palette.muted, modifier = Modifier.weight(1f))
                    PiTextAction(label = tr("重试", "Retry"), onClick = { send(tracker.retry(System.currentTimeMillis())) })
                }
                else -> Unit
            }
            Column(Modifier.alpha(if (dimmed) 0.5f else 1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                results.take(8).forEach { p ->
                    val on = picked.any { it.first == p.id }
                    A2uiOptionRow(p.name, p.detail, on, multi, editable) {
                        PiTactile.tick(view)
                        val next = when {
                            on -> picked.filter { it.first != p.id }
                            multi -> picked + (p.id to p.name)
                            else -> listOf(p.id to p.name)
                        }
                        pickedKey = next.joinToString("\u0001") { "${it.first}\u0002${it.second}" }
                        scope.writeValue("value", JsonArray(next.map { JsonPrimitive(it.first) }))
                    }
                }
            }
            if ((phase as? A2uiCallTracker.Phase.Pending)?.slow == true) {
                Text(tr("还在找…", "Still searching…"), style = PiType.caption, color = palette.muted, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (editable && done != null) {
                Column(Modifier.fillMaxWidth().padding(top = PiSpacing.small), horizontalAlignment = androidx.compose.ui.Alignment.End) {
                    app.pi.ui.components.PiPrimaryButton(tr("就这些人", "Done"), compact = true, enabled = picked.isNotEmpty() && env.canSend, onClick = {
                        scope.fire(done, picked.joinToString(", ") { it.second }, env, view, mapOf("ids" to JsonArray(picked.map { JsonPrimitive(it.first) })))
                    })
                    A2uiSendCaption(env)
                }
            }
        }
    }
}
