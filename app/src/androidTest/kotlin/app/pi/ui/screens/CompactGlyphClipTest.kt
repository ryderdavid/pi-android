package app.pi.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.protocol.PiResponses
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiType
import app.pi.ui.models.ModelPill
import app.pi.ui.theme.PiPalette
import app.pi.ui.components.composerTextStyleOf
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiTypographyProfile
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Compact single-line text keeps whole glyphs (openspec sessions-archive-and-chat-pin D10, task
 * 5A.2): the chat header's title and subtitle, the composer's draft, its chips and a slim session
 * row, at font scale 1.0 / 1.3 / 2.0 with the default Plex face and the system, serif and kai
 * alternatives.
 *
 * Each probe draws its text in a pure ink colour (magenta for `text`, cyan for `muted`) and
 * compares the rows of ink captured inside the real composable with the same string in the same
 * style drawn unconstrained below it. A cropped `g` tail or `É` accent loses ink rows; a parent
 * clip also shows as clipped bounds smaller than unclipped bounds. Captures go to the app's
 * external files dir under `clip/` (`clip-<phase>-…png`, phase from `-e clipPhase`).
 */
@RunWith(AndroidJUnit4::class)
class CompactGlyphClipTest {
    @get:Rule val rule = createComposeRule()

    private enum class Face(val key: String) {
        Plex(PiTypographyProfile.FONT_SANS),
        System(PiTypographyProfile.FONT_SYSTEM),
        Serif(PiTypographyProfile.FONT_SERIF),
        Kai(PiTypographyProfile.FONT_KAI),
    }

    private data class Config(val face: Face, val scale: Float) {
        val label: String get() = "${face.name.lowercase()}-${"%.1f".format(scale)}"
    }

    private enum class Ink { Text, Muted }

    /** One measured text: how to find it inside the component and which ink it is drawn in. */
    private data class Probe(val key: String, val text: String, val ink: Ink, val style: @Composable () -> TextStyle)

    private var config by mutableStateOf(Config(Face.Plex, 1f))
    private var scene by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var probes by mutableStateOf<List<Probe>>(emptyList())
    private var refWidths by mutableStateOf<Map<String, Int>>(emptyMap())
    private var refMultiLine by mutableStateOf<Set<String>>(emptySet())
    private var refEllipsis by mutableStateOf<Set<String>>(emptySet())
    /** A wrapped probe's reference repeats the component's own line breaks, one hard line each. */
    private var refTexts by mutableStateOf<Map<String, String>>(emptyMap())

    private val phase: String = InstrumentationRegistry.getArguments().getString("clipPhase") ?: "after"
    private val outDir: File? by lazy {
        InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
            ?.let { File(it, "clip").apply { mkdirs() } }
    }
    private val report = StringBuilder()
    private val failures = mutableListOf<String>()

    private val configs = listOf(1f, 1.3f, 2f).flatMap { scale -> Face.entries.map { Config(it, scale) } }

