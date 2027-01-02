package app.pi.ui.a2ui

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pi.protocol.UserMessage
import app.pi.ui.blocks.UserMessageBlock
import app.pi.ui.components.PiCarvedMark
import app.pi.ui.screens.ChatEmptyWelcome
import app.pi.ui.genui.GenUiFence
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import app.pi.ui.theme.PiTypographyProfile
import kotlinx.serialization.json.*

// Layoutlib's stub editor returns null from put*(), breaking chained first-run settings.
// Keep the scene unpaired, use the caller's defaults and discard writes.
private class SceneContext(base: Context) : ContextWrapper(base) {
    override fun getApplicationContext(): Context = this
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        val defaults = super.getSharedPreferences(name, mode)
        return object : SharedPreferences by defaults {
            override fun edit() = object : SharedPreferences.Editor {
                override fun putString(key: String?, value: String?) = this
                override fun putStringSet(key: String?, values: MutableSet<String>?) = this
                override fun putInt(key: String?, value: Int) = this
                override fun putLong(key: String?, value: Long) = this
                override fun putFloat(key: String?, value: Float) = this
                override fun putBoolean(key: String?, value: Boolean) = this
                override fun remove(key: String?) = this
                override fun clear() = this
                override fun commit() = true
                override fun apply() = Unit
            }
        }
    }
}

/** Trusted preview code only. State is data, never a class name or source code. */
private val scenes = mapOf<String, @Composable (JsonObject) -> Unit>(
    "about-you" to { state ->
        app.pi.studio.agent.AboutContent(app.pi.studio.agent.AgentJson.decodeFromJsonElement(app.pi.studio.agent.AboutState.serializer(), state), false, null, {}) {}
    },
    // One message of the assistant's chat, at the board's margins. [top]: where the card begins on the board.
    "agent-message" to { state ->
        Box(Modifier.padding(start = PiSpacing.pageHorizontal, end = PiSpacing.pageHorizontal, top = (state["top"]?.jsonPrimitive?.int ?: 0).dp)) {
            app.pi.studio.agent.AgentMessageView(app.pi.studio.agent.AgentJson.decodeFromJsonElement(app.pi.studio.agent.AgentMessage.serializer(), state.getValue("message")), false, { _, _, _ -> }, {}, onPi = true)
        }
    },
    // Rows of a list of sessions: [rows] of title, age and project; [top]: where the card begins on the board topic-word.
    "session-rows" to { state ->
        val rows = state.getValue("rows").jsonArray.map { it.jsonArray.map { v -> v.jsonPrimitive.content } }
        androidx.compose.foundation.layout.Column(Modifier.padding(start = PiSpacing.pageHorizontal, end = PiSpacing.pageHorizontal, top = (state["top"]?.jsonPrimitive?.int ?: 0).dp)) {
            rows.forEachIndexed { i, (title, age, project) ->
                app.pi.ui.screens.SlimSessionRow(title, age, "", listOf(app.pi.ui.screens.SlimRowChip.Project(project, false)), app.pi.ui.screens.SlimRowTrailing.More, {}, {}, {}, position = app.pi.ui.components.PiCardGroupPosition.of(i, rows.size), named = true)
            }
        }
    },
    "welcome" to { ChatEmptyWelcome(Modifier.fillMaxSize()) },
    "engraving" to { PiCarvedMark() },
    "message" to { state ->
        UserMessageBlock(UserMessage("preview", 0L, state["text"]?.jsonPrimitive?.content ?: "Hello"))
    },
    // One pi-ui block, as an answer shows it. A card of a2ui parts is drawn by the card mode.
    "pi-ui" to { state -> Box(Modifier.padding(PiSpacing.blockGap)) { GenUiFence(state.getValue("body").jsonPrimitive.content, closed = true) } },
) + kitScenes

/** Solarized with the phone's own font, as on the owner's phone: the same as OwnersTheme of the tests on a device. */
@Composable
private fun OwnersLook(dark: Boolean, content: @Composable () -> Unit) {
    val s = PiThemeStudio.masterPresets.first { it.id == "solarized" }
    PiTheme(dark = dark, palette = PiThemeStudio.synthesize(s.canvasFor(dark), s.accentHue), typographyProfile = PiTypographyProfile.build(proseFont = PiTypographyProfile.FONT_SYSTEM), content = content)
}

internal class ComposeScene(private val request: JsonObject) {
    private fun field(key: String) = request[key]?.jsonPrimitive
    private val content = requireNotNull(scenes[field("scene")?.content]) { "Choose a scene: ${scenes.keys}" }
    private val state = request["state"]?.jsonObject ?: buildJsonObject {}
    private val width = field("width")?.int ?: 392
    private val height = field("height")?.int ?: 870
    private val scale = field("density")?.int ?: 2
    private val font = field("fontScale")?.float ?: 1f
    private val dark = field("dark")?.boolean ?: true
    private val owners = when (field("theme")?.content) { null, "pi" -> false; "owner" -> true; else -> throw IllegalArgumentException("theme is pi or owner") }
    val time = field("timeMs")?.long ?: 200L
    /** As with Android's animations off. A scene is one frame, so what moves into its place has not arrived in it otherwise. */
    val calm = field("calm")?.boolean ?: false

    init {
        require(scale in 1..4 && width in 1..(1440 / scale) && height in 1..(4800 / scale)) { "Viewport exceeds 1440 x 4800 pixels" }
        require(font in 0.5f..3f && time in 0..5000L) { "Invalid fontScale or timeMs" }
    }
    val widthPx = width * scale
    val heightPx = height * scale

    @Composable fun Draw() {
        val config = Configuration(LocalConfiguration.current).apply {
            screenWidthDp = width
            screenHeightDp = height
            smallestScreenWidthDp = minOf(width, height)
            densityDpi = scale * 160
            fontScale = font
            orientation = if (width > height) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                (if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        }
        val base = LocalContext.current
        val context = remember(base) { SceneContext(base) }
        CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides config, LocalDensity provides Density(scale.toFloat(), font)) {
            val page: @Composable () -> Unit = { Box(Modifier.fillMaxSize().background(PiTheme.palette.pageBg)) { content(state) } }
            if (owners) OwnersLook(dark, page) else PiTheme(dark = dark, content = page)
        }
    }
}
