package app.pi.studio.jobs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pi.ui.genui.GenBlock
import app.pi.ui.genui.GenStepsBlock
import app.pi.ui.theme.PiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StepAlignmentTest {
    @get:Rule val rule = createComposeRule()

    @Test fun firstLineCenterSurvivesWrappingAndDetail() {
        val scale = mutableFloatStateOf(1f)
        val label = "Profile and import tests with a long label"
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue)) {
                PiTheme(dark = false) {
                    Column(Modifier.width(220.dp)) {
                        Step(label, "0:01", done = true, failed = false)
                        GenStepsBlock(GenBlock.Steps(null, listOf(
                            GenBlock.Steps.Item("Chat", GenBlock.Steps.State.Done, "Extra detail below"),
                        )), Modifier)
                        androidx.compose.material3.Text("Profile", style = app.pi.ui.components.PiType.body)
                    }
                }
            }
        }
        for (size in listOf(1f, 1.5f)) {
            rule.runOnIdle { scale.floatValue = size }
            fun bounds(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val single = bounds("Profile")
            val wrapped = bounds(label)
            check(wrapped.height > single.height)
            val center = wrapped.top + single.height / 2
            assertEquals(center, rule.onNodeWithTag("job-step-marker").fetchSemanticsNode().boundsInRoot.center.y, 1.5f)
            assertEquals(center, bounds("0:01").center.y, 1.5f)
            val icon = rule.onNodeWithContentDescription("done", useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(bounds("Chat").center.y, icon.boundsInRoot.center.y, 1.5f)
        }
    }
}
