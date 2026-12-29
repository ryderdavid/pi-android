package app.pi.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.PiResponses
import app.pi.ui.components.PiCheckDisc
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiHeldRow
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiModelMark
import app.pi.ui.components.PiModelMarkSize
import app.pi.ui.components.PiPopover
import app.pi.ui.components.PiSheetChromeMetrics
import app.pi.ui.components.PiType
import app.pi.ui.components.piInteractiveSurface
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

private const val COLUMNS = 3
private val TileHeight = 100.dp
private val MenuWidth = 208.dp

/** The pinned models of the chat's picker (openspec pinned-model-tiles): a tap chooses, holding offers Unpin. */
@Composable
internal fun PinnedModelTiles(
    models: List<PiResponses.ModelInfo>,
    nameOf: (PiResponses.ModelInfo) -> String,
    inUse: (PiResponses.ModelInfo) -> Boolean,
    onPick: (PiResponses.ModelInfo) -> Unit,
    onUnpin: (PiResponses.ModelInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
        models.chunked(COLUMNS).forEach { row ->
            // Tiles beside each other are as tall as the one with the longest name.
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
                row.forEachIndexed { column, model ->
                    key(modelPinKey(model.provider, model.id)) {
                        Tile(model, nameOf(model), inUse(model), lastColumn = column == COLUMNS - 1, { onPick(model) }, { onUnpin(model) }, Modifier.weight(1f).fillMaxHeight())
                    }
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Tile(model: PiResponses.ModelInfo, name: String, inUse: Boolean, lastColumn: Boolean, onPick: () -> Unit, onUnpin: () -> Unit, modifier: Modifier) {
    val palette = PiTheme.palette
    val base = PiSheetChromeMetrics.sheetCardBg
    val surface = if (inUse) lerp(base, palette.accent, 0.055f) else base
    val mark = remember(model) { ModelMakers.of(model.provider, model.id, model.name) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var held by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    Box(modifier.onSizeChanged { height = it.height }) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .heightIn(min = TileHeight)
                .piInteractiveSurface(
                    depth = if (inUse || held) PiDepth.Raised else PiDepth.Card,
                    shape = PiShapes.card,
                    containerColor = surface,
                    borderColor = if (inUse) palette.accent.copy(alpha = 0.45f) else palette.borderMuted.copy(alpha = 0.55f),
                    borderWidth = if (inUse) PiSpacing.hairline else PiSpacing.hairlineThin,
                    role = Role.Button,
                    pressedScale = PiMotion.pressScale,
                    haptic = PiHaptic.Click,
                    onLongClickLabel = tr("取消置顶", "Unpin"),
                    onLongClick = {
                        // As PiMenu: a popover over an open keyboard would move with the sheet.
                        focus.clearFocus(force = true)
                        keyboard?.hide()
                        held = true
                    },
                    onClick = onPick,
                )
                .semantics { selected = inUse }
                .testTag("pinned-tile")
                .padding(top = PiSpacing.cardPadding, start = PiSpacing.inline, end = PiSpacing.inline, bottom = PiSpacing.inline),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PiModelMark(mark.maker, mark.service, surface, PiModelMarkSize.Tile, contentDescription = model.provider)
            Box(Modifier.weight(1f).padding(top = PiSpacing.inline), contentAlignment = Alignment.Center) {
                Text(name, style = PiType.chipLabel, color = palette.text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (inUse) PiCheckDisc(Modifier.align(Alignment.TopEnd).padding(PiSpacing.inline))
        if (held) {
            val below = with(LocalDensity.current) { height.toDp() } + PiSpacing.blockGap
            PiPopover(onDismiss = { held = false }, below = below, alignEnd = lastColumn, modifier = Modifier.width(MenuWidth)) {
                PiHeldRow(PiIcons.PinOff, tr("取消置顶", "Unpin")) { held = false; onUnpin() }
            }
        }
    }
}
