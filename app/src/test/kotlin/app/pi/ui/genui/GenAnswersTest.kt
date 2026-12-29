package app.pi.ui.genui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec yes-no-card D1 and D3. */
class GenAnswersTest {
    private fun option(label: String, detail: String? = null) = GenBlock.Choice.Option(label, detail)
    private fun ask(title: String) = GenBlock.Choice(title, false, listOf(option("Yes"), option("No")))
    private fun fence(title: String) =
        "Tests pass.\n\n```pi-ui\n{\"type\":\"choice\",\"title\":\"$title\",\"options\":[{\"label\":\"Yes\"},{\"label\":\"No\"}]}\n```"
    private fun agent(text: String) = GenTurn(false, text)
    private fun owner(text: String) = GenTurn(true, text)

    @Test fun onlyPlainYesAndNoGetTheTwoButtons() {
        assertTrue(ask("Push?").yesNo)
        assertTrue(GenBlock.Choice(null, false, listOf(option("是"), option("否"))).yesNo)
        assertFalse(ask("Push?").copy(multi = true).yesNo)
        assertFalse(GenBlock.Choice(null, false, listOf(option("Yes", "Today"), option("No"))).yesNo)
        assertFalse(GenBlock.Choice(null, false, listOf(option("Yes"), option("No"), option("Later"))).yesNo)
        assertFalse(GenBlock.Choice(null, false, listOf(option("Local"), option("Cloud"))).yesNo)
    }

    @Test fun aCardIsOpenUntilTheOwnerSaysAnything() {
        assertEquals(emptyMap<GenBlock.Choice, String>(), answeredChoices(sequenceOf(owner("go"), agent(fence("Push?")))))
        val turns = sequenceOf(agent(fence("Push?")), owner("Yes"), agent("Pushed."), agent(fence("Install?")), owner("what would change?"), owner("Yes"))
        assertEquals(mapOf(ask("Push?") to "Yes", ask("Install?") to "what would change?"), answeredChoices(turns))
    }

    @Test fun aQuestionAskedAgainIsOpenAgain() {
        assertEquals(emptyMap<GenBlock.Choice, String>(), answeredChoices(sequenceOf(agent(fence("Push?")), owner("No"), agent(fence("Push?")))))
    }

    @Test fun aCardWithOtherOptionsShowsWhatWasPicked() {
        val drinks = GenBlock.Choice("Drink?", true, listOf(option("Tea"), option("Tea, iced"), option("Coffee")))
        val body = "```pi-ui\n{\"type\":\"choice\",\"title\":\"Drink?\",\"multi\":true,\"options\":[{\"label\":\"Tea\"},{\"label\":\"Tea, iced\"},{\"label\":\"Coffee\"}]}\n```"
        assertEquals(mapOf(drinks to "Tea, Coffee"), answeredChoices(sequenceOf(agent(body), owner("Tea, Coffee"), owner("thanks"))))
        assertEquals(setOf(0, 2), drinks.pickedIn("Tea, Coffee"))
        assertEquals(setOf(1), drinks.pickedIn("Tea, iced"))
        assertEquals(setOf(0, 1, 2), drinks.pickedIn("Tea, Tea, iced, Coffee"))
        assertEquals(emptySet<Int>(), drinks.pickedIn("Teapot please"))
        assertEquals(emptySet<Int>(), drinks.copy(multi = false).pickedIn("Tea, Coffee"))
    }
}
