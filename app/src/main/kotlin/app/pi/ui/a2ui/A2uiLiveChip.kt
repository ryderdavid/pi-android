package app.pi.ui.a2ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import dev.ynagai.a2ui.compose.A2uiRenderer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The Live chip (D2): when a surface is being updated by a later answer while its own row
 * is scrolled out of view, a chip above the composer names it and its state ("Steps · 3 of
 * 5"); a tap scrolls to it. It leaves when the updates stop or the surface is on screen.
 */
@Composable
fun A2uiLiveChip(store: A2uiSessionStore, listState: LazyListState, rowIndexOfItem: (String) -> Int?) {
    val view by store.view.collectAsStateWithLifecycle()
    val latest = view.liveAt.maxByOrNull { it.value }
    var now by remember { mutableLongStateOf(System.nanoTime() / 1_000_000) }
    LaunchedEffect(latest?.value) {
        now = System.nanoTime() / 1_000_000
        val at = latest?.value ?: return@LaunchedEffect
        delay((at + LIVE_MS - now).coerceAtLeast(0))
        now = System.nanoTime() / 1_000_000
    }
    val surfaceId = latest?.key
    val index = surfaceId?.let { view.fold.owners[it] }?.substringBeforeLast('#')?.let(rowIndexOfItem)
    val offScreen by remember(listState, index) {
        derivedStateOf { index != null && listState.layoutInfo.visibleItemsInfo.none { it.index == index } }
    }
    val show = latest != null && now - latest.value < LIVE_MS && offScreen
    val scope = rememberCoroutineScope()
    val palette = PiTheme.palette
    AnimatedVisibility(visible = show, enter = fadeIn(), exit = fadeOut()) {
        val label = remember(surfaceId, store.renderer.state.surfaces[surfaceId]) { surfaceId?.let { liveLabel(store.renderer, it) }.orEmpty() }
        Box(Modifier.fillMaxWidth().padding(bottom = PiSpacing.small), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(PiShapes.chip)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .piClickable(role = Role.Button, onClickLabel = tr("跳到这里", "Show it"), haptic = PiHaptic.Tick) {
                        val target = index ?: return@piClickable
                        scope.launch { listState.animateScrollToItem(target) }
                    }
                    .padding(horizontal = 14.dp, vertical = PiSpacing.small)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(palette.accent))
                Text(tr("实时", "Live"), style = PiType.label, color = palette.accent)
                Text(label, style = PiType.label, color = palette.text, maxLines = 1)
            }
        }
    }
}

/** "Steps · 3 of 5" for a steps surface; otherwise the surface's own title. */
internal fun liveLabel(renderer: A2uiRenderer, surfaceId: String): String {
    val surface = renderer.state.surfaces[surfaceId] ?: return ""
    val steps = surface.components.values.firstOrNull { it.component == "Steps" }
    if (steps != null) {
        val items = when (val raw = steps.properties["items"]) {
            is JsonArray -> raw
            is JsonObject -> (raw["path"] as? JsonPrimitive)?.contentOrNull?.let { path ->
                path.trim('/').split('/').fold(surface.dataModel as kotlinx.serialization.json.JsonElement?) { node, part ->
                    when (node) {
                        is JsonObject -> node[part]
                        is JsonArray -> part.toIntOrNull()?.let { node.getOrNull(it) }
                        else -> null
                    }
                } as? JsonArray
            }
            else -> null
        }
        if (items != null) {
            val done = items.count { ((it as? JsonObject)?.get("state") as? JsonPrimitive)?.contentOrNull in setOf("done", "skipped") }
            return tr("步骤 · $done / ${items.size}", "Steps · $done of ${items.size}")
        }
    }
    return surfaceTitle(renderer, surfaceId)
}

private const val LIVE_MS = 8_000L
