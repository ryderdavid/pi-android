package app.pi.studio.board

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import app.pi.i18n.tr
import app.pi.ui.components.ConfigurePiDialogWindow
import app.pi.ui.components.PiDepth
import app.pi.ui.components.PiGlassBody
import app.pi.ui.components.PiGlassGround
import app.pi.ui.components.PiGlassPace
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiScrollRow
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.components.piGlass
import app.pi.ui.components.piGlassGround
import app.pi.ui.components.piSurface
import app.pi.ui.components.rememberPiGlassGround
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.ProvidePiUiScale
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.MousePointer2
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What a comment is about: a part of a screen, or the whole screen when [element] is null. */
internal data class BoardTarget(val screen: BoardScreen, val element: BoardElement?)

/** Everything the open board remembers. It outlives folding: the activity handles that without a restart. */
@Stable
internal class BoardViewerState(val files: BoardFiles, private val drafts: BoardDrafts) {
    var board by mutableStateOf<DesignBoard?>(null)
        private set
    /** The newest revision on the Mac, which may be ahead of the one shown. */
    var latest by mutableIntStateOf(0)
    /** False once the owner opens an older revision: then nothing moves them off it. */
    var following by mutableStateOf(true)
    /** Where the shown screens sit, for whoever needs the one being looked at. */
    var frames: Map<String, Rect> = emptyMap()
    var problem by mutableStateOf<BoardProblem?>(null)
    var direction by mutableStateOf("")
    /** Screen id filling the view, or null for the whole board. Kept across directions, so they compare in place. */
    var focus by mutableStateOf<String?>(null)
    var commenting by mutableStateOf(false)
    var target by mutableStateOf<BoardTarget?>(null)
    var draft by mutableStateOf("")
    var changingText by mutableStateOf(false)
    /** Index in [notes] of the note being edited, or null for a new one. */
    var editing by mutableStateOf<Int?>(null)
    var live by mutableStateOf<BoardScreen?>(null)
    var listOpen by mutableStateOf(false)
    var revisionsOpen by mutableStateOf(false)
    var notes by mutableStateOf<List<BoardNote>>(emptyList())
        private set
    var camera by mutableStateOf(BoardCamera(1f, Offset.Zero))
    val elements = mutableStateMapOf<String, List<BoardElement>>()

    fun show(next: DesignBoard) {
        if (board?.revision != next.revision) {
            elements.clear()
            closeTarget()
            notes = drafts.load(next.revision)
        }
        board = next
        if (next.directions.none { it.id == direction }) direction = next.directions.first().id
        if (next.screens.none { it.id == focus }) focus = null
        live = live?.let { l -> next.screens.firstOrNull { it.key == l.key } }
    }

    fun keep(next: List<BoardNote>) {
        notes = next
        board?.let { drafts.save(it.revision, next) }
    }

    fun select(next: BoardTarget) {
        target = next; draft = ""; changingText = false; editing = null
    }

    fun edit(index: Int) {
        val note = notes.getOrNull(index) ?: return
        val screen = board?.screens?.firstOrNull { it.direction == note.direction && it.id == note.screen } ?: return
        direction = note.direction
        // A part whose map has not loaded still gets its own name back.
        val part = note.target?.let { id -> elements[screen.key]?.firstOrNull { it.id == id } ?: BoardElement(id, note.label, note.before, 0f, 0f, 0f, 0f) }
        target = BoardTarget(screen, part); draft = note.value; changingText = note.kind == BoardNote.Kind.Text
        editing = index; listOpen = false; focus = screen.id
    }

    fun commit() {
        val at = target ?: return
        val text = draft.trim().take(BoardFeedback.MAX_TEXT)
        if (text.isEmpty()) return
        val note = BoardNote(
            kind = if (changingText) BoardNote.Kind.Text else BoardNote.Kind.Comment, direction = at.screen.direction, screen = at.screen.id,
            target = at.element?.id, label = at.element?.label ?: at.screen.title, value = text, before = if (changingText) at.element?.text else null,
        )
        val index = editing
        keep(if (index != null && index in notes.indices) notes.toMutableList().also { it[index] = note } else BoardFeedback.add(notes, note))
        closeTarget()
    }

    fun closeTarget() { target = null; draft = ""; changingText = false; editing = null }

    /** One step back. False when there is nothing left to close. */
    fun back(): Boolean {
        when {
            live != null -> live = null
            target != null -> closeTarget()
            revisionsOpen -> revisionsOpen = false
            listOpen -> listOpen = false
            focus != null -> focus = null
            commenting -> commenting = false
            else -> return false
        }
        return true
    }
}

