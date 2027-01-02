package app.pi.ui.a2ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.i18n.tr
import app.pi.ui.components.ConfigurePiDialogWindow
import app.pi.ui.components.OverlayOpened
import app.pi.ui.components.PiComposerField
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiFoldingComposer
import app.pi.ui.components.PiGlassBody
import app.pi.ui.components.PiGlassButton
import app.pi.ui.components.PiGlassGround
import app.pi.ui.components.PiGlassPace
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.piGlass
import app.pi.ui.components.piGlassGround
import app.pi.ui.components.rememberPiGlassGround
import app.pi.ui.theme.LocalPiTypographyProfile
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.ProvidePiUiScale
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircle
import kotlinx.coroutines.delay

/** The newest thing the agent said. [asks]: it waits for the owner. */
internal data class SpaceSaid(val key: String, val text: String, val asks: Boolean = false)

/** The chat a space belongs to, as its full screen needs it (openspec space-screen-glass D5). Read in composition. */
internal interface A2uiSpaceTalk {
    val name: String
    val ready: Boolean
    val busy: Boolean
    val last: SpaceSaid?
    fun say(text: String)
}

/** What the note over the page says after the owner asked for something. */
internal sealed interface SpaceNote {
    data object Working : SpaceNote
    data class Said(val text: String) : SpaceNote
    /** The answer can only be used in the chat. */
    data object InChat : SpaceNote

