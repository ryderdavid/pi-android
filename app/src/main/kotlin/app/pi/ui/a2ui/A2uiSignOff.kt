package app.pi.ui.a2ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.BoardReview
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.components.PiVerdictToggle
import app.pi.ui.genui.GenBlockCard
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import com.composables.icons.lucide.ClipboardCheck
import com.composables.icons.lucide.Lucide
import dev.ynagai.a2ui.compose.A2uiComponentScope
import dev.ynagai.a2ui.compose.ComponentRenderer
import dev.ynagai.a2ui.compose.rememberAction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What the owner has to try after a release (openspec add-sign-off-card, board `release-sign-off` direction B).
 * The pi-sign-off package writes the card and acts on the answer.
 */
internal object A2uiSignOff {
    val renderers: Map<String, ComponentRenderer> = mapOf("SignOff" to ComponentRenderer { s, m -> A2SignOffCard(s, m) })
}

/** The owner's marks so far. An item without one is still waiting, never a problem. */
internal data class SignOffMarks(val works: Set<String> = emptySet(), val problems: Set<String> = emptySet(), val notes: Map<String, String> = emptyMap()) {
    fun of(id: String): Boolean? = if (id in works) true else if (id in problems) false else null
    fun mark(id: String, value: Boolean?) = copy(
        works = if (value == true) works + id else works - id, problems = if (value == false) problems + id else problems - id,
    )
    /** Only what the card lists now. */
    fun within(ids: List<String>) = SignOffMarks(works.filterTo(LinkedHashSet()) { it in ids }, problems.filterTo(LinkedHashSet()) { it in ids }, notes.filterKeys { it in ids })

    fun encode(): String = JsonObject(
        mapOf(
            "works" to JsonArray(works.map { JsonPrimitive(it) }), "problems" to JsonArray(problems.map { JsonPrimitive(it) }),
            "notes" to JsonObject(notes.mapValues { JsonPrimitive(it.value) }),
        ),
    ).toString()

    companion object {
        const val MAX_NOTE = 500
        fun decode(text: String?): SignOffMarks = runCatching {
            val o = kotlinx.serialization.json.Json.parseToJsonElement(text!!) as JsonObject
            fun ids(key: String) = (o[key] as JsonArray).mapTo(LinkedHashSet()) { (it as JsonPrimitive).content }
            SignOffMarks(ids("works"), ids("problems"), (o["notes"] as JsonObject).mapValues { (it.value as JsonPrimitive).content })
        }.getOrDefault(SignOffMarks())

        /** The button says what sending does. Null while there is nothing to send. */
        fun button(works: Int, problems: Int, total: Int): String? {
            val left = total - works - problems
            if (works + problems == 0) return null
            if (works == total) return tr("全部正常，收尾", "Everything works, close it out")
            val parts = listOfNotNull(
                works.takeIf { it > 0 }?.let { tr("关闭 $it 项", "close $it") }, problems.takeIf { it > 0 }?.let { tr("修复 $it 项", "fix $it") },
                left.takeIf { it > 0 }?.let { tr("留下 $it 项", "leave $it") },
            )
            return parts.joinToString(tr("，", ", ")).replaceFirstChar { it.uppercase() }
        }
        /**
         * What sending does, above the button. [all] says what else happens when everything works, [rest] what stays open until then;
         * both come from whoever sent the card, and an older one has no [rest].
         */
        fun closing(works: Int, problems: Int, total: Int, all: String?, rest: String?): String? {
            if (works == total || works + problems == 0) return all?.takeIf { it.isNotBlank() }
            val now = if (works == 0) tr("现在还不会关闭任何任务。", "Closes nothing yet.") else tr("关闭 $works 项任务。", if (works == 1) "Closes 1 task." else "Closes $works tasks.")
            return listOfNotNull(now, rest?.takeIf { it.isNotBlank() }).joinToString(tr("", " "))
        }
        fun summary(works: Int, problems: Int, total: Int): String {
            val left = total - works - problems
            if (works == total) return tr("全部正常", "Everything works")
            return listOfNotNull(
                works.takeIf { it > 0 }?.let { tr("$it 项正常", if (it == 1) "1 works" else "$it work") },
                problems.takeIf { it > 0 }?.let { tr("$it 项有问题", if (it == 1) "1 problem" else "$it problems") },
                left.takeIf { it > 0 }?.let { tr("$it 项稍后", "$it later") },
            ).joinToString(tr("，", ", "))
        }
    }
}

/**
 * Marks and notes of cards not sent yet, on this phone: trying things means leaving the chat, often for longer than
 * Android keeps the app. The latest [KEEP] cards are kept.
 */
internal object SignOffDrafts {
    private const val KEEP = 12
    /** Goes up with every change, so that a list on another page shows it. */
    var revision by mutableIntStateOf(0); private set
    private fun prefs(context: Context) = context.getSharedPreferences("sign-off-drafts", Context.MODE_PRIVATE)
    fun read(context: Context, surface: String) = SignOffMarks.decode(prefs(context).getString("s:$surface", null))
    fun write(context: Context, surface: String, marks: SignOffMarks) {
        val prefs = prefs(context)
        val order = prefs.getString("order", "").orEmpty().split('\n').filter { it.isNotEmpty() && it != surface } + surface
        prefs.edit().apply {
            putString("s:$surface", marks.encode())
            order.dropLast(KEEP).forEach { remove("s:$it") }
            putString("order", order.takeLast(KEEP).joinToString("\n"))
        }.apply()
        revision++
    }
}