private const val REFRESH_MS = 6_000L
private const val WIDE_DP = 600
internal const val BOARD_TAG = "design-board"
private val PanelWidth = 280.dp
private val TopCapsule = 50.dp

@Composable
internal fun BoardViewer(path: String, canSend: Boolean, onSend: (String) -> Unit, onClose: () -> Unit) {
    val live = rememberBoardFiles(path)
    // Keep what is open when the connection drops; a reconnect brings new files for the same board.
    var files by remember(path) { mutableStateOf(live) }
    LaunchedEffect(live) { if (live != null) files = live }
    val source = files
    if (source == null) { LaunchedEffect(Unit) { onClose() }; return }
    val context = LocalContext.current
    val state = remember(source.key) { BoardViewerState(source, BoardDrafts(context, source.key)) }
    BoardViewerDialog(state, source, canSend, onSend, onClose)
}

@Composable
internal fun BoardViewerDialog(state: BoardViewerState, files: BoardFiles, canSend: Boolean, onSend: (String) -> Unit, onClose: () -> Unit) {
    Dialog(
        onDismissRequest = { if (!state.back()) onClose() },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        ProvidePiUiScale {
            ConfigurePiDialogWindow(isDark = PiTheme.isDark)
            BoardScene(state, files, canSend, onSend, onClose)
        }
    }
}

@Composable
internal fun BoardScene(state: BoardViewerState, files: BoardFiles, canSend: Boolean, onSend: (String) -> Unit, onClose: () -> Unit) {
    val palette = PiTheme.palette
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(files, attempt) {
        state.problem = null
        while (true) {
            try {
                val next = files.board()
                val seen = state.board
                state.latest = next.revision
                // Follow new revisions only while nothing would be lost by moving on.
                if (seen == null || seen.revision == next.revision || (state.following && state.notes.isEmpty() && state.target == null && state.live == null)) state.show(next)
            } catch (e: BoardException) { if (state.board == null) { state.problem = e.problem; return@LaunchedEffect } }
            delay(REFRESH_MS)
        }
    }
    // The canvas has a ground of its own; this one is for the bar over a plain page.
    val glass = rememberPiGlassGround()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().piGlassGround(glass).background(palette.pageBg))
        val board = state.board
        val live = state.live
        when {
            board == null -> {
                Column(Modifier.align(Alignment.Center).padding(PiSpacing.cardPadding), horizontalAlignment = Alignment.CenterHorizontally) {
                    val problem = state.problem
                    if (problem == null) PiSpinner() else {
                        Text(boardProblemText(problem), style = PiType.body, color = palette.muted)
                        PiTextAction(tr("重试", "Retry"), { attempt++ })
                    }
                }
                TopBar(glass, null, null, PiIcons.Close, tr("关闭", "Close"), onClose)
            }
            live != null -> Column(Modifier.fillMaxSize()) {
                TopBar(glass, tr("${live.title}，可操作", "${live.title}, live"), "${board.directionName(live.direction)}, ${live.width} × ${live.height}", PiIcons.ArrowBack, tr("返回设计板", "Back to board"), { state.live = null })
                BoardLive(files, board, live, Modifier.weight(1f).fillMaxWidth()) { added ->
                    state.keep(added.fold(state.notes, BoardFeedback::add))
                    state.live = null
                }
            }
            else -> Board(state, files, board, canSend, onSend, onClose)
        }
    }
}