    companion object {
        /** [asked]: the newest answer there was when he asked. [began]: work was seen since then. */
        fun of(asked: String, began: Boolean, busy: Boolean, last: SpaceSaid?): SpaceNote? {
            val new = last?.takeIf { it.key != asked }
            if (new?.asks == true) return InChat
            if (busy) return Working
            if (new == null) return if (began) null else Working
            val cards = CARD.findAll(new.text).any { !SPACE.containsMatchIn(it.value) }
            val words = plain(new.text)
            return if (cards || words.isEmpty()) InChat.takeIf { cards } else Said(words)
        }

        private val CARD = Regex("""```[\s\S]*?(```|$)""")
        private val SPACE = Regex(""""component"\s*:\s*"Space"""")
        fun plain(text: String): String = text.replace(CARD, " ").replace(Regex("""\[\[[^\]]*]]"""), " ").replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
            .replace(Regex("""(?m)^\s*(#{1,6}|[-*>])\s+"""), "").replace(Regex("""\*\*|__|`"""), "").replace(Regex("""\s+"""), " ").trim()
    }
}

/** What the box sends: the agent doesn't see what is on the screen. */
internal fun spaceMessage(text: String, title: String, space: String) = text.trim() + "\n\n" + if (A2uiPage.isKey(space)) tr("（关于你回答里的页面）", "(About the page in your answer)") else tr("（关于小应用“$title”，space $space）", "(About the app “$title”, space $space)")

/**
 * The space of [store] on the whole screen, with nothing but a few glass controls over it (openspec space-screen-glass).
 * Drawn at the chat's root: its card may be gone by now.
 */
@Composable
internal fun A2uiSpaceScreen(store: A2uiSessionStore, talkTo: @Composable () -> A2uiSpaceTalk?) {
    val open = store.spaceApps.open ?: return
    val history = open.history
    // A new version takes the place of the one on the screen.
    val app = history?.shown?.html?.let { store.spaceApps.page(it) } ?: store.spaceApps.of(open.space)
    val talk = talkTo()
    val connected by store.connected.collectAsStateWithLifecycle()
    val close = { store.spaceApps.open = null }
    val place = remember(app) { A2uiSpacePlace() }
    DisposableEffect(app) { app.enter(place, Float.MAX_VALUE); onDispose { app.leave(place); app.onMoved = {} } }
    LaunchedEffect(app, connected) { app.refresh() }
    OverlayOpened()
    Dialog(close, DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ProvidePiUiScale {
            val fallback = PiTheme.palette.cardBg
            // ui-check: allow colour: it is the made page's own background, read from the page
            val page = app.ground?.let { Color(0xFF000000.toInt() or it) } ?: fallback
            val dark = page.luminance() < 0.4f
            ConfigurePiDialogWindow(isDark = dark)
            val screen: @Composable () -> Unit = { SpaceScreen(app, store.spaceApps, open, place, page, talk, close) }
            // The controls belong to the page, so they follow its brightness (D2).
            if (dark == PiTheme.isDark) screen() else PiTheme(dark = dark, typographyProfile = LocalPiTypographyProfile.current, content = screen)
        }
    }
}

@Composable
private fun SpaceScreen(app: A2uiSpaceApp, apps: A2uiSpaceApps, open: A2uiSpaceApps.Open, place: A2uiSpacePlace, page: Color, talk: A2uiSpaceTalk?, close: () -> Unit) {
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val glass = rememberPiGlassGround()
    val field = remember { FocusRequester() }
    var writing by remember { mutableStateOf(false) }
    var small by remember { mutableStateOf(false) }
    val compact = (small || app.field != null) && !writing && apps.draft.isBlank()
    val moved = remember { intArrayOf(0) }
    val movedAt = remember { longArrayOf(0) }
    PiGlassPace.Watch((LocalView.current.parent as? DialogWindowProvider)?.window) { SystemClock.uptimeMillis() - movedAt[0] < 60 }
    val turn = with(density) { 28.dp.roundToPx() }
    DisposableEffect(app) {
        app.onMoved = { by ->
            movedAt[0] = SystemClock.uptimeMillis()
            moved[0] = if ((by > 0) == (moved[0] > 0)) moved[0] + by else by
            if ((app.web?.scrollY ?: 0) <= 4) small = false else if (moved[0] > turn) small = true else if (moved[0] < -turn) small = false
        }
        onDispose { app.onMoved = {} }
    }

    // One line of the box; more lines, or its small form, must not move the page.
    var boxHeight by remember(density) { mutableIntStateOf(with(density) { 56.dp.roundToPx() }) }
    // Room for the glass inside the page, in the page's own unit (D3).
    val unit = LocalContext.current.resources.displayMetrics.density
    val top = WindowInsets.statusBars.union(WindowInsets.displayCutout).getTop(density) + with(density) { 60.dp.roundToPx() }
    val keyboard = WindowInsets.ime.getBottom(density)
    val bottom = (if (keyboard > 0) 0 else WindowInsets.navigationBars.getBottom(density)) + boxHeight + with(density) { 20.dp.roundToPx() }
    val inside = !app.fixed
    LaunchedEffect(app, inside, top, bottom) { if (inside) app.room((top / unit).toInt(), (bottom / unit).toInt()) else app.room(0, 0) }

    val sides = WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)
    Box(Modifier.fillMaxSize().background(page).testTag("space-screen")) {
        Box(Modifier.fillMaxSize().piGlassGround(glass).background(page).windowInsetsPadding(WindowInsets.ime).windowInsetsPadding(sides)) {
            val here = app.host === place && app.html != null && !app.broken
            val window = if (inside) Modifier else Modifier.padding(top = with(density) { top.toDp() }, bottom = with(density) { bottom.toDp() })
            if (here) SpacePage(app, inChat = false, Modifier.fillMaxSize().then(window))
            if (!here || !app.ready) SpaceNotYet(app, Modifier.fillMaxSize().background(page)) { PiSpinner(size = 24.dp) }
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).union(sides)).padding(top = PiSpacing.tiny, start = 10.dp, end = 14.dp)) {
            PiGlassButton(glass, PiIcons.ArrowBack, tr("返回对话", "Back to the chat"), close, Modifier.testTag("space-back"))
            SavedLabel(app, glass, Modifier.align(Alignment.TopEnd).heightIn(min = 48.dp))
            val history = open.history
            if (history != null && history.versions.size > 1) GraphicVersionBadge(history, Modifier.align(Alignment.TopEnd).padding(top = PiSpacing.tiny), { app.picture() }, { piGlass(glass, CircleShape, PiGlassBody.Text) }, height = PiSpacing.chatTopBarAction, onCard = false)
        }
        if (talk != null) Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).union(sides))
                .padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap),
            verticalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            var asked by remember(app) { mutableStateOf<String?>(null) }
            var began by remember(app) { mutableStateOf(false) }
            val busy = talk.busy
            LaunchedEffect(asked, busy) {
                if (asked == null) return@LaunchedEffect
                if (busy) began = true else if (began) app.refresh(force = true)
            }
            val note = asked?.let { SpaceNote.of(it, began, busy, talk.last) }
            if (note != null) NoteOverPage(note, talk.name, glass, onChat = close) { asked = null }
            // openspec redraw-with-note D7: for a page it is the next version, and not a message in the chat.
            val history = open.history?.takeIf { it.known }
            var hidden by remember(history?.redraw) { mutableStateOf(false) }
            if (history != null && !hidden) when (history.redraw) {
                Redraw.Busy -> NoteOverPage(SpaceNote.Working, talk.name, glass, onChat = close) { hidden = true }
                Redraw.Failed -> NoteOverPage(SpaceNote.Said(tr("没能重画", "Couldn’t redraw it")), talk.name, glass, onChat = close) { history.settle() }
                else -> {}
            }
            val hint = tr("让${talk.name}改这个", "Ask ${talk.name} to change this")
            // Opened from the button: he wants to write.
            var wanted by remember { mutableIntStateOf(0) }
            LaunchedEffect(wanted) { if (wanted > 0) field.requestFocus() }
            PiFoldingComposer(
                compact, writing, glass, Lucide.MessageCircle, hint, { small = false; writing = true; wanted++ }, Modifier.testTag(if (compact) "space-ask" else "space-shell"),
                onHeight = { if (apps.draft.isEmpty() && boxHeight != it) boxHeight = it },
            ) {
                PiComposerField(apps.draft, { apps.draft = it }, hint, Modifier.focusRequester(field).testTag("space-box").semantics { contentDescription = hint }, maxLines = 5, enabled = !compact, onFocus = { writing = it }) {
                    if (writing || apps.draft.isNotBlank()) PiComposerSendButton(ready = apps.draft.isNotBlank() && (if (history != null) history.redraw != Redraw.Busy else talk.ready), label = tr("发送", "Send"), onSend = {
                        if (history != null) { history.again(apps.draft); apps.draft = ""; focus.clearFocus(); return@PiComposerSendButton }
                        asked = talk.last?.key.orEmpty()
                        began = false
                        talk.say(spaceMessage(apps.draft, open.title, open.space))
                        apps.draft = ""
                        focus.clearFocus()
                    }, modifier = Modifier.testTag("space-send"))
                }
            }
        }
    }
}

