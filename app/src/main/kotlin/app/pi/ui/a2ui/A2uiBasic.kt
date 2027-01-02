package app.pi.ui.a2ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.a2ui.A2uiOutbound
import app.pi.ui.components.PiDivider
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSegmentedControl
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSlider
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.PiHaptic
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.CloudRain
import com.composables.icons.lucide.Snowflake
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.Package
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Heart
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mail
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.User
import dev.ynagai.a2ui.compose.A2uiChild
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRegistry
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.RenderChild
import dev.ynagai.a2ui.compose.firstMessage
import dev.ynagai.a2ui.compose.hasError
import dev.ynagai.a2ui.compose.rememberAction
import dev.ynagai.a2ui.compose.rememberBoolean
import dev.ynagai.a2ui.compose.rememberCheckFailures
import dev.ynagai.a2ui.compose.rememberChildren
import dev.ynagai.a2ui.compose.rememberNumber
import dev.ynagai.a2ui.compose.rememberString
import dev.ynagai.a2ui.compose.rememberStringList
import dev.ynagai.a2ui.core.protocol.Action
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * The basic catalog drawn with Pi (D3, D4): every component reads only `PiTheme`,
 * `PiSpacing`, `PiType` and `app.pi.ui.components`, never `a2ui-material3`. Nothing here
 * uses `SubcomposeLayout`, `BoxWithConstraints` or a lazy list, so surfaces are safe inside
 * the chat's `LazyColumn` rows.
 */
internal object PiA2uiRegistry {
    val basic: Map<String, ComponentRenderer> = mapOf(
        "Text" to ComponentRenderer { s, m -> A2Text(s, m) },
        "Image" to ComponentRenderer { s, m -> A2Image(s, m) },
        "Icon" to ComponentRenderer { s, m -> A2Icon(s, m) },
        "Row" to ComponentRenderer { s, m -> A2Row(s, m) },
        "Column" to ComponentRenderer { s, m -> A2Column(s, m) },
        "List" to ComponentRenderer { s, m -> A2List(s, m) },
        "Card" to ComponentRenderer { s, m -> A2Card(s, m) },
        "Tabs" to ComponentRenderer { s, m -> A2Tabs(s, m) },
        "Modal" to ComponentRenderer { s, m -> A2Modal(s, m) },
        "Divider" to ComponentRenderer { s, m -> A2Divider(s, m) },
        "Button" to ComponentRenderer { s, m -> A2Button(s, m) },
        "TextField" to ComponentRenderer { s, m -> A2TextField(s, m) },
        "CheckBox" to ComponentRenderer { s, m -> A2CheckBox(s, m) },
        "ChoicePicker" to ComponentRenderer { s, m -> A2ChoicePicker(s, m) },
        "Slider" to ComponentRenderer { s, m -> A2Slider(s, m) },
        "DateTimeInput" to ComponentRenderer { s, m -> A2DateTimeInput(s, m) },
    )

    val registry: ComponentRegistry by lazy { ComponentRegistry(basic + PiA2uiComposites.renderers) }
}

// ------------------------------------------------------------------------------ helpers

/** Text colour override for content drawn on a filled control (a primary Button's label). */
internal val LocalA2uiOnFill = staticCompositionLocalOf<Color?> { null }

/** Depth of nested Cards, so an inner Card draws as an inset rather than a second card. */
internal val LocalA2uiCardDepth = staticCompositionLocalOf { 0 }

/** Set inside a Modal's trigger: a Button there opens the modal instead of firing its action. */
internal val LocalA2uiModalOpener = staticCompositionLocalOf<(() -> Unit)?> { null }

