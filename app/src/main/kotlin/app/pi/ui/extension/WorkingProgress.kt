package app.pi.ui.extension

import kotlin.math.roundToInt

/**
 * Parsed determinate progress extracted from an extension working message
 * (e.g. `Loading Qwen3.6 35B… 48%` or `Prefilling prompt… 64% (3.2k cached · 950 new)`).
 */
internal data class WorkingProgress(
    /** Clamped progress fraction in `0f..1f`. */
    val fraction: Float,
    /** Right-aligned tabular percentage label (e.g. `48%`). */
    val percentLabel: String,
    /** Original message with the inline percentage token stripped so it is not duplicated. */
    val cleanMessage: String,
)

private val ANSI_ESCAPE_RE = Regex("\u001B\\[[0-9;]*[A-Za-z]")
private val PAREN_PERCENT_RE = Regex("\\(\\s*([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*\\)")
private val BARE_PERCENT_RE = Regex("(?<![0-9.])([0-9]+(?:\\.[0-9]+)?)\\s*%")
private val MULTI_SPACE_RE = Regex("\\s{2,}")

/**
 * Extracts a 0..100 percentage from [message] when present, returning `null` for plain
 * indeterminate messages so [ExtensionWorkingStrip] falls back to the standard spinner pill.
 */
internal fun parseWorkingProgress(message: String?): WorkingProgress? {
    val raw = message?.takeIf { it.isNotBlank() } ?: return null
    val plain = ANSI_ESCAPE_RE.replace(raw, "")
    val match = PAREN_PERCENT_RE.find(plain) ?: BARE_PERCENT_RE.find(plain) ?: return null
    val parsed = match.groupValues[1].toFloatOrNull() ?: return null
    if (!parsed.isFinite()) return null

    val clampedPct = parsed.coerceIn(0f, 100f)
    val fraction = clampedPct / 100f
    val percentLabel = "${clampedPct.roundToInt()}%"

    val stripped = (plain.substring(0, match.range.first) + " " + plain.substring(match.range.last + 1))
        .replace(MULTI_SPACE_RE, " ")
        .replace(" · )", ")")
        .replace("( ", "(")
        .replace(" )", ")")
        .trim()
        .trimEnd(':', '-', '·')
        .trim()

    return WorkingProgress(
        fraction = fraction,
        percentLabel = percentLabel,
        cleanMessage = stripped,
    )
}