@Composable
private fun Board(state: BoardViewerState, files: BoardFiles, board: DesignBoard, canSend: Boolean, onSend: (String) -> Unit, onClose: () -> Unit) {
    val palette = PiTheme.palette
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_DP
    val screens = remember(board, state.direction) { board.screensOf(state.direction) }
    // The feedback panel appears with the first reason for it, so an unfolded board is all board until then.
    val panel = wide && (state.commenting || state.target != null || state.notes.isNotEmpty())
    var view by remember { mutableStateOf(IntSize.Zero) }
    var dock by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableIntStateOf(0) }
    val insets = WindowInsets.safeDrawing
    val direction = LocalLayoutDirection.current
    val open = with(density) {
        val side = 14.dp.toPx()
        Rect(
            insets.getLeft(this, direction) + side,
            insets.getTop(this) + (8.dp + TopCapsule + 34.dp).toPx(),
            view.width - insets.getRight(this, direction) - side,
            (view.height - dock - 14.dp.toPx()).coerceAtLeast(1f),
        )
    }
    val clear = if (panel) open.copy(right = open.right - with(density) { (PanelWidth + 12.dp).toPx() }) else open
    // Arranged for the view without the panel, so opening it moves the camera and never the screens.
    val layout = remember(screens, view, dock > 0) {
        if (view == IntSize.Zero || open.width <= 0f || open.height <= 0f) null else boardLayout(screens, open.size)
    }
    state.frames = layout?.frames.orEmpty()
    val maxScale = density.density * 2.5f
    val mover = remember(state) { CameraMover(state, scope) }

    // Fit when the view changes shape; glide when the owner chooses a screen or the whole board.
    var fitted by remember(state) { mutableStateOf<Any?>(null) }
    LaunchedEffect(layout?.size, view, panel, state.focus, dock > 0) {
        val l = layout ?: return@LaunchedEffect
        val rect = state.focus?.let { id -> l.frames.entries.firstOrNull { it.key.endsWith("/$id") }?.value } ?: Rect(Offset.Zero, l.size)
        val shape = listOf(view, l.size, dock > 0)
        val goal = BoardCamera.fit(rect, clear, maxScale)
        if (state.target != null && fitted == shape) return@LaunchedEffect // the comment has the camera
        if (fitted == shape) mover.glide(goal) else mover.jump(goal)
        fitted = shape
    }
    // Go to the chosen part, clear of the comment sheet and the keyboard, and come back afterwards.
    val target = state.target
    val ime = insets.getBottom(density)
    var home by remember(state) { mutableStateOf<BoardCamera?>(null) }
    LaunchedEffect(target, sheet, ime, view) {
        if (target == null) { home?.let(mover::glide); home = null; return@LaunchedEffect }
        val frame = layout?.frames?.get(target.screen.key) ?: return@LaunchedEffect
        if (sheet == 0) return@LaunchedEffect
        val from = mover.goal
        if (home == null) home = from
        val seen = Rect(clear.left, clear.top, clear.right, (if (wide) minOf(clear.bottom, view.height - ime - 16f * density.density) else view.height - sheet - 16f * density.density).coerceAtLeast(clear.top + 1f))
        val part = target.element?.takeIf { it.w > 0f }?.let { Rect(Offset(frame.left + it.x, frame.top + it.y), Size(it.w, it.h)) }
        if (part == null) { mover.glide(BoardCamera.fit(frame, seen, maxScale)); return@LaunchedEffect }
        // Close enough to read, never further out than the owner already was.
        val scale = maxOf(from.scale, minOf(seen.width / frame.width, density.density))
        val x = if (frame.width * scale <= seen.width) seen.center.x - frame.center.x * scale
            else (seen.center.x - part.center.x * scale).coerceIn(minOf(seen.right - frame.right * scale, seen.left - frame.left * scale), maxOf(seen.right - frame.right * scale, seen.left - frame.left * scale))
        mover.glide(BoardCamera(scale, Offset(x, seen.center.y - part.center.y * scale)))
    }

    val glass = rememberPiGlassGround()
    val movedAt = remember { longArrayOf(0) }
    LaunchedEffect(state) { snapshotFlow { state.camera }.collect { movedAt[0] = SystemClock.uptimeMillis() } }
    PiGlassPace.Watch((LocalView.current.parent as? DialogWindowProvider)?.window) { SystemClock.uptimeMillis() - movedAt[0] < 60 }

    val dot = MaterialTheme.colorScheme.outlineVariant
    val current by rememberUpdatedState(layout)
    val range = run {
        val whole = layout?.let { BoardCamera.fit(Rect(Offset.Zero, it.size), clear, maxScale).scale } ?: 0.1f
        (whole * 0.6f)..maxOf(maxScale, whole * 1.5f)
    }
    val limits by rememberUpdatedState(Pair(range, clear))

    fun elementsFor(s: BoardScreen) { if (s.key !in state.elements) scope.launch { runCatching { files.elements(s) }.onSuccess { state.elements[s.key] = it } } }
    LaunchedEffect(state.commenting, screens) { if (state.commenting) screens.forEach(::elementsFor) }

    fun tapped(at: Offset) {
        val l = current ?: return
        val p = state.camera.toBoard(at)
        val hit = screens.firstOrNull { l.frames[it.key]?.contains(p) == true }
        when {
            state.commenting && hit != null -> {
                val f = l.frames.getValue(hit.key)
                val part = elementAt(state.elements[hit.key].orEmpty(), hit, p.x - f.left, p.y - f.top, slop = 14f * density.density / state.camera.scale)
                state.select(BoardTarget(hit, part))
            }
            hit != null && state.focus != hit.id -> state.focus = hit.id
            state.focus != null -> state.focus = null
            else -> mover.glide(BoardCamera.fit(Rect(Offset.Zero, l.size), limits.second, maxScale))
        }
    }

    Box(
        Modifier.fillMaxSize().testTag(BOARD_TAG).onSizeChanged { view = it }
            .pointerInput(state) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val velocity = VelocityTracker()
                    var past = false
                    var travel = Offset.Zero
                    var pinch = 1f
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) return@awaitEachGesture
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        if (!past) {
                            travel += pan; pinch *= zoom
                            val spread = kotlin.math.abs(1 - pinch) * event.calculateCentroid(useCurrent = false).let { c -> event.changes.maxOf { (it.previousPosition - c).getDistance() } }
                            past = travel.getDistance() > viewConfiguration.touchSlop || spread > viewConfiguration.touchSlop
                            if (past) mover.stop()
                        }
                        if (past) {
                            val board = current?.size
                            if (board != null && (pan != Offset.Zero || zoom != 1f)) state.camera = state.camera
                                .transformed(event.calculateCentroid(useCurrent = false), pan, zoom, limits.first)
                                .kept(board, limits.second, 90.dp.toPx())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        if (event.changes.count { it.pressed } == 1) event.changes.first { it.pressed }.let { velocity.addPosition(it.uptimeMillis, it.position) } else velocity.resetTracking()
                    } while (event.changes.any { it.pressed })
                    if (past) current?.size?.let { board -> velocity.calculateVelocity().let { v -> mover.fling(Offset(v.x, v.y)) { it.kept(board, limits.second, 90.dp.toPx()) } } }
                }
            }
            .pointerInput(state, screens) { detectTapGestures(onTap = ::tapped) },
    ) {
        Box(
            Modifier.fillMaxSize().piGlassGround(glass).background(palette.pageBg)
                .drawBehind {
                    val gap = 22.dp.toPx()
                    val r = 1.dp.toPx()
                    val start = Offset(state.camera.offset.x.mod(gap), state.camera.offset.y.mod(gap))
                    var y = start.y
                    while (y < size.height) { var x = start.x; while (x < size.width) { drawCircle(dot, r, Offset(x, y)); x += gap }; y += gap }
                },
        ) {
            layout?.let { l ->
                screens.forEach { s ->
                    val rect = l.frames[s.key] ?: return@forEach
                    Frame(state, files, board, s, rect, view, onOpen = { state.focus = if (state.focus == s.id) null else s.id })
                }
            }
        }
        TopBar(glass, board.title, listOfNotNull(state.focus?.let { id -> screens.firstOrNull { it.id == id }?.title }, fidelityLabel(board)).joinToString(" · "), PiIcons.Close, tr("关闭", "Close"), onClose, endGap = if (panel) PanelWidth + 12.dp else 0.dp) {
            RevisionButton(state, board, glass)
        }
        if (target == null || wide) Dock(state, board, glass, screens, view, wide, canSend, Modifier.align(Alignment.BottomCenter).padding(end = if (panel) PanelWidth + 12.dp else 0.dp).onSizeChanged { dock = it.height })
        if (panel) {
            Column(
                Modifier.align(Alignment.CenterEnd).safeDrawingPadding().padding(top = 8.dp, end = 12.dp, bottom = 8.dp).width(PanelWidth).fillMaxHeight()
                    .piGlass(glass, RoundedCornerShape(PiSpacing.composerRadius), PiGlassBody.Panel)
                    .padding(16.dp),
            ) {
                if (target != null) TargetEditor(state, target, Modifier.onSizeChanged { sheet = it.height }) else Notes(state, board, canSend, onSend, onClose)
            }
        } else if (!wide) when {
            target != null -> Sheet({ sheet = it }, onDismiss = null) { TargetEditor(state, target) }
            state.listOpen -> Sheet({}, onDismiss = { state.listOpen = false }) { Notes(state, board, canSend, onSend, onClose) }
        }
        if (state.revisionsOpen) Sheet({}, onDismiss = { state.revisionsOpen = false }) { Revisions(state, files, board) }
    }
}