internal fun A2uiComponentScope.literal(name: String): String? =
    (property(name) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

internal fun A2uiComponentScope.childType(child: A2uiChild): String? =
    surface?.components?.get(child.componentId)?.component

internal fun A2uiComponentScope.childWeight(child: A2uiChild): Float? =
    (surface?.components?.get(child.componentId)?.properties?.get("weight") as? JsonPrimitive)?.doubleOrNull
        ?.toFloat()?.takeIf { it > 0f }

internal fun A2uiComponentScope.writeValue(name: String, value: kotlinx.serialization.json.JsonElement) {
    binding(name)?.let { write(it, value) }
}

/**
 * Fires [action] from this component with the receipt line [summary] (D6). Function
 * actions (`openUrl`) run locally; event actions leave the phone through the surface env.
 */
internal fun A2uiComponentScope.fire(
    action: Action,
    summary: String?,
    env: A2uiSurfaceEnv?,
    view: android.view.View,
    overrides: Map<String, kotlinx.serialization.json.JsonElement>? = null,
) {
    if (action is Action.Event) {
        if (env == null || !env.canSend) return
        PiTactile.confirm(view)
        env.nextSummary = summary
        env.nextSourceType = component.component
        env.nextOverrides = overrides
    } else {
        PiTactile.click(view)
    }
    dispatch(action)
}

// ------------------------------------------------------------------------------ display

@Composable
private fun A2Text(scope: A2uiComponentScope, modifier: Modifier) {
    val raw = scope.rememberString("text").orEmpty()
    val caption = scope.literal("variant") == "caption"
    val palette = PiTheme.palette
    val onFill = LocalA2uiOnFill.current
    val level = raw.takeWhile { it == '#' }.length
    val text = if (level > 0) raw.drop(level).trimStart() else raw
    val style = when {
        level == 1 -> PiType.sectionTitle
        level >= 2 -> PiType.body.copy(fontWeight = FontWeight.SemiBold)
        caption -> PiType.caption
        else -> PiType.body
    }
    Text(
        text = text,
        modifier = if (level > 0) modifier.semantics { heading() } else modifier,
        style = style,
        color = onFill ?: if (caption) palette.muted else palette.text,
    )
}

@Composable
private fun A2Icon(scope: A2uiComponentScope, modifier: Modifier) {
    val name = scope.rememberString("name") ?: scope.literal("name")
    val icon = remember(name) { a2uiIcon(name) } ?: return
    Icon(icon, contentDescription = null, tint = LocalA2uiOnFill.current ?: PiTheme.palette.accent, modifier = modifier.size(20.dp))
}

internal fun a2uiIcon(name: String?): ImageVector? = when (name?.lowercase()?.replace('-', '_')) {
    null, "" -> null
    "mail", "email", "mail_outline" -> Lucide.Mail
    "calendar", "calendar_today", "event", "date_range" -> Lucide.Calendar
    "time", "schedule", "clock", "access_time" -> Lucide.Clock
    "sun", "sunny", "clear" -> Lucide.Sun
    "cloud", "cloudy" -> Lucide.Cloud
    "rain", "showers", "cloud_rain" -> Lucide.CloudRain
    "snow", "snowflake" -> Lucide.Snowflake
    "package", "parcel" -> Lucide.Package
    "star", "star_outline", "grade" -> Lucide.Star
    "person", "account_circle", "user", "people" -> Lucide.User
    "place", "location_on", "map", "pin" -> Lucide.MapPin
    "favorite", "heart", "favorite_border" -> Lucide.Heart
    "check", "done" -> PiIcons.Check
    "check_circle", "task_alt" -> PiIcons.CheckCircle
    "close", "clear" -> PiIcons.Close
    "add", "plus" -> PiIcons.Add
    "remove", "minus" -> PiIcons.Remove
    "search" -> PiIcons.Search
    "settings" -> PiIcons.Settings
    "home" -> PiIcons.Home
    "phone", "call" -> PiIcons.Phone
    "info", "help" -> PiIcons.Info
    "warning" -> PiIcons.Warning
    "error" -> PiIcons.Error
    "delete" -> PiIcons.Delete
    "edit" -> PiIcons.Edit
    "share" -> PiIcons.Share
    "send" -> PiIcons.Send
    "link" -> PiIcons.Link
    "lightbulb", "idea" -> PiIcons.Lightbulb
    "play", "play_arrow" -> PiIcons.Play
    "pause" -> PiIcons.Pause
    "refresh" -> PiIcons.Refresh
    "file", "description" -> PiIcons.FileText
    "folder" -> PiIcons.Folder
    "image", "photo" -> PiIcons.Image
    "bookmark" -> PiIcons.Bookmark
    "flag" -> PiIcons.Flag
    "history" -> PiIcons.History
    else -> PiIcons.Info
}

@Composable
private fun A2Image(scope: A2uiComponentScope, modifier: Modifier) {
    val url = scope.rememberString("url").orEmpty()
    val description = scope.rememberString("description")
    val variant = scope.literal("variant")
    val env = LocalA2uiEnv.current
    val (width, height) = when (variant) {
        "icon" -> 24.dp to 24.dp
        "avatar" -> 40.dp to 40.dp
        "smallFeature" -> 96.dp to 96.dp
        "largeFeature" -> Dp.Unspecified to 220.dp
        "header" -> Dp.Unspecified to 180.dp
        else -> Dp.Unspecified to 160.dp
    }
    val shape = if (variant == "avatar") CircleShape else PiShapes.cardInner
    val sized = if (width == Dp.Unspecified) modifier.fillMaxWidth().height(height) else modifier.size(width, height)
    A2uiRemoteImage(
        url = url,
        description = description,
        autoLoad = A2uiOutbound.autoLoads(url, env?.toolUrls.orEmpty()),
        compact = variant == "icon" || variant == "avatar",
        modifier = sized.clip(shape),
    )
}

@Composable
private fun A2Divider(scope: A2uiComponentScope, modifier: Modifier) {
    if (scope.literal("axis") == "vertical") {
        Box(modifier.fillMaxHeight().width(PiSpacing.hairlineThin).background(MaterialTheme.colorScheme.outlineVariant))
    } else {
        PiDivider(modifier.padding(vertical = PiSpacing.small))
    }
}

// ------------------------------------------------------------------------------ layout

private fun justifyH(value: String?): Arrangement.Horizontal = when (value) {
    "center" -> Arrangement.spacedBy(PiSpacing.inline, Alignment.CenterHorizontally)
    "end" -> Arrangement.spacedBy(PiSpacing.inline, Alignment.End)
    "spaceBetween" -> Arrangement.SpaceBetween
    "spaceAround" -> Arrangement.SpaceAround
    "spaceEvenly" -> Arrangement.SpaceEvenly
    else -> Arrangement.spacedBy(PiSpacing.inline)
}

private fun justifyV(value: String?): Arrangement.Vertical = when (value) {
    "center" -> Arrangement.spacedBy(PiSpacing.inline, Alignment.CenterVertically)
    "end" -> Arrangement.spacedBy(PiSpacing.inline, Alignment.Bottom)
    "spaceBetween" -> Arrangement.SpaceBetween
    "spaceAround" -> Arrangement.SpaceAround
    "spaceEvenly" -> Arrangement.SpaceEvenly
    else -> Arrangement.spacedBy(PiSpacing.inline)
}

/** Components that take what is left of a row rather than their own width. */
private val SHRINKS = setOf("Text", "Column", "Card", "TextField", "ChoicePicker", "Slider", "DateTimeInput", "List", "Image", "Row")

@Composable
private fun A2Row(scope: A2uiComponentScope, modifier: Modifier) {
    val children = scope.rememberChildren("children")
    val align = when (scope.literal("align")) {
        "start" -> Alignment.Top
        "end" -> Alignment.Bottom
        else -> Alignment.CenterVertically
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = justifyH(scope.literal("justify")), verticalAlignment = align) {
        for (child in children) RowChild(scope, child)
    }
}

@Composable
private fun RowScope.RowChild(scope: A2uiComponentScope, child: A2uiChild) {
    val weight = scope.childWeight(child)
    // A weightless text-like child shares what the fixed ones leave, so a long label never
    // pushes the value beside it to zero width.
    val m = when {
        weight != null -> Modifier.weight(weight)
        scope.childType(child) in SHRINKS -> Modifier.weight(1f, fill = false)
        else -> Modifier
    }
    scope.RenderChild(child, m)
}

@Composable
private fun A2Column(scope: A2uiComponentScope, modifier: Modifier) {
    val children = scope.rememberChildren("children")
    val align = when (scope.literal("align")) {
        "center" -> Alignment.CenterHorizontally
        "end" -> Alignment.End
        else -> Alignment.Start
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = justifyV(scope.literal("justify")), horizontalAlignment = align) {
        for (child in children) {
            val w = scope.childWeight(child)
            scope.RenderChild(child, if (w != null) Modifier.weight(w) else Modifier)
        }
    }
}

@Composable
private fun A2List(scope: A2uiComponentScope, modifier: Modifier) {
    val children = scope.rememberChildren("children")
    if (scope.literal("direction") == "horizontal") {
        // A carousel: each card ~72% of the screen so the next one peeks (no lazy list in a chat row).
        val itemWidth = (LocalConfiguration.current.screenWidthDp * 0.72f).coerceIn(180f, 360f).dp
        Row(
            modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
        ) {
            for (child in children) scope.RenderChild(child, Modifier.width(itemWidth))
        }
    } else {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            for (child in children) scope.RenderChild(child, Modifier.fillMaxWidth())
        }
    }
}

