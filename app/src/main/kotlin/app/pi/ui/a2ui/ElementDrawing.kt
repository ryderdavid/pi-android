package app.pi.ui.a2ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.pi.protocol.a2ui.A2uiElements
import app.pi.protocol.a2ui.A2uiFenceSource
import app.pi.protocol.a2ui.A2uiSessionFold
import app.pi.ui.theme.LocalPiTypographyProfile
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Pictures of a card that the assistant wants to see before he shows it (openspec assistant-made-elements D9): drawn by
 * the parts that will show it, in a view that is never seen, and measured. It can load nothing and send nothing.
 */
@Composable
internal fun ElementDrawing(offer: ((suspend (JsonObject, JsonObject?) -> JsonObject)?) -> Unit) {
    val activity = LocalActivity.current ?: return
    // The owner's theme, fonts and language come along.
    val context = rememberCompositionContext()
    val studio = remember(activity, context) { ElementStudio(activity.findViewById(android.R.id.content), context) }
    DisposableEffect(studio) { offer(studio::draw); onDispose { offer(null); studio.close() } }
}

/**
 * Another state of a card than the one it opens in (openspec draw-cards-without-the-phone D3): which tab is in front,
 * the last if it has fewer, and every Fold open. Read once by a part as it is first drawn; null everywhere but in a drawing.
 */
internal data class DrawnState(val tab: Int, val folds: Boolean)
internal val LocalOfflinePicture = staticCompositionLocalOf { false }
internal val LocalDrawnState = staticCompositionLocalOf<DrawnState?> { null }

/** [other]: the brightness that the owner does not use now. */
internal enum class Look(val wire: String, val width: Int, val text: Float = 1f, val other: Boolean = false) { Narrow("narrow", 384), Other("other", 384, other = true), Large("large", 384, text = 1.6f), Wide("wide", 720) }

internal class ElementStudio(private val content: ViewGroup, private val context: CompositionContext) {
    private val one = Mutex()
    private var stage: Stage? = null

    fun close() { stage?.let(content::removeView); stage = null }

    /** [asked]: the request, which may name a `state` and the `looks` that are wanted. One that names neither is drawn as it opens, in all looks. */
    suspend fun draw(surface: JsonObject, asked: JsonObject? = null): JsonObject = one.withLock {
        render(surface, asked, ::shoot)
    }

