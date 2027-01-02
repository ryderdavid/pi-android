package app.pi.ui.a2ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.studio.agent.AgentCrew
import app.pi.studio.agent.AgentPlate
import app.pi.studio.agent.AgentPose
import app.pi.studio.agent.AgentRoom
import app.pi.studio.agent.AgentTop
import app.pi.studio.agent.CrewMember
import app.pi.studio.agent.CrewThread
import app.pi.studio.agent.Figure
import app.pi.studio.agent.RoundButton
import app.pi.ui.components.PiCardGroupPosition
import app.pi.ui.components.PiCardGroupRow
import app.pi.ui.components.PiChatEdge
import app.pi.ui.components.PiComposerAttachButton
import app.pi.ui.components.PiComposerField
import app.pi.ui.components.PiComposerSendButton
import app.pi.ui.components.PiComposerShell
import app.pi.ui.components.PiComposerStopButton
import app.pi.ui.components.PiDockScrim
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIconSquareButton
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiPlaceChoice
import app.pi.ui.components.PiPlaceFilter
import app.pi.ui.components.PiPlacePill
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSpinner
import app.pi.ui.components.PiTab
import app.pi.ui.components.PiTabBar
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piComposerCrown
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

// The app's own shared components, each alone on the page, for the mockup kit (design/kit, openspec generated-mockup-kits).
// kit.json there says which scene and state belong to which part. Nothing here may draw anything by itself.