/** The surface's frame: a Gen-block card at the top, an inset inside another card. */
@Composable
internal fun A2uiFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val depth = LocalA2uiCardDepth.current
    val palette = PiTheme.palette
    val m = if (depth == 0) {
        modifier.fillMaxWidth()
            .clip(PiShapes.card)
            .background(palette.cardBg)
            .border(PiSpacing.hairlineThin, MaterialTheme.colorScheme.outlineVariant, PiShapes.card)
            .padding(PiSpacing.cardPadding)
    } else {
        modifier.fillMaxWidth()
            .clip(PiShapes.cardInner)
            .background(palette.pageBg)
            .padding(PiSpacing.inner)
    }
    Box(m) {
        CompositionLocalProvider(LocalA2uiCardDepth provides depth + 1) { content() }
    }
}

@Composable
private fun A2Card(scope: A2uiComponentScope, modifier: Modifier) {
    val child = scope.rememberChildren("child").firstOrNull() ?: return
    A2uiFrame(modifier) { scope.RenderChild(child, Modifier.fillMaxWidth()) }
}

@Composable
private fun A2Tabs(scope: A2uiComponentScope, modifier: Modifier) {
    // a2ui-compose 0.3.0 files the nested `tabs[].child` references under their own paths, so
    // `children("tabs")` finds none (pia-occ). Every child of a Tabs component is a tab pane, in order.
    val resolved = scope.rememberChildren("tabs")
    val children = resolved.ifEmpty { remember(scope) { scope.allChildren() } }
    val titles = remember(scope) {
        (scope.property("tabs") as? JsonArray)?.map { tab ->
            ((tab as? JsonObject)?.get("title"))?.let { scope.dynamicString(it) }.orEmpty()
        }.orEmpty()
    }
    if (children.isEmpty()) return
    val first = LocalDrawnState.current?.tab ?: 0
    var index by rememberSaveable(scope.surfaceId, scope.component.id) { mutableIntStateOf(first) }
    val view = LocalView.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
        PiSegmentedControl(
            options = children.indices.map { i -> i.toString() to (titles.getOrNull(i)?.ifBlank { null } ?: "${i + 1}") },
            selected = index.coerceIn(0, children.lastIndex).toString(),
            onSelect = { PiTactile.tick(view); index = it.toInt() },
        )
        scope.RenderChild(children[index.coerceIn(0, children.lastIndex)], Modifier.fillMaxWidth())
    }
}