/** Says for a moment that a change is saved, and for as long as it takes that one is not. */
@Composable
private fun SavedLabel(app: A2uiSpaceApp, glass: PiGlassGround, modifier: Modifier) {
    val saving = app.saving
    val before = remember(app) { saving.savedAt }
    var fresh by remember(app) { mutableStateOf(false) }
    LaunchedEffect(saving.savedAt) { if (saving.savedAt != before) { fresh = true; delay(2500); fresh = false } }
    val wrong = saving.refused != null || (saving.held && saving.waiting > 0)
    val line = spaceState(saving)
    Box(modifier, contentAlignment = Alignment.CenterEnd) {
        AnimatedVisibility(wrong || fresh, enter = fadeIn(PiMotion.tweenQuick()), exit = fadeOut(PiMotion.tweenStandard())) {
            Row(
                Modifier.widthIn(max = 260.dp).piGlass(glass, PiShapes.chip, PiGlassBody.Text).heightIn(min = 34.dp).padding(start = 10.dp, end = 13.dp, top = PiSpacing.tiny, bottom = PiSpacing.tiny)
                    .testTag("space-state").semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PiIcon(if (wrong) PiIcons.Warning else PiIcons.Check, size = PiIconSize.Inline, tint = if (wrong) PiTheme.palette.warning else PiTheme.palette.accent)
                Text(if (wrong) line?.text.orEmpty() else tr("已保存", "Saved"), Modifier.weight(1f, fill = false), style = PiType.caption, color = PiTheme.palette.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (saving.refused != null) PiTextAction(tr("重新加载", "Reload"), app::reload)
            }
        }
    }
}

@Composable
private fun NoteOverPage(note: SpaceNote, name: String, glass: PiGlassGround, onChat: () -> Unit, onHide: () -> Unit) {
    val hide = tr("隐藏", "Hide this")
    Row(
        Modifier.fillMaxWidth().piGlass(glass, PiShapes.card, PiGlassBody.Text).padding(start = 16.dp, end = PiSpacing.tiny).heightIn(min = 48.dp).testTag("space-note").semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
    ) {
        if (note == SpaceNote.Working) PiSpinner(size = 16.dp)
        Text(
            when (note) {
                SpaceNote.Working -> tr("${name}正在处理", "$name is working on it")
                SpaceNote.InChat -> tr("${name}在对话里等你", "$name has something for you in the chat")
                is SpaceNote.Said -> note.text
            },
            Modifier.weight(1f).padding(vertical = 11.dp), style = PiType.body, color = PiTheme.palette.text, maxLines = 5, overflow = TextOverflow.Ellipsis,
        )
        if (note == SpaceNote.InChat) PiTextAction(tr("打开", "Open"), onChat, Modifier.heightIn(min = 48.dp))
        Box(Modifier.size(48.dp).piClickable(role = Role.Button, haptic = PiHaptic.Tick, onClick = onHide).semantics { contentDescription = hide }, contentAlignment = Alignment.Center) { PiIcon(PiIcons.Close, size = PiIconSize.Tile, tint = PiTheme.palette.muted) }
    }
}