    @Composable
    private fun Harness() {
        val base = LocalDensity.current
        val cfg = config
        // Scale 1.0 keeps the device's own density, so a system font scale (and Android's
        // non-linear font scaling) applies to it; 1.3 and 2.0 are linear overrides.
        val density = if (cfg.scale == 1f) base else Density(base.density, fontScale = cfg.scale)
        CompositionLocalProvider(LocalDensity provides density) {
            PiTheme(
                dark = false,
                palette = PiPalette.Light.copy(text = INK_TEXT, muted = INK_MUTED, accent = INK_CARET),
                typographyProfile = PiTypographyProfile.build(proseFont = cfg.face.key),
            ) {
                Column(Modifier.fillMaxSize().background(Color.White).systemBarsPadding()) {
                    Box(Modifier.fillMaxWidth().testTag(COMPONENT)) { scene?.invoke() }
                    Column(Modifier.fillMaxWidth().padding(start = 24.dp, top = 8.dp).testTag(REFS)) {
                        for (probe in probes) {
                            val widthPx = refWidths[probe.key] ?: continue
                            val multi = probe.key in refMultiLine
                            Text(
                                text = refTexts[probe.key] ?: probe.text,
                                style = probe.style(),
                                color = if (probe.ink == Ink.Text) INK_TEXT else INK_MUTED,
                                maxLines = if (multi) Int.MAX_VALUE else 1,
                                softWrap = false,
                                overflow = if (probe.key in refEllipsis) TextOverflow.Ellipsis else TextOverflow.Visible,
                                modifier = Modifier
                                    .padding(vertical = 14.dp)
                                    .layout { m, _ ->
                                        val p = m.measure(if (multi) Constraints(minWidth = widthPx) else Constraints.fixedWidth(widthPx))
                                        layout(p.width, p.height) { p.place(0, 0) }
                                    }
                                    .testTag("ref-${probe.key}"),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun componentNode(probe: Probe): SemanticsNodeInteraction =
        rule.onNode(hasText(probe.text) and hasAnyAncestor(hasTestTag(COMPONENT)), useUnmergedTree = true)

    /** The component's lines joined with hard breaks, so the reference wraps exactly like it. */
    private fun TextLayoutResult.hardLines(text: String): String =
        (0 until lineCount).joinToString("\n") { text.substring(getLineStart(it), getLineEnd(it, visibleEnd = true)) }

    private fun layoutOf(node: SemanticsNodeInteraction): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first()
    }

    private fun DpRect.px(): IntArray {
        val d = rule.density.density
        return intArrayOf((left.value * d).toInt(), (top.value * d).toInt(), (right.value * d).toInt(), (bottom.value * d).toInt())
    }

    /** Rows of [ink] inside the rectangle, as `[top, bottom]` (inclusive), or null when there is none. */
    private fun Bitmap.inkRows(left: Int, top: Int, right: Int, bottom: Int, ink: Ink): IntArray? {
        val l = max(0, left)
        val r = min(width, right)
        if (r <= l) return null
        val row = IntArray(r - l)
        var first = -1
        var last = -1
        for (y in max(0, top) until min(height, bottom)) {
            getPixels(row, 0, row.size, l, y, row.size, 1)
            if (row.any { isInk(it, ink) }) {
                if (first < 0) first = y
                last = y
            }
        }
        return if (first < 0) null else intArrayOf(first, last)
    }

    /** Captures the current scene under every config, measuring each probe against its reference. */
    private fun measure(name: String, sceneProbes: List<Probe>, content: @Composable () -> Unit) {
        probes = sceneProbes
        scene = content
        for (cfg in configs) {
            config = cfg
            refWidths = emptyMap()
            rule.waitForIdle()
            val widths = mutableMapOf<String, Int>()
            val multi = mutableSetOf<String>()
            val ellipsized = mutableSetOf<String>()
            val texts = mutableMapOf<String, String>()
            for (probe in sceneProbes) {
                // A chip pushed past the end of a horizontally scrolling row is scrolled into view
                // first: horizontal overflow is not what this test measures.
                runCatching { componentNode(probe).performScrollTo() }
                rule.waitForIdle()
                val layout = layoutOf(componentNode(probe))
                if (layout.lineCount > 1) texts[probe.key] = layout.hardLines(probe.text)
                widths[probe.key] = layout.size.width
                if (layout.lineCount > 1) multi += probe.key
                if (layout.isLineEllipsized(layout.lineCount - 1)) ellipsized += probe.key
            }
            refMultiLine = multi
            refEllipsis = ellipsized
            refTexts = texts
            refWidths = widths
            rule.waitForIdle()
            // Each probe is captured after scrolling it into view (chips share one scrolling row).
            for ((i, probe) in sceneProbes.withIndex()) {
                runCatching { componentNode(probe).performScrollTo() }
                rule.waitForIdle()
                val shot = rule.onRoot().captureToImage().asAndroidBitmap()
                if (i == 0) save(shot, "$name-${cfg.label}")
                check(shot, name, cfg, probe)
            }
        }
    }

    private fun check(shot: Bitmap, scene: String, cfg: Config, probe: Probe) {
        val tag = "$scene/${probe.key}@${cfg.label}"
        val node = componentNode(probe)
        val layout = layoutOf(node)
        val isField = node.fetchSemanticsNode().config.getOrNull(SemanticsActions.SetText) != null
        val unclipped = node.getUnclippedBoundsInRoot().px()
        val clipped = node.getBoundsInRoot().px()
        val pad = if (isField) 0 else (8 * rule.density.density).toInt()
        val comp = shot.inkRows(unclipped[0] - 2, unclipped[1] - pad, unclipped[2] + 2, unclipped[3] + pad, probe.ink)
        val refBounds = rule.onNodeWithTag("ref-${probe.key}", useUnmergedTree = true).getUnclippedBoundsInRoot().px()
        val refPad = (14 * rule.density.density).toInt()
        val ref = shot.inkRows(refBounds[0] - 2, refBounds[1] - refPad, refBounds[2] + 2, refBounds[3] + refPad, probe.ink)
        val compH = comp?.let { it[1] - it[0] + 1 } ?: 0
        val refH = ref?.let { it[1] - it[0] + 1 } ?: 0
        val line = buildString {
            append("$tag field=$isField nodeH=${unclipped[3] - unclipped[1]} clippedH=${clipped[3] - clipped[1]}")
            append(" layoutH=${layout.size.height} lines=${layout.lineCount} lineTop=${layout.getLineTop(0)}")
            append(" lineBottom=${layout.getLineBottom(layout.lineCount - 1)} baseline=${layout.firstBaseline}")
            append(" compInk=${compH}px")
            if (comp != null && !isField) append(" (top ${comp[0] - unclipped[1]}, bottom ${comp[1] - unclipped[1]} from node top)")
            append(" refInk=${refH}px")
            if (ref != null) append(" (top ${ref[0] - refBounds[1]}, bottom ${ref[1] - refBounds[1]} from ref top)")
        }
        report.appendLine(line)
        android.util.Log.i("CompactGlyphClip", line)
        if (refH == 0) failures += "$tag: reference drew no ink"
        if (compH + 1 < refH) failures += "$tag: ${refH - compH}px of glyph cropped (component ${compH}px vs unconstrained ${refH}px)"
        if (clipped[3] - clipped[1] + 1 < unclipped[3] - unclipped[1]) {
            failures += "$tag: a parent clips the text node (${clipped[3] - clipped[1]} of ${unclipped[3] - unclipped[1]}px visible)"
        }
        if (comp != null && !isField && (comp[0] < unclipped[1] - 1 || comp[1] > unclipped[3] + 1)) {
            failures += "$tag: ink rows ${comp[0]}..${comp[1]} leave the text box ${unclipped[1]}..${unclipped[3]}"
        }
    }

    private fun save(bitmap: Bitmap, name: String) {
        val dir = outDir ?: return
        File(dir, "clip-$phase-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun finish(name: String) {
        outDir?.let { File(it, "clip-$phase-$name.txt").writeText(report.toString() + failures.joinToString("\n", "\nFAILURES\n")) }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Composable
    private fun TopBar(title: String, subtitle: String) {
        ChatTopBar(
            engineLabel = "PRoot",
            sessionTitle = title,
            workspaceName = subtitle,
            searchOpen = false,
            scrolled = false,
            toolsExpanded = false,
            onOpenSessions = {},
            onOpenWorkspace = {},
            onOpenTerminal = {},
            onToggleSearch = {},
            onJumpQuestion = {},
            onToggleTools = {},
            onAction = {},
        )
    }

    @Composable
    private fun ComposerUnderTest(draft: String, onDraftChange: (String) -> Unit = {}) {
        Composer(
            draft = draft,
            onDraftChange = onDraftChange,
            thinkingLevel = "off",
            streaming = false,
            canFollowUp = false,
            canSteer = false,
            model = ModelPill(CHIP, CHIP, "anthropic"),
            onOpenModel = {},
            onCycleModel = {},
            onCycleThinking = {},
            onPickThinking = {},
            onOpenPalette = {},
            onOpenBash = {},
            onOpenBashExcluded = {},
            onOpenMention = {},
            onPickAttachment = {},
            contextUsage = PiResponses.ContextUsage(tokens = 42_000, contextWindow = 100_000, percent = 42.0),
            onOpenContext = {},
            canClear = true,
            onClear = {},
            onSteer = {},
            onFollowUp = {},
            onSend = {},
            onStop = {},
            extensionChip = ComposerExtensionChipState(label = EXT_CHIP, count = 1, hasInteractive = false),
            onOpenExtensions = {},
        )
    }

    private val titleStyle: @Composable () -> TextStyle = { PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold) }
    private val subtitleStyle: @Composable () -> TextStyle = { PiType.label }
    private val draftStyle: @Composable () -> TextStyle = { composerTextStyleOf(PiTheme.text.prose) }
    private val chipStyle: @Composable () -> TextStyle = { PiType.chipLabel }

    @Test fun chatHeaderTitleAndSubtitleKeepWholeGlyphs() {
        rule.setContent { Harness() }
        for ((i, title) in listOf("Session archiving", SAMPLE).withIndex()) {
            measure(
                "header$i",
                listOf(Probe("title", title, Ink.Text, titleStyle), Probe("subtitle", SUBTITLE, Ink.Muted, subtitleStyle)),
            ) { TopBar(title, SUBTITLE) }
        }
        finish("header")
    }

    @Test fun longHeaderTitleEllipsizesOnOneLine() {
        rule.setContent { Harness() }
        measure("header-long", listOf(Probe("title", LONG_TITLE, Ink.Text, titleStyle))) { TopBar(LONG_TITLE, SUBTITLE) }
        for (cfg in configs) {
            config = cfg
            rule.waitForIdle()
            val layout = layoutOf(componentNode(Probe("title", LONG_TITLE, Ink.Text, titleStyle)))
            if (layout.lineCount != 1 || !layout.isLineEllipsized(0)) {
                failures += "header-long@${cfg.label}: ${layout.lineCount} lines, ellipsized=${layout.isLineEllipsized(0)}"
            }
        }
        finish("header-long")
    }

    @Test fun composerDraftAndChipsKeepWholeGlyphs() {
        rule.setContent { Harness() }
        for ((i, draft) in listOf("one more thing.", SAMPLE).withIndex()) {
            measure(
                "composer$i",
                listOf(
                    Probe("draft", draft, Ink.Text, draftStyle),
                    Probe("model", CHIP, Ink.Text, chipStyle),
                    Probe("ext", EXT_CHIP, Ink.Text, chipStyle),
                    Probe("context", "42%", Ink.Text) { PiType.numeric },
                ),
            ) { ComposerUnderTest(draft) }
        }
        finish("composer")
    }

    @Test fun slimRowTitleAndChipsKeepWholeGlyphs() {
        rule.setContent { Harness() }
        measure(
            "slim",
            listOf(
                Probe("title", "$SAMPLE archiving", Ink.Text) { PiType.rowTitle.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold) },
                Probe("project", SAMPLE, Ink.Muted) { PiType.label },
            ),
        ) {
            Column(Modifier.width(360.dp)) {
                SlimSessionRow(
                    title = "$SAMPLE archiving",
                    ageText = slimAgeLabel(3 * 60 * 60_000L, zh = false),
                    countText = slimMessageCountLabel(12, zh = false),
                    chips = listOf(SlimRowChip.Project(SAMPLE, scratch = false)),
                    trailing = SlimRowTrailing.More,
                    onOpen = {},
                    onLongPress = {},
                    onTrailing = {},
                    position = PiCardGroupPosition.Single,
                    named = true,
                )
            }
        }
        finish("slim")
    }

    /**
     * The caret stays inside the field and the draft goes from one line to wrapped input without
     * cropping: caret ink (accent) spans its cursor rect, and every wrapped line keeps its glyphs.
     */
    @Test fun caretAndWrapTransitionStayInsideTheField() {
        var draft by mutableStateOf("one more thing.")
        rule.setContent { Harness() }
        for (scale in listOf(1f, 2f)) {
            for (face in listOf(Face.Plex, Face.System)) {
                val cfg = Config(face, scale)
                config = cfg
                draft = "one more thing."
                probes = emptyList()
                scene = { ComposerUnderTest(draft) { draft = it } }
                rule.waitForIdle()
                val field = rule.onNodeWithTag("composer-input")
                // Focus without a touch: no selection handle is drawn under the caret.
                field.performSemanticsAction(SemanticsActions.RequestFocus)
                rule.waitForIdle()
                rule.mainClock.autoAdvance = false
                val oneLine = layoutOf(field)
                val oneLineBounds = field.getUnclippedBoundsInRoot().px()
                val clipped = field.getBoundsInRoot().px()
                val shot = rule.onRoot().captureToImage().asAndroidBitmap()
                rule.mainClock.autoAdvance = true
                save(shot, "caret-${cfg.label}")
                val selection = field.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
                val cursor = oneLine.getCursorRect(selection.end)
                val caretX = oneLineBounds[0] + cursor.left.toInt()
                val caretWidth = (3 * rule.density.density).toInt()
                val caret = shot.caretRun(caretX - 2, caretX + caretWidth, oneLineBounds[1], oneLineBounds[3])
                val line = "caret@${cfg.label}: field=${oneLineBounds.toList()} clipped=${clipped.toList()} cursorRect=${cursor.top}..${cursor.bottom} caretInk=${caret?.toList()}"
                report.appendLine(line)
                if (oneLine.lineCount != 1) failures += "caret@${cfg.label}: draft is not one line"
                if (caret == null) {
                    failures += "caret@${cfg.label}: caret not visible inside the field"
                } else if (caret[1] - caret[0] + 1 + 2 < (cursor.bottom - cursor.top).toInt()) {
                    failures += "caret@${cfg.label}: caret cropped (${caret[1] - caret[0] + 1}px of ${cursor.bottom - cursor.top})"
                } else if (caret[0] < clipped[1] || caret[1] > clipped[3]) {
                    failures += "caret@${cfg.label}: caret rows ${caret[0]}..${caret[1]} leave the visible field ${clipped[1]}..${clipped[3]}"
                }

                // Wrap: a longer draft grows the field instead of scrolling or cropping its lines.
                val long = "one more thing. Égjpqy 中文 keeps going so the draft wraps onto a second and third line gjpqy."
                draft = long
                rule.waitForIdle()
                val wrapped = layoutOf(field)
                val wrappedBounds = field.getUnclippedBoundsInRoot().px()
                if (wrapped.lineCount < 2) failures += "wrap@${cfg.label}: draft did not wrap"
                if (wrappedBounds[3] - wrappedBounds[1] <= oneLineBounds[3] - oneLineBounds[1]) {
                    failures += "wrap@${cfg.label}: field did not grow (${wrappedBounds[3] - wrappedBounds[1]}px)"
                }
                probes = listOf(Probe("draft", long, Ink.Text, draftStyle))
                refMultiLine = setOf("draft")
                refEllipsis = emptySet()
                refTexts = mapOf("draft" to wrapped.hardLines(long))
                refWidths = mapOf("draft" to wrapped.size.width)
                rule.waitForIdle()
                val wrapShot = rule.onRoot().captureToImage().asAndroidBitmap()
                save(wrapShot, "wrap-${cfg.label}")
                check(wrapShot, "wrap", cfg, probes.single())
                probes = emptyList()
                refWidths = emptyMap()
                refTexts = emptyMap()
            }
        }
        finish("caret")
    }

    /**
     * The first unbroken run of caret ink (accent green) in the caret's column, as `[top, bottom]`.
     * Only the first run counts, so the selection handle drawn below the caret is not mistaken
     * for a taller caret.
     */
    private fun Bitmap.caretRun(left: Int, right: Int, top: Int, bottom: Int): IntArray? {
        val l = max(0, left)
        val row = IntArray(max(0, min(width, right) - l))
        if (row.isEmpty()) return null
        var first = -1
        var last = -1
        for (y in max(0, top) until min(height, bottom)) {
            getPixels(row, 0, row.size, l, y, row.size, 1)
            if (row.any { isCaret(it) }) {
                if (first < 0) first = y
                last = y
            } else if (first >= 0) {
                break
            }
        }
        return if (first < 0) null else intArrayOf(first, last)
    }

    private companion object {
        const val COMPONENT = "clip-component"
        const val REFS = "clip-refs"
        const val SAMPLE = "Égjpqy 中文"
        const val SUBTITLE = "pi-android · Égjpqy 中文"
        const val CHIP = "Égjpqy 中文 model"
        const val EXT_CHIP = "Égjpqy ext"
        const val LONG_TITLE = "Égjpqy Session archiving and a very long title that keeps going well past the edge"
        val INK_TEXT = Color(0xFFFF00FF)
        val INK_MUTED = Color(0xFF00FFFF)
        val INK_CARET = Color(0xFF00C800)

        fun channels(p: Int): Triple<Int, Int, Int> = Triple((p shr 16) and 255, (p shr 8) and 255, p and 255)

        fun isInk(p: Int, ink: Ink): Boolean {
            val (r, g, b) = channels(p)
            return when (ink) {
                Ink.Text -> r >= 150 && b >= 150 && g <= min(r, b) - 70
                Ink.Muted -> g >= 150 && b >= 150 && r <= min(g, b) - 70
            }
        }

        fun isCaret(p: Int): Boolean {
            val (r, g, b) = channels(p)
            return g >= 120 && r <= g - 70 && b <= g - 70
        }
    }
}
