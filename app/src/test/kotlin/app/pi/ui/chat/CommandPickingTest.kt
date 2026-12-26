package app.pi.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** openspec composer-slash-key. */
class CommandPickingTest {
    private fun command(name: String, source: PiCommandSource = PiCommandSource.Extension, hint: String? = null, description: String? = null) =
        PiSlashCommand(name, description, source, null, ChatAction.Prompt, argumentHint = hint)
    private fun pick(command: PiSlashCommand, draft: String, start: Int, end: Int = start) = typedByPicking(command, draft, start, end)

    @Test fun typingReplacesTheSelectionInEitherDirection() {
        assertEquals(TypedText("read @ now", 6), typeAt("read  now", 5, 5, "@"))
        assertEquals(TypedText("either @", 8), typeAt("either or", 9, 7, "@"))
        assertEquals(TypedText("ab@", 3), typeAt("ab", 40, 50, "@"))
    }

    @Test fun anEmptyBoxRunsACommandOrWaitsForItsArguments() {
        assertNull(pick(command("goal"), "", 0))
        assertEquals(TypedText("/review ", 8), pick(command("review", hint = "<path>"), " ", 1))
    }

    @Test fun inATextTheCommandIsTypedAtTheCursor() {
        val goal = command("goal")
        assertEquals(TypedText("/goal all tests pass", 6), pick(goal, "all tests pass", 0))
        assertEquals(TypedText("look in src /goal for it", 18), pick(goal, "look in src for it", 11))
        assertEquals(TypedText("look in /goal src", 14), pick(goal, "look in src", 8))
        assertEquals(TypedText("done /goal ", 11), pick(goal, "done", 4))
        assertEquals(TypedText("use /goal here", 10), pick(goal, "use this here", 4, 8))
    }

    @Test fun theAppsOwnCommandsNeverBecomeText() {
        assertNull(pick(command("model", PiCommandSource.Builtin), "my draft", 3))
    }

    @Test fun enterTakesTheClosestName() {
        val all = listOf(
            command("export", PiCommandSource.Builtin, description = "Save the goal"), command("goal-old"), command("goal"), command("my-goal", PiCommandSource.Skill),
        )
        assertEquals("goal", closestCommand(all, "/Goal ")!!.name)
        assertEquals("goal-old", closestCommand(all, "go")!!.name)
        assertEquals("my-goal", closestCommand(all, "my")!!.name)
        assertEquals("export", closestCommand(all, "save")!!.name)
        assertNull(closestCommand(all, "zzz"))
        assertNull(closestCommand(all, " "))
    }
}