/** Moves the camera for everything but a finger on the glass. */
private class CameraMover(private val state: BoardViewerState, private val scope: CoroutineScope) {
    private var job: Job? = null
    /** Where the camera is going, or is. */
    var goal: BoardCamera = state.camera
        private set
        get() = if (job?.isActive == true) field else state.camera
    private val animated get() = ValueAnimator.areAnimatorsEnabled()

    fun stop() { job?.cancel(); job = null }
    fun jump(to: BoardCamera) { stop(); state.camera = to }

    fun glide(to: BoardCamera, spec: AnimationSpec<Float> = PiMotion.tweenStandard()) {
        if (!animated) return jump(to)
        stop()
        goal = to
        val from = state.camera
        job = scope.launch {
            animate(0f, 1f, animationSpec = spec) { t, _ ->
                state.camera = BoardCamera(lerp(from.scale, to.scale, t), Offset(lerp(from.offset.x, to.offset.x, t), lerp(from.offset.y, to.offset.y, t)))
            }
        }
    }

    fun fling(velocity: Offset, keep: (BoardCamera) -> BoardCamera) {
        val speed = velocity.getDistance()
        if (!animated || speed < 200f) return
        stop()
        val way = velocity / speed
        job = scope.launch {
            var last = 0f
            AnimationState(0f, speed).animateDecay(exponentialDecay(frictionMultiplier = 1.6f)) {
                val step = way * (value - last)
                last = value
                state.camera = keep(state.camera.copy(offset = state.camera.offset + step))
            }
        }
    }
}

