package app.pi.studio.agent

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import app.pi.i18n.tr
import app.pi.ui.theme.PiTheme
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AboutYouTest {
    @get:Rule val rule = createComposeRule()
    private val calls = mutableListOf<JsonObject>()
    private fun show(state: AboutState) = rule.setContent {
        PiTheme { AboutContent(state, false, null, { calls.add(buildJsonObject { put("pick", true) }) }) { calls.add(it) } }
    }

    @Test fun onlyReviewedIdsLeave() {
        val c = ProfileClaim("c1", "Enjoys sailing", "interest", "observed", "unknown", "low", "recent")
        show(AboutState(status = "review", count = 2, claims = listOf(c, c.copy(id = "c2"))))
        rule.onNodeWithText(tr("保存所选（0）", "Save selected (0)")).assertIsNotEnabled()
        rule.onNodeWithTag("review-c1").performScrollTo().performClick()
        rule.onNodeWithText(tr("保存所选（1）", "Save selected (1)")).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(JsonArray(listOf(JsonPrimitive("c1"))), calls.single()["ids"]) }
    }

    @Test fun pickAndIndependentScope() {
        show(AboutState(available = true, model = "Sample/Local"))
        rule.onNodeWithTag("about-import").performClick()
        rule.onNodeWithTag("about-research").performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(JsonPrimitive(true), calls.first()["pick"])
            assertEquals(JsonPrimitive("research"), calls.last()["scope"])
            assertEquals(JsonPrimitive(true), calls.last()["on"])
        }
    }

    @Test fun addWithoutImport() {
        show(AboutState())
        rule.onNodeWithText(tr("自己添加", "Add in your own words")).performScrollTo().performClick()
        rule.onNodeWithTag("about-words").performScrollTo()
        rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("about-words"))).performTextInput("A new preference")
        rule.onNodeWithText(tr("保存", "Save")).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(JsonPrimitive("A new preference"), calls.single()["text"]) }
    }
}