@Composable
private fun A2Modal(scope: A2uiComponentScope, modifier: Modifier) {
    val trigger = scope.rememberChildren("trigger").firstOrNull() ?: return
    val content = scope.rememberChildren("content").firstOrNull()
    var open by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(false) }
    CompositionLocalProvider(LocalA2uiModalOpener provides { open = true }) {
        scope.RenderChild(trigger, modifier)
    }
    if (open && content != null) {
        PiSheet(onDismiss = { open = false }) {
            Box(Modifier.fillMaxWidth().padding(PiSpacing.pageHorizontal)) {
                CompositionLocalProvider(LocalA2uiCardDepth provides 1) { scope.RenderChild(content, Modifier.fillMaxWidth()) }
            }
        }
    }
}

// ------------------------------------------------------------------------------ inputs

@Composable
private fun A2Button(scope: A2uiComponentScope, modifier: Modifier) {
    val child = scope.rememberChildren("child").firstOrNull()
    val action = scope.rememberAction("action")
    val variant = scope.literal("variant") ?: "default"
    val failures = scope.rememberCheckFailures()
    val env = LocalA2uiEnv.current
    val opener = LocalA2uiModalOpener.current
    val view = LocalView.current
    val palette = PiTheme.palette
    val isEvent = action is Action.Event
    val enabled = when {
        opener != null -> true
        action == null -> false
        isEvent -> env?.canSend == true && !failures.hasError()
        else -> true
    }
    val label = remember(scope, child) { child?.let { buttonLabel(scope, it) } }
    val (bg, fg) = when (variant) {
        "primary" -> palette.accent to palette.contrastOn(palette.accent)
        "borderless" -> Color.Transparent to palette.accent
        else -> MaterialTheme.colorScheme.surfaceContainerHigh to palette.text
    }
    Column(modifier) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .alpha(if (enabled) 1f else 0.38f)
                .clip(PiShapes.chip)
                .background(bg)
                .piClickable(
                    enabled = enabled,
                    role = Role.Button,
                    haptic = PiHaptic.None,
                    onClick = {
                        if (opener != null) { PiTactile.tick(view); opener() } else if (action != null) scope.fire(action, label, env, view)
                    },
                )
                .padding(horizontal = if (variant == "borderless") PiSpacing.inline else 18.dp, vertical = PiSpacing.inline),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PiSpacing.small, Alignment.CenterHorizontally),
        ) {
            if (child != null) {
                CompositionLocalProvider(LocalA2uiOnFill provides fg, LocalCardPictures provides null) { scope.RenderChild(child) }
            }
        }
        // D7 + spec "On-device validation": a failing check disables the button and shows its message.
        val message = failures.firstMessage()?.message
        if (isEvent && message != null && env?.interactive == true) {
            Text(message, style = PiType.caption, color = palette.error, modifier = Modifier.padding(top = PiSpacing.tiny))
        } else if (isEvent) {
            A2uiSendCaption(env)
        }
    }
}

