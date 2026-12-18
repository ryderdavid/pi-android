package app.pi.ui.a2ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import app.pi.i18n.tr
import app.pi.ui.components.PiDialog
import app.pi.ui.components.PiPrimaryButton
import app.pi.ui.components.PiTactile
import app.pi.ui.components.PiTextAction
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** ISO values in the data model; localized text on screen. */
internal object A2uiDates {
    fun parseDate(value: String): LocalDate? = runCatching { LocalDate.parse(value.take(10)) }.getOrNull()

    fun parseTime(value: String): LocalTime? {
        val t = if (value.contains('T')) value.substringAfter('T') else value
        return runCatching { LocalTime.parse(t.take(5)) }.getOrNull()
    }

    fun display(value: String, date: Boolean, time: Boolean): String? {
        if (value.isBlank()) return null
        val d = if (date) parseDate(value) else null
        val t = if (time) parseTime(value) else null
        val df = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        val tf = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        return when {
            d != null && t != null -> "${d.format(df)} · ${t.format(tf)}"
            d != null -> d.format(df)
            t != null -> t.format(tf)
            else -> value
        }
    }

    fun write(date: LocalDate?, time: LocalTime?): String = when {
        date != null && time != null -> LocalDateTime.of(date, time).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).take(16)
        date != null -> date.toString()
        time != null -> time.toString().take(5)
        else -> ""
    }

    fun epochMillis(date: LocalDate): Long = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    fun fromMillis(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
}

/** Date, then time if asked: the Material 3 pickers inside a Pi dialog, in Pi colours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun A2uiDateTimeDialog(
    initial: String,
    enableDate: Boolean,
    enableTime: Boolean,
    onDismiss: () -> Unit,
    onPicked: (String) -> Unit,
) {
    val palette = PiTheme.palette
    val view = LocalView.current
    val context = LocalContext.current
    var stage by rememberSaveable { mutableStateOf(if (enableDate) 0 else 1) }
    var pickedDate by rememberSaveable { mutableStateOf<String?>(null) }
    val initialDate = A2uiDates.parseDate(initial) ?: LocalDate.now()
    val initialTime = A2uiDates.parseTime(initial) ?: LocalTime.of(9, 0)
    val dateState = rememberDatePickerState(initialSelectedDateMillis = A2uiDates.epochMillis(initialDate))
    val timeState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = android.text.format.DateFormat.is24HourFormat(context),
    )
    PiDialog(onDismissRequest = onDismiss) {
        if (stage == 0) {
            DatePicker(
                state = dateState,
                title = null,
                headline = null,
                showModeToggle = false,
                colors = DatePickerDefaults.colors(
                    containerColor = Color.Transparent,
                    selectedDayContainerColor = palette.accent,
                    selectedDayContentColor = palette.contrastOn(palette.accent),
                    todayDateBorderColor = palette.accent,
                    todayContentColor = palette.accent,
                    dayContentColor = palette.text,
                    weekdayContentColor = palette.muted,
                    navigationContentColor = palette.text,
                    yearContentColor = palette.text,
                    selectedYearContainerColor = palette.accent,
                    selectedYearContentColor = palette.contrastOn(palette.accent),
                ),
            )
        } else {
            TimePicker(
                state = timeState,
                modifier = Modifier.padding(PiSpacing.cardPadding),
                colors = TimePickerDefaults.colors(
                    clockDialColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    selectorColor = palette.accent,
                    containerColor = Color.Transparent,
                    timeSelectorSelectedContainerColor = palette.selectedBg,
                    timeSelectorSelectedContentColor = palette.accent,
                    periodSelectorSelectedContainerColor = palette.selectedBg,
                    periodSelectorSelectedContentColor = palette.accent,
                ),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(PiSpacing.cardPadding),
            horizontalArrangement = Arrangement.spacedBy(PiSpacing.inline, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PiTextAction(label = tr("取消", "Cancel"), onClick = onDismiss, tone = palette.muted)
            val last = stage == 1 || !enableTime
            PiPrimaryButton(
                label = if (last) tr("完成", "Done") else tr("下一步", "Next"),
                compact = true,
                enabled = stage == 1 || dateState.selectedDateMillis != null,
                onClick = {
                    PiTactile.tick(view)
                    val date = if (enableDate) (pickedDate?.let(LocalDate::parse) ?: dateState.selectedDateMillis?.let(A2uiDates::fromMillis)) else null
                    if (!last) {
                        pickedDate = date?.toString()
                        stage = 1
                    } else {
                        val time = if (enableTime) LocalTime.of(timeState.hour, timeState.minute) else null
                        onPicked(A2uiDates.write(date, time))
                    }
                },
            )
        }
    }
}
