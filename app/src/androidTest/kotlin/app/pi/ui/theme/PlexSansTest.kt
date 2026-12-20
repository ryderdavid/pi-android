package app.pi.ui.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlexSansTest {
    @get:Rule val rule = createComposeRule()

    @Test fun proportionalApostropheAcrossStreamingBoundary() {
        val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
        val layouts = mutableMapOf<FontWeight, TextLayoutResult>()
        val text = mutableStateOf("I’")
        rule.setContent {
            Column {
                weights.forEach { weight ->
                    BasicText(
                        text.value,
                        modifier = Modifier.testTag(weight.weight.toString()),
                        style = TextStyle(fontFamily = PiPlexSansFamily, fontWeight = weight, fontSize = 18.sp),
                        onTextLayout = { layouts[weight] = it },
                    )
                }
            }
        }
        for (sample in listOf("I’", "I’ll check · don't · 中文")) {
            rule.runOnIdle { text.value = sample }
            weights.forEach { weight ->
                rule.onNodeWithTag(weight.weight.toString()).assertTextEquals(sample)
                rule.runOnIdle {
                    val layout = layouts.getValue(weight)
                    val em = with(layout.layoutInput.density) { 18.sp.toPx() }
                    val advance = layout.getBoundingBox(1).width / em
                    assertTrue("$weight: $advance em", advance in 0.15f..0.45f)
                }
            }
        }
    }
}
