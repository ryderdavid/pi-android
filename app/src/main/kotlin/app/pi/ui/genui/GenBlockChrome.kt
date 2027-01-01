package app.pi.ui.genui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pi.i18n.tr
import app.pi.ui.a2ui.GraphicThumbs
import app.pi.ui.a2ui.GraphicWhy
import app.pi.ui.a2ui.LocalJudgedGraphic
import app.pi.ui.a2ui.graphicShade
import app.pi.ui.a2ui.rememberGraphicJudge
import app.pi.ui.components.PiCard
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.ChartColumn
import com.composables.icons.lucide.FolderInput
import com.composables.icons.lucide.Circle
import com.composables.icons.lucide.CircleDot
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.PanelsTopLeft
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Table
import com.composables.icons.lucide.Workflow
import com.composables.icons.lucide.X

/**
 * The one chrome every generated block wears (`R-Blocks`): it reads like a Pi tool card —
 * glyph, name, meta — on a `cardBg` card of radius 16 with a hairline border at Card
 * depth (`R-Tokens`: "Card · generated block").
 *
 * `pi.css` `.a2h` / `.a2b` / `.a2f`, in tokens:
 *
 * ```
 * header   padding 9 12 (6 at the end when it carries icon buttons), gap 7
 *          glyph 16 accent · name 14/20 600 · meta mono 12 muted
 * body     padding 2 12 12
 * footer   0.5dp outlineVariant rule, padding 8 12, gap 8, 13/18 muted
 * ```
 *
 * The header's icon buttons are 48dp touch targets, so a header that carries them is
 * 48dp tall instead of the board's 38: the board draws a 34dp visual, and the hit area
 * is not negotiable.
 */
@Composable
fun GenBlockCard(
    glyph: ImageVector?,
    name: String,
    meta: String?,
    modifier: Modifier = Modifier,
    accentOutline: Boolean = false,
    containerColor: Color = PiTheme.palette.cardBg,
    nameColor: Color = PiTheme.palette.text,
    glyphTint: Color = PiTheme.palette.accent,
    leading: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    footer: (@Composable RowScope.() -> Unit)? = null,
    contentPadding: PaddingValues = GenBodyPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = PiTheme.palette
    // His thumbs in the title line, and under the card the line that a tap opens (openspec graphics-library D19).
    val graphic = LocalJudgedGraphic.current
    val me = remember { Any() }
    val judged = graphic?.takeIf { it.takenBy(me) }
    DisposableEffect(graphic) { onDispose { graphic?.left(me) } }
    val judge = judged?.let { rememberGraphicJudge(it.verdicts, it.key) }
    // What is said for a moment stands above the message box, or in the title line where a chat has no such place.
    val host = LocalGenUiHost.current
    var inTitle by remember { mutableStateOf<String?>(null) }
    val word = judge?.says
    LaunchedEffect(word) { inTitle = word?.takeUnless { host.notice(it, warning = judge?.saved == false) } }
    val bring = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val thumbs: (@Composable RowScope.() -> Unit)? = if (judge?.mark?.known == true) ({ GraphicThumbs(judge, small = true); actions?.invoke(this) }) else actions
    PiCard(
        modifier = modifier.fillMaxWidth().then(if (judge != null) Modifier.onSizeChanged { size = it }.bringIntoViewRequester(bring) else Modifier),
        depth = PiDepth.Card,
        shape = PiShapes.card,
        containerColor = containerColor,
        borderColor = if (accentOutline) palette.accent else null,
        borderWidth = if (accentOutline) PiSpacing.hairline else PiSpacing.hairlineThin,
    ) {
        GenBlockHeader(
            glyph = glyph,
            name = name,
            meta = inTitle ?: meta,
            nameColor = nameColor,
            glyphTint = glyphTint,
            leading = leading,
            actions = thumbs,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
        if (footer != null) {
            PiDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = GenFooterMinHeight)
                    .padding(PiSpacing.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
                content = footer,
            )
        }
        if (judge != null) GraphicWhy(judge, bring, { size }, Modifier.background(graphicShade()).padding(top = PiSpacing.inline))
    }
}

@Composable
private fun GenBlockHeader(
    glyph: ImageVector?,
    name: String,
    meta: String?,
    nameColor: Color,
    glyphTint: Color,
    leading: (@Composable () -> Unit)?,
    actions: (@Composable RowScope.() -> Unit)?,
) {
    val palette = PiTheme.palette
    val hasActions = actions != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GenHeaderMinHeight)
            .padding(
                start = PiSpacing.cardPadding,
                end = if (hasActions) PiSpacing.small else PiSpacing.cardPadding,
                top = if (hasActions) 0.dp else GenHeaderVertical,
                bottom = if (hasActions) 0.dp else GenHeaderVertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GenHeaderGap),
    ) {
        when {
            leading != null -> leading()
            glyph != null -> Icon(
                imageVector = glyph,
                contentDescription = null,
                tint = glyphTint,
                modifier = Modifier.size(GenGlyphSize),
            )
        }
        val nameText: @Composable (Modifier) -> Unit = { m ->
            Text(
                text = name,
                modifier = m,
                style = PiType.body.copy(fontWeight = FontWeight.SemiBold),
                color = nameColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val metaText: @Composable () -> Unit = {
            if (!meta.isNullOrBlank()) {
                Text(
                    text = meta,
                    style = PiTheme.text.monoSmall,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actions != null) {
            // `C-Visuals`: the meta follows the name and the buttons sit at the end.
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GenHeaderGap),
            ) {
                nameText(Modifier.weight(1f, fill = false))
                metaText()
            }
            actions()
        } else {
            // `R-Blocks`: the meta sits at the right end, like a tool card's reading.
            nameText(Modifier.weight(1f))
            metaText()
        }
    }
}

/** One icon-only header button: a 48dp target around a 16dp accent glyph. */
@Composable
internal fun GenHeaderButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = PiTheme.palette.accent,
    /** Narrower than the usual target, where several stand side by side. */
    width: Modifier = Modifier,
) {
    Box(
        modifier = width
            .size(GenTouchTarget)
            .clip(CircleShape)
            .piClickable(
                role = Role.Button,
                onClickLabel = contentDescription,
                haptic = PiHaptic.Tick,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(GenGlyphSize),
        )
    }
}

