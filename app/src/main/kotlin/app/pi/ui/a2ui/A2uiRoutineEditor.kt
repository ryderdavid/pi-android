package app.pi.ui.a2ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.pi.i18n.PiLocale
import app.pi.i18n.tr
import app.pi.ui.components.PiMenu
import app.pi.ui.components.PiMenuItem
import app.pi.ui.components.PiMenuPlacement
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiSecondaryButton
import app.pi.ui.components.PiSegmentedControl
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiTextField
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

/** What the owner can change of a routine, in the words the package reads (openspec assistant-fixes-himself D10). */
internal data class RoutineEdit(val instruction: String, val whenText: String, val until: String, /** It may go on without an end. */ val endless: Boolean)

/** A schedule as the card edits it: "every 2 hours", "daily 07:30", "weekly friday 17:00" or "2026-12-28T16:00". */
internal data class RoutineWhen(val kind: String, val count: String = "2", val hours: Boolean = true, val day: DayOfWeek = DayOfWeek.MONDAY, val time: String = "09:00", val at: String = "") {
    /** Null while something is missing. */
    fun write(): String? = when (kind) {
        "every" -> count.toIntOrNull()?.takeIf { it > 0 }?.let { "every $it ${if (hours) "hours" else "minutes"}" }
        "daily" -> "daily $time"
        "weekly" -> "weekly ${day.name.lowercase()} $time"
        else -> at.takeIf { it.length == 16 }
    }

    companion object {
        fun read(text: String): RoutineWhen {
            Regex("every (\\d+) (minute|hour)s?").matchEntire(text)?.let { return RoutineWhen("every", it.groupValues[1], it.groupValues[2] == "hour") }
            Regex("daily (\\d\\d:\\d\\d)").matchEntire(text)?.let { return RoutineWhen("daily", time = it.groupValues[1]) }
            Regex("weekly ([a-z]+) (\\d\\d:\\d\\d)").matchEntire(text)?.let { m ->
                DayOfWeek.entries.find { it.name.lowercase() == m.groupValues[1] }?.let { return RoutineWhen("weekly", day = it, time = m.groupValues[2]) }
            }
            return RoutineWhen("once", at = text)
        }
    }
}

/**
 * The card of a routine while it is edited. [saving]: what was sent is not answered yet, and nothing can be pressed.
 * [onSave] gets the changed form; the card shows [problem] when it was refused and keeps what he wrote.
 */
@Composable
internal fun RoutineEditor(start: RoutineEdit, active: Boolean, saving: Boolean, problem: String?, connected: Boolean, onSave: (RoutineEdit) -> Unit, onPause: () -> Unit, onCancel: () -> Unit) {
    var instruction by rememberSaveable { mutableStateOf(start.instruction) }
    var whenText by rememberSaveable { mutableStateOf(start.whenText) }
    var until by rememberSaveable { mutableStateOf(start.until) }
    // The parts of the kinds he looked at and left are kept while the editor is open.
    var plan by remember { mutableStateOf(RoutineWhen.read(whenText)) }
    fun planned(next: RoutineWhen) { plan = next; next.write()?.let { whenText = it } }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var days by remember { mutableStateOf(false) }
    val open = !saving
    val palette = PiTheme.palette
    val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    val once = plan.kind == "once"
    val endMissing = !once && !start.endless && until.isBlank()
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 10.dp, bottom = 12.dp).testTag("routine-editor"), verticalArrangement = Arrangement.spacedBy(PiSpacing.inner)) {
        PiTextField(instruction, { if (it.length <= MOST) instruction = it }, Modifier.fillMaxWidth().testTag("routine-instruction"), label = tr("看什么，何时告诉你", "What to look at, and when to tell you"), enabled = open, singleLine = false, maxLines = 10)
        PiSegmentedControl(listOf("every" to tr("每隔", "Every"), "daily" to tr("每天", "Daily"), "weekly" to tr("每周", "Weekly"), "once" to tr("一次", "Once")), plan.kind, { planned(plan.copy(kind = it)) }, Modifier.fillMaxWidth().testTag("routine-kind"), enabled = open)
        when (plan.kind) {
            "every" -> Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline), verticalAlignment = Alignment.CenterVertically) {
                PiTextField(plan.count, { planned(plan.copy(count = it.filter(Char::isDigit).take(4))) }, Modifier.width(84.dp).testTag("routine-count"), enabled = open, minHeight = 48.dp, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                PiSegmentedControl(listOf("m" to tr("分钟", "minutes"), "h" to tr("小时", "hours")), if (plan.hours) "h" else "m", { planned(plan.copy(hours = it == "h")) }, Modifier.weight(1f), enabled = open)
            }
            "once" -> PiSecondaryButton(A2uiDates.display(plan.at, date = true, time = true) ?: tr("选择时间", "Pick a time"), { picking = "at" }, wide.testTag("routine-at"), enabled = open)
            else -> Row(horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
                if (plan.kind == "weekly") Box(Modifier.weight(1f)) {
                    PiSecondaryButton(dayName(plan.day), { days = true }, wide.testTag("routine-day"), enabled = open)
                    PiMenu(days, { days = false }, DayOfWeek.entries.map { d -> PiMenuItem(dayName(d), selected = d == plan.day) { days = false; planned(plan.copy(day = d)) } }, PiMenuPlacement.Below)
                }
                PiSecondaryButton(A2uiDates.display(plan.time, date = false, time = true).orEmpty(), { picking = "time" }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("routine-time"), enabled = open)
            }
        }
        if (!once) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            PiSecondaryButton(A2uiDates.display(until, date = true, time = false)?.let { tr("直到 $it", "Until $it") } ?: if (start.endless) tr("没有结束日期", "No end date") else tr("选择结束日期", "Pick the last day"), { picking = "until" }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("routine-until"), enabled = open)
            if (start.endless && until.isNotBlank()) PiTextAction(tr("不设结束", "No end"), { until = "" }, Modifier.heightIn(min = 48.dp).testTag("routine-endless"), enabled = open)
        }
        problem?.let { Text(it, Modifier.fillMaxWidth().testTag("routine-problem").semantics { liveRegion = LiveRegionMode.Polite }, style = PiType.caption, color = palette.warning) }
        PiPrimaryButton(if (saving) tr("正在保存…", "Saving…") else tr("保存", "Save"), { onSave(RoutineEdit(instruction.trim(), plan.write() ?: return@PiPrimaryButton, if (once) "" else until, start.endless)) },
            wide.testTag("routine-save"), enabled = open && connected && instruction.isNotBlank() && plan.write() != null && !endMissing)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline)) {
            PiSecondaryButton(if (active) tr("暂停", "Pause") else tr("继续", "Resume"), onPause, Modifier.weight(1f).heightIn(min = 48.dp).testTag("routine-pause"), enabled = open && connected)
            PiSecondaryButton(tr("取消", "Cancel"), onCancel, Modifier.weight(1f).heightIn(min = 48.dp).testTag("routine-cancel"), enabled = open)
        }
    }
    picking?.let { what ->
        A2uiDateTimeDialog(when (what) { "until" -> until; "at" -> plan.at; else -> plan.time }.ifBlank { if (what == "until") LocalDate.now().plusDays(30).toString() else "" }, enableDate = what != "time", enableTime = what != "until", onDismiss = { picking = null }) {
            picking = null
            when (what) { "until" -> until = it.take(10); "at" -> planned(plan.copy(at = it)); else -> planned(plan.copy(time = it)) }
        }
    }
}

private fun dayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, PiLocale.currentResources().configuration.locales[0])
/** What one save may carry, with room for signs of more than one byte. */
private const val MOST = 1200