    private suspend fun shoot(body: String, look: Look, state: DrawnState?): Pair<JsonObject, List<JsonObject>> {
        val width = (look.width * SCALE).toInt()
        val view = ComposeView(content.context).apply { setParentCompositionContext(this@ElementStudio.context); setContent { Sheet(body, look, state) } }
        val here = Stage(content.context, width).also { it.addView(view); content.addView(it); stage = it }
        try {
            // Text that is long is read in the background first.
            repeat(4) { frame() }; kotlinx.coroutines.delay(SETTLE_MS); repeat(2) { frame() }
            check(view.width > 0 && view.height > 0) { "it has no size" }
            val height = minOf(view.height, (MAX_HEIGHT * SCALE).toInt())
            val bitmap = Bitmap.createBitmap(view.width, height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val faults = faults(view, look)
            val bytes = withContext(Dispatchers.Default) { ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray().also { bitmap.recycle() } }
            return JsonObject(buildMap {
                put("look", JsonPrimitive(look.wire)); put("type", JsonPrimitive("image/jpeg")); put("base64", JsonPrimitive(Base64.encodeToString(bytes, Base64.NO_WRAP)))
                put("width", JsonPrimitive(view.width)); put("height", JsonPrimitive(height)); if (view.height > height) put("cut", JsonPrimitive(true))
            }) to faults
        } finally { view.disposeComposition(); content.removeView(here); stage = null }
    }

    private suspend fun frame() = suspendCancellableCoroutine { done -> Choreographer.getInstance().postFrameCallback { if (done.isActive) done.resume(Unit) } }

    internal companion object {
        const val SCALE = 2f
        /** 48 dp, less what rounding takes. */
        private const val LEAST = 47.5f
        /** From here on, scripts that break anywhere. */
        private const val CJK = 0x2E80
        const val MAX_HEIGHT = 2400
        private const val MAX_FAULTS = 40
        private const val SETTLE_MS = 160L
        private const val LIMIT_MS = 20_000L

        /** Shared validation, state selection and output for Android and the host JVM. */
        suspend fun render(
            surface: JsonObject,
            asked: JsonObject?,
            capture: suspend (String, Look, DrawnState?) -> Pair<JsonObject, List<JsonObject>>,
        ): JsonObject {
            val given = asked?.get("state") as? JsonObject
            val state = given?.let { s -> (s["tab"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 0..9 }?.let { DrawnState(it, (s["folds"] as? JsonPrimitive)?.booleanOrNull == true) } }
            val wanted = (asked?.get("looks") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            val looks = Look.entries.filter { it.wire in wanted }.ifEmpty { Look.entries }
            val body = JsonObject(mapOf("version" to JsonPrimitive("1.0"), "createSurface" to surface)).toString()
            refused(body)?.let { return JsonObject(mapOf("error" to JsonPrimitive("refused"), "message" to JsonPrimitive("The app would not draw it as a card: $it".take(400)))) }
            return withTimeout(LIMIT_MS) {
                val pictures = ArrayList<JsonObject>(); val faults = LinkedHashSet<JsonObject>()
                for (look in looks) capture(body, look, state).let { (picture, wrong) -> pictures += picture; faults += wrong }
                // The state is said back, so that who asked knows it was drawn and not the card as it opens.
                JsonObject(buildMap { put("pictures", JsonArray(pictures)); put("faults", JsonArray(faults.take(MAX_FAULTS))); if (state != null) put("state", JsonObject(mapOf("tab" to JsonPrimitive(state.tab), "folds" to JsonPrimitive(state.folds)))) })
            }
        }

        @Composable
        fun Sheet(body: String, look: Look, state: DrawnState?) {
            val screen = Configuration(LocalConfiguration.current).apply { screenWidthDp = look.width; fontScale = look.text }
            CompositionLocalProvider(LocalDensity provides Density(SCALE, look.text), LocalConfiguration provides screen, LocalDrawnState provides state, LocalOfflinePicture provides true) {
                val sheet = @Composable { Box(Modifier.fillMaxWidth().background(PiTheme.palette.pageBg).padding(PiSpacing.cardPadding)) { A2uiStandaloneFence(body, true, Modifier, interactive = true) } }
                if (look.other) PiTheme(dark = !PiTheme.isDark, typographyProfile = LocalPiTypographyProfile.current, content = sheet) else sheet()
            }
        }

        /** What a person would trip over: words that are cut, places too small to press, and those without a name. */
        fun faults(view: ComposeView, look: Look): List<JsonObject> {
            val owner = (view.getChildAt(0) as? RootForTest)?.semanticsOwner ?: return emptyList()
            val out = ArrayList<JsonObject>()
            fun fault(what: String, where: String) { out += JsonObject(mapOf("look" to JsonPrimitive(look.wire), "what" to JsonPrimitive(what), "where" to JsonPrimitive(where.replace(Regex("\\s+"), " ").trim().take(80)))) }
            fun name(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
            fun walk(n: SemanticsNode, see: (SemanticsNode) -> Unit) { see(n); n.children.forEach { walk(it, see) } }
            walk(owner.rootSemanticsNode) { n ->
                if (SemanticsActions.OnClick !in n.config) return@walk
                // The switch between tabs is the app's own, the same on every card: nothing that a card can mend.
                if (n.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton) return@walk
                if (n.size.width < LEAST * SCALE || n.size.height < LEAST * SCALE) fault("small_target", name(n))
                if (name(n).isBlank()) fault("no_label", "")
            }
            walk(owner.unmergedRootSemanticsNode) { n ->
                val laid = ArrayList<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
                if (laid.any(::cut)) fault("cut_words", name(n))
            }
            return out
        }

        /** Left out at the end, or broken inside a word. `hasVisualOverflow` also counts what rounding takes. */
        private fun cut(t: TextLayoutResult): Boolean {
            val text = t.layoutInput.text.text
            fun letter(i: Int) = text.getOrNull(i)?.let { it.isLetter() && it.code < CJK } == true
            return t.multiParagraph.didExceedMaxLines || (0 until t.lineCount).any { t.isLineEllipsized(it) || it < t.lineCount - 1 && t.getLineEnd(it).let { end -> letter(end - 1) && letter(end) } }
        }

        /** Why [body] would not be drawn as a card of its own, or null. */
        fun refused(body: String): String? {
            val view = A2uiSessionFold().feed(listOf(A2uiFenceSource("drawing#0", body, true))).view
            view.problems.values.flatten().firstOrNull()?.let { return it.describe() }
            return if (view.rootTypes.values.singleOrNull() == A2uiElements.FRAME) null else "its parts were refused"
        }
    }

    /** Takes no room and no touches, is never seen, and lets its child be as tall as it wants. */
    @SuppressLint("ViewConstructor")
    private class Stage(context: Context, private val wide: Int) : ViewGroup(context) {
        init { visibility = View.INVISIBLE; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; descendantFocusability = FOCUS_BLOCK_DESCENDANTS }
        override fun onMeasure(w: Int, h: Int) {
            getChildAt(0)?.measure(MeasureSpec.makeMeasureSpec(wide, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            setMeasuredDimension(0, 0)
        }
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { getChildAt(0)?.let { it.layout(0, 0, it.measuredWidth, it.measuredHeight) } }
    }
}