private fun frameRadius(s: BoardScreen) = when (s.device) { "watch" -> s.width / 2f; "desktop", "custom" -> 10f; "tablet" -> 24f; else -> 34f }

/** One screen on the board. Position and size are read while laying out, so moving the camera never recomposes. */
@Composable
private fun BoxScope.Frame(state: BoardViewerState, files: BoardFiles, board: DesignBoard, s: BoardScreen, rect: Rect, view: IntSize, onOpen: () -> Unit) {
    val palette = PiTheme.palette
    val density = LocalDensity.current
    val preview by produceState<Bitmap?>(null, files, s.preview) { value = s.preview?.let { files.image(it) } }
    // The full image is worth fetching once the preview is stretched and the screen is in view.
    val sharpWanted by remember(rect, view, s) { derivedStateOf { val r = state.camera.toView(rect); state.camera.scale > 1.1f && r.overlaps(Rect(Offset.Zero, view.toSize())) } }
    val sharp by produceState<Bitmap?>(null, files, s.image, sharpWanted) { value = if (sharpWanted) s.image?.let { files.image(it) } else null }
    val corner = with(density) { RoundedCornerShape(frameRadius(s).coerceAtMost(40f).dp) }
    val parts = state.elements[s.key].orEmpty()
    val label = "${s.title}, ${board.directionName(s.direction)}"
    Box(
        Modifier.align(Alignment.TopStart).onBoard(state) { rect }
            .semantics {
                contentDescription = label
                onClick(tr("放大", "Zoom")) { onOpen(); true }
                if (state.commenting) customActions = listOf(CustomAccessibilityAction(tr("评论整个画面", "Comment on the whole screen")) { state.select(BoardTarget(s, null)); true }) +
                    parts.take(30).map { e -> CustomAccessibilityAction(tr("评论 ${e.label}", "Comment on ${e.label}")) { state.select(BoardTarget(s, e)); true } }
            },
    ) {
        val shape = if (s.device == "watch") CircleShape else corner
        Box(Modifier.fillMaxSize().scaledShape(state, shape, s).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            val image = sharp ?: preview
            when {
                image != null -> Image(image.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Medium)
                s.error != null -> Text(tr("没有画出来：${s.error}", "Not drawn: ${s.error}"), Modifier.padding(8.dp), style = PiType.caption, color = palette.error)
                else -> PiSpinner()
            }
        }
    }
    Text(
        s.title, style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.TopStart).layout { measurable, _ ->
            val r = state.camera.toView(rect)
            val p = measurable.measure(Constraints(maxWidth = r.width.roundToInt().coerceAtLeast(48.dp.roundToPx())))
            layout(0, 0) { p.place(r.left.roundToInt(), (r.top - p.height - 5.dp.toPx()).roundToInt()) }
        },
    )
    val chosen = state.target?.takeIf { it.screen.key == s.key }
    if (chosen != null && (chosen.element == null || chosen.element.w > 0f)) {
        val part = chosen.element?.let { Rect(Offset(rect.left + it.x, rect.top + it.y), Size(it.w, it.h)) } ?: rect
        Box(Modifier.align(Alignment.TopStart).onBoard(state) { part.inflate(4f) }.drawBehind {
            // A light edge on both sides of the line keeps it visible on any design.
            val r = CornerRadius(7.dp.toPx())
            drawRoundRect(palette.cardBg, cornerRadius = r, style = Stroke(5.5.dp.toPx()))
            drawRoundRect(palette.accent, cornerRadius = r, style = Stroke(2.5.dp.toPx()))
        })
    }
    state.notes.forEachIndexed { i, note ->
        if (note.direction != s.direction || note.screen != s.id) return@forEachIndexed
        val part = parts.firstOrNull { it.id == note.target }
        val at = if (part != null) Offset(rect.left + part.x + part.w, rect.top + part.y) else Offset(rect.right, rect.top)
        Pin(i + 1, Modifier.align(Alignment.TopStart).layout { measurable, _ ->
            val p = measurable.measure(Constraints())
            val v = at * state.camera.scale + state.camera.offset
            layout(0, 0) { p.place((v.x - p.width / 2f).roundToInt(), (v.y - p.height / 2f).roundToInt()) }
        })
    }
}