/** A button's words for its receipt: the Text child it draws. */
private fun buttonLabel(scope: A2uiComponentScope, child: A2uiChild): String? {
    val c = scope.surface?.components?.get(child.componentId) ?: return null
    if (c.component != "Text") return null
    return c.properties["text"]?.let { scope.dynamicString(it) }?.trimStart('#', ' ')
}

@Composable
private fun FieldLabel(text: String?) {
    if (text.isNullOrBlank()) return
    Text(text, style = PiType.label, color = PiTheme.palette.muted, modifier = Modifier.padding(bottom = PiSpacing.small))
}

@Composable
private fun A2TextField(scope: A2uiComponentScope, modifier: Modifier) {
    val bound = scope.rememberString("value").orEmpty()
    val label = scope.rememberString("label")
    val placeholder = scope.rememberString("placeholder").orEmpty()
    val variant = scope.literal("variant") ?: "shortText"
    val failures = scope.rememberCheckFailures()
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    // Local text keeps the cursor steady; the data model is written on every edit.
    var text by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(bound) }
    var touched by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(false) }
    if (!touched && text != bound) text = bound
    val message = if (touched) failures.firstMessage()?.message else null
    Column(modifier.fillMaxWidth()) {
        FieldLabel(label)
        PiTextField(
            value = text,
            onValueChange = { next ->
                text = next
                touched = true
                val value = if (variant == "number") next.toDoubleOrNull()?.let { n ->
                    if (n % 1.0 == 0.0 && kotlin.math.abs(n) < 1e15) JsonPrimitive(n.toLong()) else JsonPrimitive(n)
                } ?: JsonPrimitive(next) else JsonPrimitive(next)
                scope.writeValue("value", value)
            },
            placeholder = placeholder,
            supporting = message,
            isError = message != null,
            enabled = editable,
            readOnly = !editable,
            singleLine = variant != "longText",
            minHeight = if (variant == "longText") 96.dp else 44.dp,
            shape = if (variant == "longText") PiShapes.inputMultiline else PiShapes.input,
            keyboardOptions = KeyboardOptions(
                keyboardType = when (variant) {
                    "number" -> KeyboardType.Decimal
                    "obscured" -> KeyboardType.Password
                    else -> KeyboardType.Text
                },
            ),
            visualTransformation = if (variant == "obscured") PasswordVisualTransformation() else VisualTransformation.None,
        )
    }
}

@Composable
private fun A2CheckBox(scope: A2uiComponentScope, modifier: Modifier) {
    val checked = scope.rememberBoolean("value") ?: false
    val label = scope.rememberString("label").orEmpty()
    val editable = LocalA2uiEnv.current?.interactive == true
    val view = LocalView.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(PiShapes.cardInner)
            .toggleable(value = checked, enabled = editable, role = Role.Checkbox) {
                PiTactile.tick(view)
                scope.writeValue("value", JsonPrimitive(it))
            }
            .padding(vertical = PiSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
    ) {
        A2uiCheckMark(checked)
        Text(label, style = PiType.body, color = PiTheme.palette.text, modifier = Modifier.weight(1f))
    }
}

