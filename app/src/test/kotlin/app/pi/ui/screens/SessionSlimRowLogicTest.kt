package app.pi.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The slim 2-line session row's content rules (openspec sessions-archive-and-chat-pin task 5.3, D9). */
class SessionSlimRowLogicTest {
    private val project = SlimRowProject("pi-android")
    private val scratch = SlimRowProject("Scratch", scratch = true)

    @Test fun slimRowAnatomyInFlatVsGroupedViews() {
        val flat = listOf(SlimRowContext.Recent, SlimRowContext.Pinned, SlimRowContext.Search, SlimRowContext.Archived)
        for (context in flat) {
            assertTrue(slimRowShowsProjectChip(context))
            val chips = slimRowChips(context, project, active = false, running = false)
            assertEquals("$context leads with the project chip", listOf(SlimRowChip.Project("pi-android", false)), chips)
        }
        // Trailing quick action: `…` everywhere, `×` (unpin) in Pinned.
        assertEquals(SlimRowTrailing.More, slimRowTrailing(SlimRowContext.Recent))
        assertEquals(SlimRowTrailing.More, slimRowTrailing(SlimRowContext.Search))
        assertEquals(SlimRowTrailing.More, slimRowTrailing(SlimRowContext.Archived))
        assertEquals(SlimRowTrailing.More, slimRowTrailing(SlimRowContext.ByProject))
        assertEquals(SlimRowTrailing.Unpin, slimRowTrailing(SlimRowContext.Pinned))

        // Line 2 order: project, Unavailable, Replying/Active, archive reason, fork.
        val full = slimRowChips(
            SlimRowContext.Search,
            project.copy(unavailable = true),
            active = true,
            running = false,
            archiveLabel = "Auto > 30d",
            forkLabel = "Fork",
        )
        assertEquals(
            listOf(
                SlimRowChip.Project("pi-android", false),
                SlimRowChip.Unavailable,
                SlimRowChip.Active,
                SlimRowChip.Archive("Auto > 30d"),
                SlimRowChip.Fork("Fork"),
            ),
            full,
        )
        // Replying wins over Active; Scratch keeps its flag for the lightbulb and warm tint.
        assertEquals(
            listOf(SlimRowChip.Project("Scratch", true), SlimRowChip.Replying),
            slimRowChips(SlimRowContext.Recent, scratch, active = true, running = true),
        )
        // Blank labels and a missing project add nothing.
        assertEquals(emptyList<SlimRowChip>(), slimRowChips(SlimRowContext.Recent, SlimRowProject(" "), false, false, "", " "))
        assertEquals(emptyList<SlimRowChip>(), slimRowChips(SlimRowContext.Search, null, false, false))
    }

    @Test fun noRedundantProjectChipInsideProjectFolders() {
        assertFalse(slimRowShowsProjectChip(SlimRowContext.ByProject))
        val chips = slimRowChips(
            SlimRowContext.ByProject,
            project.copy(unavailable = true),
            active = true,
            running = false,
            forkLabel = "From plan",
        )
        assertTrue(chips.none { it is SlimRowChip.Project || it is SlimRowChip.Unavailable })
        assertEquals(listOf(SlimRowChip.Active, SlimRowChip.Fork("From plan")), chips)
        // Same anatomy otherwise: an idle row under its folder has an empty chip line, not a different layout.
        assertEquals(emptyList<SlimRowChip>(), slimRowChips(SlimRowContext.ByProject, project, false, false))
    }

    @Test fun compactTabularAgeLabels() {
        val min = 60_000L
        assertEquals("now", slimAgeLabel(10_000, zh = false))
        assertEquals("now", slimAgeLabel(-5_000, zh = false))
        assertEquals("5m", slimAgeLabel(5 * min, zh = false))
        assertEquals("3h", slimAgeLabel(3 * 60 * min, zh = false))
        assertEquals("2d", slimAgeLabel(2 * ARCHIVE_DAY_MS, zh = false))
        assertEquals("1w", slimAgeLabel(8 * ARCHIVE_DAY_MS, zh = false))
        assertEquals("2mo", slimAgeLabel(65 * ARCHIVE_DAY_MS, zh = false))
        assertEquals("1y", slimAgeLabel(400 * ARCHIVE_DAY_MS, zh = false))
        assertEquals("刚刚", slimAgeLabel(10_000, zh = true))
        assertEquals("5分钟", slimAgeLabel(5 * min, zh = true))
        assertEquals("3小时", slimAgeLabel(3 * 60 * min, zh = true))
        assertEquals("2天", slimAgeLabel(2 * ARCHIVE_DAY_MS, zh = true))
        assertEquals("1周", slimAgeLabel(8 * ARCHIVE_DAY_MS, zh = true))
        assertEquals("2个月", slimAgeLabel(65 * ARCHIVE_DAY_MS, zh = true))
        assertEquals("1年", slimAgeLabel(400 * ARCHIVE_DAY_MS, zh = true))
    }

    @Test fun compactMessageCountAndForkLabels() {
        assertEquals("1 msg", slimMessageCountLabel(1, zh = false))
        assertEquals("12 msgs", slimMessageCountLabel(12, zh = false))
        assertEquals("0 msgs", slimMessageCountLabel(0, zh = false))
        assertEquals("12 条", slimMessageCountLabel(12, zh = true))
        assertEquals("From plan", slimForkLabel("plan", zh = false))
        assertEquals("自 plan", slimForkLabel("plan", zh = true))
        assertEquals("Fork", slimForkLabel("a much longer parent title", zh = false))
        assertEquals("分支", slimForkLabel("a much longer parent title", zh = true))
        assertNull(slimForkLabel(null, zh = false))
        assertNull(slimForkLabel("  ", zh = false))
    }
}
