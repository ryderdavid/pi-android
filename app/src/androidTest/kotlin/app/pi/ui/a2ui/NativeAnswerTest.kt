package app.pi.ui.a2ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pi.ui.theme.PiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeAnswerTest {
    @get:Rule val rule = createComposeRule()

    @Test fun seededSliderUpdatesWhileHeldAndAfterRelease() {
        val body = """{"version":"1.0","createSurface":{"surfaceId":"answer-test","catalogId":"pi.chat/v1","components":[
          {"id":"root","component":"Element","name":"QuickView","version":1,"title":"Rotation","live":true,"child":"col"},
          {"id":"col","component":"Column","children":["out","in"]},
          {"id":"out","component":"Words","text":"{} degrees","calc":{"op":"div","args":[{"@path":"/ui/n"},4]}},
          {"id":"in","component":"Slider","label":"Minutes","min":0,"max":100,"steps":10,"value":{"@path":"/ui/n"}}
        ],"dataModel":{"ui":{"n":80}}}}""".replace("\n", "")
        rule.setContent { PiTheme(dark = true) { A2uiStandaloneFence(body, true, Modifier, interactive = true) } }
        rule.onNodeWithText("20 degrees").assertExists()
        val slider = rule.onNodeWithContentDescription("Minutes")
        slider.performTouchInput { down(center); moveTo(centerRight); moveTo(centerRight) }
        rule.onNodeWithText("25 degrees").assertExists()
        slider.performTouchInput { up() }
        rule.onNodeWithText("25 degrees").assertExists()
    }
}