/** `.rad`'s multi-select twin (same marks as the pi-ui choice block). */
@Composable
internal fun A2uiCheckMark(selected: Boolean, size: androidx.compose.ui.unit.Dp = 18.dp) {
    val palette = PiTheme.palette
    Box(
        modifier = Modifier
            .size(size)
            .clip(PiShapes.tag)
            .background(if (selected) palette.accent else palette.pageBg)
            .border(1.5.dp, if (selected) palette.accent else palette.dim, PiShapes.tag),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(PiIcons.Check, null, tint = palette.contrastOn(palette.accent), modifier = Modifier.size(14.dp))
    }
}

@Composable
internal fun A2uiRadioMark(selected: Boolean) {
    val palette = PiTheme.palette
    Box(Modifier.size(18.dp).border(if (selected) 5.dp else 1.5.dp, if (selected) palette.accent else palette.dim, CircleShape))
}

private data class Option(val label: String, val value: String, val detail: String?)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A2ChoicePicker(scope: A2uiComponentScope, modifier: Modifier) {
    val label = scope.rememberString("label")
    val multi = scope.literal("variant") == "multipleSelection"
    val chips = scope.literal("displayStyle") == "chips"
    val filterable = (scope.property("filterable") as? JsonPrimitive)?.contentOrNull == "true"
    val selected = scope.rememberStringList("value").orEmpty()
    val options = remember(scope, scope.surface?.dataModel) {
        (scope.property("options") as? JsonArray)?.mapNotNull { o ->
            val obj = o as? JsonObject ?: return@mapNotNull null
            val l = obj["label"]?.let { scope.dynamicString(it) } ?: return@mapNotNull null
            val v = (obj["value"] as? JsonPrimitive)?.contentOrNull ?: l
            Option(l, v, obj["detail"]?.let { scope.dynamicString(it) })
        }.orEmpty()
    }
    val editable = LocalA2uiEnv.current?.interactive == true
    val view = LocalView.current
    var filter by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf("") }
    fun toggle(value: String) {
        PiTactile.tick(view)
        val next = when {
            !multi -> listOf(value)
            value in selected -> selected - value
            else -> selected + value
        }
        scope.writeValue("value", JsonArray(next.map { JsonPrimitive(it) }))
    }
    val shown = if (filterable && filter.isNotBlank()) options.filter { it.label.contains(filter, ignoreCase = true) } else options
    Column(modifier.fillMaxWidth()) {
        FieldLabel(label)
        if (filterable && options.size > 6) {
            app.pi.ui.components.PiSearchField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = tr("筛选", "Filter"),
                modifier = Modifier.fillMaxWidth().padding(bottom = PiSpacing.inline),
            )
        }
        if (chips) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PiSpacing.small), verticalArrangement = Arrangement.spacedBy(PiSpacing.small)) {
                for (o in shown) {
                    app.pi.ui.components.PiChip(
                        text = o.label,
                        onClick = { toggle(o.value) },
                        selected = o.value in selected,
                        enabled = editable,
                    )
                }
            }
        } else {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (o in shown) A2uiOptionRow(o.label, o.detail, o.value in selected, multi, editable) { toggle(o.value) }
            }
        }
    }
}

/** One option row, the pi-ui choice block's look (`.opt`). */
@Composable
internal fun A2uiOptionRow(
    label: String,
    detail: String?,
    selected: Boolean,
    multi: Boolean,
    enabled: Boolean,
    onTap: () -> Unit,
) {
    val palette = PiTheme.palette
    val selection = if (multi) {
        Modifier.toggleable(value = selected, enabled = enabled, role = Role.Checkbox) { onTap() }
    } else {
        Modifier.selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onTap)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(PiShapes.cardInner)
            .background(if (selected) palette.selectedBg else palette.pageBg)
            .border(
                if (selected) PiSpacing.hairline else PiSpacing.hairlineThin,
                if (selected) palette.accent else MaterialTheme.colorScheme.outlineVariant,
                PiShapes.cardInner,
            )
            .then(selection)
            .padding(horizontal = PiSpacing.cardPadding, vertical = PiSpacing.inner),
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.inner),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (multi) A2uiCheckMark(selected) else A2uiRadioMark(selected)
        Column(Modifier.weight(1f)) {
            Text(label, style = PiType.body.copy(fontWeight = FontWeight.Medium), color = palette.text)
            if (!detail.isNullOrBlank()) Text(detail, style = PiType.caption, color = palette.muted)
        }
    }
}