private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.flag(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull == true
private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.intOrNull ?: 0
private fun JsonObject.texts(key: String) = (this[key] as? JsonArray).orEmpty().map { (it as JsonPrimitive).content }

private fun iconOf(name: String?) = when (name) {
    "agents" -> PiIcons.Octopus; "artifacts" -> PiIcons.LayoutGrid; "research" -> PiIcons.BookOpen; "coding" -> PiIcons.Pi
    "tune" -> PiIcons.Tune; else -> PiIcons.Newspaper
}

/** The type roles, as the specimen and the tokens list them. */
internal val kitType: List<Pair<String, @Composable () -> TextStyle>> = listOf(
    "display" to { PiType.display }, "screen-title" to { PiType.screenTitle }, "section-title" to { PiType.sectionTitle }, "top-bar-title" to { PiType.topBarTitle },
    "row-title" to { PiType.rowTitle }, "prose" to { PiType.prose }, "body" to { PiType.body }, "caption" to { PiType.caption },
    "chip-label" to { PiType.chipLabel }, "label" to { PiType.label },
)

internal val kitScenes = mapOf<String, @Composable (JsonObject) -> Unit>(
    "kit-tokens" to { KitTokens.Read() },
    "kit-message-box" to { s ->
        At(Alignment.BottomCenter) {
            val focused = s.flag("focused"); val words = s.text("words").orEmpty()
            PiComposerShell(focused = focused, busy = false, modifier = Modifier.padding(start = PiSpacing.composerPageMargin, end = PiSpacing.composerPageMargin, bottom = PiSpacing.composerBottomGap)) {
                Box(Modifier.piComposerCrown(focused = focused)) {
                    PiComposerField(words, {}, s.text("hint").orEmpty(), leading = when (s.text("leading")) {
                        "attach" -> ({ PiComposerAttachButton("", {}) })
                        "search" -> ({ Box(Modifier.size(PiSpacing.composerSendSize), contentAlignment = Alignment.Center) { PiIcon(PiIcons.Search, size = PiIconSize.Tile, tint = PiTheme.palette.muted) } })
                        // As a specialist's figure stands there, in the box of AgentScreen's MessageBox.
                        "own" -> ({ Box(Modifier.padding(start = PiSpacing.small, end = PiSpacing.small).size(PiSpacing.glyphBox), contentAlignment = Alignment.Center) { PiIcon(PiIcons.Octopus, size = PiIconSize.Hero, tint = PiTheme.palette.muted) } })
                        else -> null
                    }) {
                        when (s.text("button")) {
                            "send" -> PiComposerSendButton(ready = words.isNotEmpty(), label = "", onSend = {})
                            "stop" -> PiComposerStopButton(label = "", ringColor = PiTheme.palette.accent, onStop = {})
                            "talk" -> PiComposerSendButton(ready = true, label = "", onSend = {}, glyph = { PiIcon(PiIcons.Mic, size = PiIconSize.Control, tint = it) })
                        }
                    }
                }
            }
        }
    },
    "kit-tab-bar" to { s ->
        val tags = listOf("agents" to "Agents", "artifacts" to "Artifacts", "research" to "Research", "feed" to "Feed", "coding" to "Coding").filter { it.first != s.text("without") }
        At(Alignment.BottomCenter) { PiTabBar(tags.map { (tag, label) -> PiTab(tag, label, iconOf(tag), dot = tag == s.text("dot")) }, tags.indexOfFirst { it.first == s.text("selected") }, {}) }
    },
    "kit-header-pill" to { s ->
        val narrows = s.number("chosen")
        val filters = s.texts("filters").takeIf { it.isNotEmpty() }?.let { names -> listOf(PiPlaceFilter("filter", names.mapIndexed { i, n -> PiPlaceChoice(n, i == narrows) {} }, narrows > 0, spread = s.flag("spread"))) }.orEmpty()
        At(Alignment.TopCenter) {
            PiPlacePill(s.text("title").orEmpty(), iconOf(s.text("icon")), filters, lifted = s.flag("lifted"), line = s.text("line"), unread = s.number("unread")) { if (s.flag("button")) RoundButton(PiIcons.Tune, "", lifted = s.flag("lifted")) {} }
        }
    },
    // Over the accent instead of a page, so that every step of a fade shows.
    "kit-fades" to { s ->
        Box(Modifier.fillMaxSize().background(PiTheme.palette.accent)) {
            val page = PiTheme.palette.pageBg
            PiChatEdge(s.number("header").dp, page, Modifier.align(Alignment.TopCenter), clock = s.number("clock").dp)
            PiDockScrim(dock = s.number("dock").dp, under = s.number("under").dp, color = page, modifier = Modifier.align(Alignment.BottomCenter))
        }
    },
    "kit-spinner" to { s -> At(Alignment.Center) { PiSpinner(size = s.number("size").dp, around = s.flag("around")) } },
    "kit-figure" to { s -> At(Alignment.Center) { Figure(null, "finished", moves = false, tall = s.number("tall").dp) } },
    // The assistant's header with a crew: who has the word stands in the middle. The rings and the mark are drawn only there.
    "kit-agent-top" to { s ->
        val now = System.currentTimeMillis(); val with = s.text("with")
        val threads = s.texts("works").map { CrewThread("w-$it", it, "Tides", "running", at = now) } + s.texts("asks").map { CrewThread("a-$it", it, "Tides", "needs_owner", at = now) } + s.texts("answers").map { CrewThread("r-$it", it, "Tides", "finished", at = now, waits = true) }
        val members = listOf("pavo" to "Pavo", "tilly" to "Tilly", "fableton" to "Fableton").map { (id, name) -> CrewMember(id, name) }
        AgentTop(
            AgentPlate(s.text("plate") ?: "Orion", if (s.flag("busy")) AgentPlate.Tone.Busy else AgentPlate.Tone.Name), "Orion", AgentPose.Idle, small = false, crew = AgentCrew(members, threads, team = true),
            room = AgentRoom(threads.firstOrNull { it.who == with }?.id.orEmpty(), with.orEmpty()), onHim = {}, onOpen = {}, onTeam = {}, onTurn = {}, own = if (s.flag("busy")) "working" else "",
        )
    },
    "kit-card" to { s ->
        At(Alignment.Center) { PiCardGroupRow(PiCardGroupPosition.Single, Modifier.padding(horizontal = PiSpacing.pageHorizontal), onClick = {}) { Text(s.text("words").orEmpty(), style = PiType.body, color = PiTheme.palette.text) } }
    },
    "kit-buttons" to { s ->
        At(Alignment.CenterStart) {
            Row(Modifier.padding(horizontal = PiSpacing.pageHorizontal), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                s.text("primary")?.let { PiPrimaryButton(it, {}, compact = true, glow = false) }
                s.text("text")?.let { PiTextAction(it, {}) }
                for (name in s.texts("icons")) PiIconSquareButton(
                    when (name) { "saved" -> PiIcons.BookmarkFilled; "save" -> PiIcons.Bookmark; else -> PiIcons.Close }, null, {},
                    tint = if (name == "saved") PiTheme.palette.accent else PiTheme.palette.muted, size = PiSpacing.chatTopBarAction,
                )
            }
        }
    },
    "kit-type" to { s ->
        // Each in a row of its own, so that what one rounds does not move the next.
        Column(Modifier.padding(PiSpacing.pageHorizontal)) {
            for ((_, style) in kitType) Box(Modifier.height(32.dp)) { Text(s.text("words").orEmpty(), style = style(), color = PiTheme.palette.text, maxLines = 1, overflow = TextOverflow.Clip) }
        }
    },
)

@Composable
private fun At(where: Alignment, content: @Composable BoxScope.() -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = where, content = content)