/** Places content over [board] units of the canvas. It reports no size, so the parent never re-centres it. */
private fun Modifier.onBoard(state: BoardViewerState, board: () -> Rect): Modifier = layout { measurable, _ ->
    val r = state.camera.toView(board())
    val p = measurable.measure(Constraints.fixed(r.width.roundToInt().coerceIn(1, 32_000), r.height.roundToInt().coerceIn(1, 32_000)))
    layout(0, 0) { p.place(r.left.roundToInt(), r.top.roundToInt()) }
}

/** Corners belong to the device, so they shrink with it. */
private fun Modifier.scaledShape(state: BoardViewerState, shape: RoundedCornerShape, s: BoardScreen): Modifier = this.then(
    Modifier.clip(object : androidx.compose.ui.graphics.Shape {
        override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
            if (s.device == "watch") shape.createOutline(size, layoutDirection, density)
            else RoundedCornerShape(frameRadius(s) * (size.width / s.width)).createOutline(size, layoutDirection, density)
    }),
)

@Composable
private fun Pin(n: Int, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    Box(modifier.background(palette.cardBg, CircleShape).padding(2.dp).sizeIn(minWidth = 24.dp, minHeight = 24.dp).background(palette.accent, CircleShape), contentAlignment = Alignment.Center) {
        Text("$n", style = PiType.chipLabel, color = onAccent())
    }
}

@Composable
private fun onAccent(): Color = if (PiTheme.isDark) PiTheme.palette.pageBg else Color.White

@Composable
private fun Modifier.capsule(glass: PiGlassGround): Modifier = piGlass(glass, CircleShape, PiGlassBody.Text)