internal data class SignOffItem(val id: String, val label: String, val advice: String?)

/** What to try, each with its marks and, when something is wrong, a place to say what. In the card and in Changes. */
@Composable
internal fun SignOffItems(items: List<SignOffItem>, marks: SignOffMarks, all: SignOffMarks, change: (SignOffMarks) -> Unit, editable: Boolean, stacked: Boolean = LocalDensity.current.fontScale > 1.35f, inBoard: Boolean = false) {
    val palette = PiTheme.palette
    val rowInset = if (inBoard) BoardReview.rowInset else PiSpacing.small
    val labelStyle = if (inBoard) BoardReview.label else PiType.body.copy(fontWeight = FontWeight.Medium)
    val caption = if (inBoard) BoardReview.caption else PiType.caption
    items.forEach { (id, label, advice) ->
        val verdict = marks.of(id)
        val words = @Composable { m: Modifier ->
            Column(m) {
                Text(label, style = labelStyle, color = palette.text)
                advice?.takeIf { it.isNotBlank() }?.let {
                    Text(it, if (inBoard) Modifier.padding(top = PiSpacing.tiny) else Modifier, style = caption, color = palette.muted)
                }
            }
        }
        val toggle = @Composable { m: Modifier -> PiVerdictToggle(verdict, { change(all.mark(id, it)) }, label, m, enabled = editable) }
        Column(
            Modifier.fillMaxWidth().clip(PiShapes.cardInner).background(palette.pageBg).testTag("signoff:$id")
                .padding(start = PiSpacing.cardPadding, end = PiSpacing.small, top = rowInset, bottom = rowInset),
        ) {
            if (stacked) {
                words(Modifier.fillMaxWidth().then(if (inBoard) Modifier.padding(vertical = PiSpacing.small) else Modifier))
                toggle(Modifier.align(Alignment.End))
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                words(Modifier.weight(1f).padding(vertical = if (inBoard) PiSpacing.small else PiSpacing.tiny))
                toggle(Modifier)
            }
            if (verdict == false) PiTextField(
                value = marks.notes[id].orEmpty(),
                onValueChange = { change(all.copy(notes = all.notes + (id to it.take(SignOffMarks.MAX_NOTE)))) },
                placeholder = tr("哪里不对？", "What’s wrong?"),
                enabled = editable, readOnly = !editable, singleLine = false, minHeight = 60.dp,
                modifier = Modifier.fillMaxWidth().padding(top = PiSpacing.small, end = PiSpacing.inline, bottom = if (inBoard) PiSpacing.small else PiSpacing.tiny).testTag("signoff-note:$id"),
            )
        }
    }
}

@Composable
private fun A2SignOffCard(scope: A2uiComponentScope, modifier: Modifier) {
    val items = scope.rememberArray("items")
    val submit = scope.rememberAction("submit")
    val env = LocalA2uiEnv.current
    val editable = env?.interactive == true
    val view = LocalView.current
    val context = LocalContext.current
    val palette = PiTheme.palette
    // Changes keeps its marks in the same place (openspec answer-checks-in-changes D5).
    var all by remember(scope.surfaceId, SignOffDrafts.revision) { mutableStateOf(SignOffDrafts.read(context, scope.surfaceId)) }
    fun change(next: SignOffMarks) { all = next; SignOffDrafts.write(context, scope.surfaceId, next) }
    val ids = items.mapIndexed { i, item -> item.str("id") ?: "i$i" }
    val rows = items.mapIndexed { i, item -> SignOffItem(ids[i], item.str("label").orEmpty(), item.str("try")) }
    val marks = all.within(ids)
    val works = marks.works.size
    val problems = marks.problems.size
    // Beside the text there is no room for the marks at large text sizes.
    val stacked = LocalDensity.current.fontScale > 1.35f
    GenBlockCard(
        glyph = Lucide.ClipboardCheck,
        name = scope.text("title") ?: tr("都正常吗？", "Does it all work?"),
        meta = if (stacked) "$works/${items.size}" else if (works + problems == 0) tr("${items.size} 项", "0 of ${items.size}") else tr("${items.size} 项中 $works 项正常", "$works of ${items.size} work"),
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SignOffItems(rows, marks, all, ::change, editable, stacked)
            if (editable && submit != null) {
                SignOffMarks.closing(works, problems, items.size, scope.text("closing"), scope.text("rest"))?.let { Text(it, Modifier.testTag("signoff-closing").padding(horizontal = 2.dp, vertical = PiSpacing.tiny), style = PiType.caption, color = palette.muted) }
                val action = SignOffMarks.button(works, problems, items.size)
                PiPrimaryButton(
                    label = action ?: tr("至少回答一项", "Answer at least one"),
                    enabled = action != null && env?.canSend == true,
                    modifier = Modifier.fillMaxWidth().testTag("signoff-send"),
                    onClick = {
                        scope.fire(submit, SignOffMarks.summary(works, problems, items.size), env, view, mapOf(
                            "works" to JsonArray(ids.filter { it in marks.works }.map { JsonPrimitive(it) }),
                            "problems" to JsonArray(ids.filter { it in marks.problems }.map { JsonObject(mapOf("id" to JsonPrimitive(it), "note" to JsonPrimitive(marks.notes[it].orEmpty().trim()))) }),
                            "waiting" to JsonArray(ids.filter { marks.of(it) == null }.map { JsonPrimitive(it) }),
                        ))
                    },
                )
                A2uiSendCaption(env, Modifier.align(Alignment.End))
            }
        }
    }
}