/**
 * The header's expand affordance (`C-Visuals`' maximize icon): always the same small
 * button, asking the host to open the block large — the side canvas when unfolded, a
 * full-height sheet otherwise. Nothing when the block is already drawn large.
 */
@Composable
internal fun genExpandAction(block: GenBlock, expanded: Boolean): (@Composable RowScope.() -> Unit)? {
    if (expanded) return null
    val host = LocalGenUiHost.current
    val label = if (host.hasCanvas) tr("在画布中打开", "Open in canvas") else tr("放大查看", "Expand")
    return {
        GenHeaderButton(
            icon = PiIcons.OpenInFull,
            contentDescription = label,
            onClick = { host.expand(block) },
        )
    }
}

/** The body text a footer carries (`.a2f`: 13/18 muted). */
@Composable
internal fun GenFooterText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = PiType.caption,
        color = PiTheme.palette.muted,
    )
}

/**
 * The citation numerals of a block's footer (`.cite`: accent mono on `selectedBg`, tag
 * radius 6). Each opens that source through [GenUiHost.openCitation]. The tag stays
 * the board's size; the tap area around it is 32dp so a footer does not grow to 48.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GenCitations(numbers: List<Int>, modifier: Modifier = Modifier) {
    if (numbers.isEmpty()) return
    val host = LocalGenUiHost.current
    val palette = PiTheme.palette
    FlowRow(
        modifier = modifier,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        numbers.forEach { n ->
            val label = tr("来源 $n", "Source $n")
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = GenCiteTarget, minHeight = GenCiteTarget)
                    .clip(PiShapes.tag)
                    .piClickable(
                        role = Role.Button,
                        onClickLabel = label,
                        haptic = PiHaptic.Tick,
                        onClick = { host.openCitation(n) },
                    )
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = n.toString(),
                    modifier = Modifier
                        .clip(PiShapes.tag)
                        .background(palette.selectedBg)
                        .sizeIn(minWidth = GenCiteSize, minHeight = GenCiteSize)
                        .padding(horizontal = 5.dp),
                    style = PiTheme.text.monoSmall.copy(fontWeight = FontWeight.Medium),
                    color = palette.accent,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A small tag (`.tag`): 12/16 medium on a tonal ground, radius 6. */
@Composable
internal fun GenTag(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = PiTheme.palette.muted,
    background: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Text(
        text = text,
        modifier = modifier
            .clip(PiShapes.tag)
            .background(background)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        style = PiType.label.copy(letterSpacing = 0.sp),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The glyphs the blocks draw. The everyday ones come from [PiIcons]; these few have no
 * semantic name there yet, so they name the Lucide drawing directly (same family, same
 * stroke).
 */
internal object GenGlyphs {
    val Comparison: ImageVector get() = Lucide.Table
    val Steps: ImageVector get() = Lucide.ListChecks
    val Choice: ImageVector get() = Lucide.SlidersHorizontal
    val Chart: ImageVector get() = Lucide.ChartColumn
    val Flow: ImageVector get() = Lucide.Workflow
    val Sketch: ImageVector get() = Lucide.PanelsTopLeft
    val Brief: ImageVector get() = Lucide.ListChecks
    val Move: ImageVector get() = Lucide.FolderInput
    val StepTodo: ImageVector get() = Lucide.Circle
    val StepActive: ImageVector get() = Lucide.CircleDot
    val No: ImageVector get() = Lucide.X
    val Branch: ImageVector get() = Lucide.GitBranch
    val Notes: ImageVector get() = Lucide.BookOpen
    val Web: ImageVector get() = Lucide.Globe
    val Mail: ImageVector get() = Lucide.Mail
    val Calendar: ImageVector get() = Lucide.Calendar

    fun sourceKind(kind: String): ImageVector = when (kind) {
        "notes" -> Notes
        "web" -> Web
        "mail" -> Mail
        "calendar" -> Calendar
        else -> PiIcons.FileText
    }
}

// The numbers of `pi.css` `.a2*`, named once.
internal val GenBodyPadding = PaddingValues(
    start = PiSpacing.cardPadding,
    end = PiSpacing.cardPadding,
    top = PiSpacing.tiny,
    bottom = PiSpacing.cardPadding,
)
internal val GenHeaderVertical = 9.dp
internal val GenHeaderMinHeight = 38.dp
internal val GenHeaderGap = 7.dp
internal val GenGlyphSize = 16.dp
internal val GenTouchTarget = 48.dp
internal val GenFooterMinHeight = 34.dp
internal val GenCiteSize = 18.dp
internal val GenCiteTarget = 32.dp