@Composable
private fun A2Slider(scope: A2uiComponentScope, modifier: Modifier) {
    val label = scope.rememberString("label")
    val min = (scope.rememberNumber("min") ?: 0.0).toFloat()
    val max = (scope.rememberNumber("max") ?: 100.0).toFloat().let { if (it <= min) min + 1f else it }
    val steps = (scope.property("steps") as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0
    val bound = (scope.rememberNumber("value") ?: min.toDouble()).toFloat()
    val editable = LocalA2uiEnv.current?.interactive == true
    // Dragging updates a local value every frame; the model is written on release, so
    // a bound readout elsewhere does not recompose the surface 60 times a second.
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(bound) }
    val drag = LocalAnswerDrag.current
    val path = app.pi.protocol.a2ui.AnswerMath.path(scope.property("value"))
    androidx.compose.runtime.DisposableEffect(drag, path) {
        onDispose { if (path != null) drag?.remove(path) }
    }
    val shown = if (dragging) local else bound
    val view = LocalView.current
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label.orEmpty(), style = PiType.label, color = PiTheme.palette.muted, modifier = Modifier.weight(1f))
            Text(formatNumber(shown, steps, min, max), style = PiType.numeric, color = PiTheme.palette.text)
        }
        PiSlider(
            value = shown,
            onValueChange = {
                dragging = true
                local = it
                if (path != null) drag?.set(path, it.toDouble())
            },
            valueRange = min..max,
            steps = (steps - 1).coerceAtLeast(0),
            enabled = editable,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).then(
                if (drag == null) Modifier else Modifier.semantics {
                    contentDescription = label.orEmpty()
                    progressBarRangeInfo = ProgressBarRangeInfo(shown.coerceIn(min, max), min..max, (steps - 1).coerceAtLeast(0))
                    if (editable) setProgress { requested ->
                        val next = requested.coerceIn(min, max)
                        val v = if (steps > 0) min + (max - min) * Math.round((next - min) * steps / (max - min)) / steps else next
                        scope.writeValue("value", JsonPrimitive(v))
                        true
                    }
                }
            ),
            onValueChangeFinished = {
                PiTactile.tick(view)
                val v = local
                scope.writeValue("value", if (v % 1f == 0f) JsonPrimitive(v.toLong()) else JsonPrimitive(v.toDouble()))
                if (path != null) drag?.remove(path)
                dragging = false
            },
        )
    }
}

private fun formatNumber(v: Float, steps: Int, min: Float, max: Float): String =
    if (v % 1f == 0f || (steps > 0 && (max - min) / steps >= 1f)) Math.round(v).toString() else "%.1f".format(v)

@Composable
private fun A2DateTimeInput(scope: A2uiComponentScope, modifier: Modifier) {
    val label = scope.rememberString("label")
    val value = scope.rememberString("value").orEmpty()
    val enableDate = (scope.property("enableDate") as? JsonPrimitive)?.contentOrNull != "false"
    val enableTime = (scope.property("enableTime") as? JsonPrimitive)?.contentOrNull == "true"
    val editable = LocalA2uiEnv.current?.interactive == true
    var picking by rememberSaveable(scope.surfaceId, scope.component.id) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        FieldLabel(label)
        A2uiPickerField(
            text = A2uiDates.display(value, enableDate, enableTime) ?: tr("选择", "Choose"),
            empty = value.isBlank(),
            icon = if (enableDate) Lucide.Calendar else Lucide.Clock,
            enabled = editable,
            onClick = { picking = true },
        )
    }
    if (picking) {
        A2uiDateTimeDialog(
            initial = value,
            enableDate = enableDate,
            enableTime = enableTime,
            onDismiss = { picking = false },
            onPicked = { picked ->
                picking = false
                scope.writeValue("value", JsonPrimitive(picked))
            },
        )
    }
}

/** A read-only field that opens a picker: the Pi text field's shape and colours. */
@Composable
internal fun A2uiPickerField(text: String, empty: Boolean, icon: ImageVector, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(PiShapes.input)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(PiSpacing.hairlineThin, MaterialTheme.colorScheme.outlineVariant, PiShapes.input)
            .piClickable(enabled = enabled, role = Role.Button, haptic = PiHaptic.Tick, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline),
    ) {
        Icon(icon, contentDescription = null, tint = palette.muted, modifier = Modifier.size(18.dp))
        Text(text, style = PiType.body, color = if (empty) palette.dim else palette.text, modifier = Modifier.weight(1f))
    }
}