@Composable
private fun TopBar(glass: PiGlassGround, title: String?, subtitle: String?, icon: ImageVector, action: String, onAction: () -> Unit, endGap: androidx.compose.ui.unit.Dp = 0.dp, trailing: (@Composable () -> Unit)? = null) {
    val palette = PiTheme.palette
    Row(
        Modifier.fillMaxWidth().padding(end = endGap).safeDrawingPaddingTop().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.blockGap),
    ) {
        Row(Modifier.weight(1f, fill = title != null).capsule(glass).heightIn(min = TopCapsule).padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            PiIconSquareButton(icon, action, onAction, size = 48.dp)
            Column(Modifier.weight(1f, fill = false)) {
                title?.let { Text(it, Modifier.semantics { heading() }, style = PiType.rowTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                subtitle?.let { Text(it, style = PiType.caption, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun Modifier.safeDrawingPaddingTop(): Modifier = with(LocalDensity.current) {
    val insets = WindowInsets.safeDrawing
    val dir = LocalLayoutDirection.current
    padding(start = insets.getLeft(this, dir).toDp(), top = insets.getTop(this).toDp(), end = insets.getRight(this, dir).toDp())
}

@Composable
private fun RevisionButton(state: BoardViewerState, board: DesignBoard, glass: PiGlassGround) {
    val palette = PiTheme.palette
    val behind = board.revision < state.latest
    val label = if (behind) tr("第 ${board.revision} 版，有更新", "Revision ${board.revision}, newer available") else tr("第 ${board.revision} 版", "Revision ${board.revision}")
    Row(
        Modifier.capsule(glass).clip(CircleShape).clickable(role = Role.Button) { state.revisionsOpen = true }
            .heightIn(min = TopCapsule).padding(horizontal = 14.dp).semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PiIcon(PiIcons.History, size = PiIconSize.Inline, tint = if (behind) palette.accent else palette.text)
        Text("${board.revision}", style = PiType.chipLabel, color = if (behind) palette.accent else palette.text)
    }
}

@Composable
private fun Dock(state: BoardViewerState, board: DesignBoard, glass: PiGlassGround, screens: List<BoardScreen>, view: IntSize, wide: Boolean, canSend: Boolean, modifier: Modifier) {
    Column(
        modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp).widthIn(max = 460.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap),
    ) {
        if (board.directions.size > 1) PiScrollRow(board.directions.size, board.directions.indexOfFirst { it.id == state.direction }, Modifier.capsule(glass).clip(CircleShape), inset = 3.dp) { i ->
            val d = board.directions[i]
            DockButton(d.name, null, state.direction == d.id) { state.closeTarget(); state.direction = d.id }
        }
        Row(Modifier.then(if (wide) Modifier else Modifier.fillMaxWidth()).capsule(glass).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            DockButton(tr("评论", "Comment"), Lucide.MessageSquare, state.commenting) { state.commenting = !state.commenting; if (!state.commenting) state.closeTarget() }
            DockButton(tr("试用", "Try it"), Lucide.MousePointer2, false, enabled = screens.any { it.page != null }) {
                // The screen being looked at: the one zoomed to, else the one nearest the middle of the view.
                val usable = screens.filter { it.page != null }
                state.closeTarget()
                state.live = usable.firstOrNull { it.id == state.focus } ?: nearest(state, usable, view)
            }
            if (!wide) {
                Spacer(Modifier.weight(1f))
                val n = state.notes.size
                DockButton(if (n == 0) tr("反馈", "Feedback") else tr("反馈 $n", "Feedback $n"), null, false, enabled = n > 0, filled = n > 0) { state.listOpen = true }
            }
        }
    }
}

private fun nearest(state: BoardViewerState, usable: List<BoardScreen>, view: IntSize): BoardScreen? {
    val middle = state.camera.toBoard(Offset(view.width / 2f, view.height / 2f))
    return usable.minByOrNull { s -> state.frames[s.key]?.let { (it.center - middle).getDistanceSquared() } ?: Float.MAX_VALUE }
}

@Composable
private fun DockButton(label: String, icon: ImageVector?, on: Boolean, enabled: Boolean = true, filled: Boolean = false, onClick: () -> Unit) {
    val palette = PiTheme.palette
    val ink = when { filled -> onAccent(); on -> palette.accent; enabled -> palette.text; else -> palette.muted }
    Row(
        Modifier.clip(RoundedCornerShape(24.dp)).then(when { filled -> Modifier.background(palette.accent); on -> Modifier.background(palette.selectedBg); else -> Modifier })
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { selected = on }
            .heightIn(min = 48.dp).padding(horizontal = if (icon == null) 18.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        icon?.let { PiIcon(it, size = PiIconSize.Inline, tint = ink) }
        Text(label, style = PiType.chipLabel, color = ink, maxLines = 1)
    }
}

/** A bottom sheet inside the viewer, so the board stays visible and in place behind it. */
@Composable
private fun BoxScope.Sheet(onHeight: (Int) -> Unit, onDismiss: (() -> Unit)?, content: @Composable () -> Unit) {
    if (onDismiss != null) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (PiTheme.isDark) 0.5f else 0.28f))
        .pointerInput(onDismiss) { detectTapGestures { onDismiss() } })
    Column(
        Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().onSizeChanged { onHeight(it.height) }
            .piSurface(depth = PiDepth.Floating, shape = PiShapes.sheet, containerColor = PiTheme.palette.cardBg)
            .pointerInput(Unit) { detectTapGestures { } }
            .imePadding().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = PiSpacing.cardPadding),
    ) { content() }
}

@Composable
private fun TargetEditor(state: BoardViewerState, target: BoardTarget, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val part = target.element
    // The buttons are measured before the field, so a tall keyboard shortens the field and never hides them.
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PiSpacing.blockGap)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(part?.label ?: target.screen.title, style = PiType.sectionTitle, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (part == null) tr("整个画面", "The whole screen") else tr("在“${target.screen.title}”上", "On ${target.screen.title}"), style = PiType.caption, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (part?.text != null && state.editing == null) PiTextAction(
                if (state.changingText) tr("改为评论", "Comment instead") else tr("改文字", "Change text"),
                { state.changingText = !state.changingText; state.draft = if (state.changingText) part.text else "" },
            )
        }
        PiTextField(
            state.draft, { state.draft = it.take(BoardFeedback.MAX_TEXT) }, Modifier.fillMaxWidth().weight(1f, fill = false), singleLine = false, maxLines = 5, minHeight = 48.dp,
            placeholder = if (state.changingText) tr("新的文字", "New text") else tr("想改什么？", "What should change?"),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            PiTextAction(tr("取消", "Cancel"), { state.closeTarget() }, tone = palette.muted)
            PiPrimaryButton(if (state.editing != null) tr("保存", "Save") else tr("添加", "Add"), { state.commit() }, enabled = state.draft.isNotBlank() && !(state.changingText && state.draft.trim() == part?.text), glossy = true)
        }
    }
}

@Composable
private fun Notes(state: BoardViewerState, board: DesignBoard, canSend: Boolean, onSend: (String) -> Unit, onClose: () -> Unit) {
    val palette = PiTheme.palette
    val notes = state.notes
    Column {
        Text(tr("反馈", "Feedback"), Modifier.semantics { heading() }, style = PiType.sectionTitle, color = palette.text)
        Text(
            when {
                notes.isEmpty() -> tr("点“评论”，再点画面上的任意部分。", "Tap Comment, then any part of a screen.")
                !canSend -> tr("连接后才能发送，内容已保留", "Kept here until you're connected")
                else -> tr("点发送后 Pi 才会看到", "Pi sees this when you send it")
            },
            Modifier.padding(bottom = PiSpacing.cardPadding), style = PiType.caption, color = palette.muted,
        )
        LazyColumn(Modifier.weight(1f, fill = false)) {
            itemsIndexed(notes) { i, note ->
                Row(
                    Modifier.fillMaxWidth().clip(PiShapes.cardInner).clickable(enabled = note.screen != null, role = Role.Button) { state.edit(i) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Pin(i + 1)
                    Column(Modifier.weight(1f)) {
                        Text(if (note.kind == BoardNote.Kind.Tweak) tr("${note.before} 改为 ${note.value}", "${note.before} to ${note.value}") else note.value, style = PiType.body, color = palette.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        val where = note.screen?.let { id -> board.screens.firstOrNull { it.id == id && it.direction == note.direction }?.title }
                        Text(listOfNotNull(note.label.takeIf { it != where && it.isNotBlank() }, where, board.directionName(note.direction).takeIf { board.directions.size > 1 }).joinToString(", "),
                            style = PiType.caption, color = palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    PiIconSquareButton(PiIcons.Close, tr("删除第 ${i + 1} 条", "Delete note ${i + 1}"), { state.keep(notes.filterIndexed { k, _ -> k != i }); if (notes.size == 1) state.listOpen = false }, size = 48.dp)
                }
            }
        }
        if (notes.isNotEmpty()) PiPrimaryButton(
            if (notes.size == 1) tr("发送 1 条", "Send 1 note") else tr("发送 ${notes.size} 条", "Send ${notes.size} notes"),
            {
                onSend(BoardFeedback.message(state.files.path, board.revision, notes))
                state.keep(emptyList())
                onClose()
            },
            Modifier.fillMaxWidth().padding(top = PiSpacing.cardPadding), enabled = canSend, glossy = true,
        )
    }
}

@Composable
private fun Revisions(state: BoardViewerState, files: BoardFiles, board: DesignBoard) {
    val palette = PiTheme.palette
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf<Int?>(null) }
    var newest by remember { mutableStateOf(board) }
    LaunchedEffect(Unit) { runCatching { files.board() }.onSuccess { newest = it } }
    Column {
        Text(tr("版本", "Revisions"), Modifier.semantics { heading() }.padding(bottom = PiSpacing.blockGap), style = PiType.sectionTitle, color = palette.text)
        failed?.let { Text(tr("电脑上已没有第 $it 版的画面", "Revision $it is no longer drawn on your computer"), style = PiType.caption, color = palette.error) }
        LazyColumn(Modifier.heightIn(max = 340.dp)) {
            itemsIndexed(newest.revisions.asReversed()) { _, n ->
                val on = n == board.revision
                Row(
                    Modifier.fillMaxWidth().clip(PiShapes.cardInner).then(if (on) Modifier.background(palette.selectedBg) else Modifier)
                        .clickable(role = Role.Button) {
                            scope.launch {
                                try {
                                    state.show(if (n == newest.revision) newest else files.board(n))
                                    state.following = n == newest.revision
                                    state.revisionsOpen = false
                                } catch (e: BoardException) { failed = n }
                            }
                        }.semantics { selected = on }.heightIn(min = 52.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("第 $n 版", "Revision $n"), Modifier.weight(1f), style = PiType.rowTitle, color = if (on) palette.accent else palette.text)
                    if (n == newest.revision) Text(tr("最新", "Latest"), style = PiType.caption, color = palette.muted)
                }
            }
        }
    }
}
