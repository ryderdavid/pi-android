package app.pi.studio

import android.content.Intent
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import app.pi.studio.icon.AppIcons
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The icon on the home screen follows when the app is left (openspec app-icon-in-theme). `-e keep yes` leaves the octopus there, to look at. */
@RunWith(AndroidJUnit4::class)
class AppIconSwitchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var dark by mutableStateOf(true)
    private var choice by mutableStateOf<String?>(null)

    @After fun back() {
        if (InstrumentationRegistry.getArguments().getString("keep") == "yes") return
        // The window closes after this and would put the last choice there once more.
        rule.runOnUiThread { choice = AppIcons.PI }; rule.waitForIdle()
        runBlocking { AppIcons.put(context, AppIcons.DEFAULT) }
    }

    private fun leave(expected: String) {
        rule.waitForIdle()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        val until = System.currentTimeMillis() + 5_000
        while (AppIcons.on(context) != listOf(expected) && System.currentTimeMillis() < until) Thread.sleep(50)
        assertEquals(listOf(expected), AppIcons.on(context))
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    @Test fun theIconFollowsWhenTheAppIsLeft() {
        runBlocking { AppIcons.put(context, AppIcons.DEFAULT) }
        val process = Process.myPid()
        rule.setContent { OwnersTheme(dark) { AppIcons.Follow(choice) } }
        leave(AppIcons.DEFAULT) // The settings are not read yet: nothing changes.
        rule.runOnIdle { choice = AppIcons.OCTO }; rule.waitForIdle()
        assertEquals("not before he leaves", listOf(AppIcons.DEFAULT), AppIcons.on(context))
        leave("SolarizedNight")
        rule.runOnIdle { dark = false }; leave("SolarizedDay")
        assertFalse("right already", runBlocking { AppIcons.put(context, "SolarizedDay") })
        rule.runOnIdle { choice = AppIcons.PI }; leave(AppIcons.DEFAULT)
        rule.runOnIdle { choice = AppIcons.OCTO; dark = true }; leave("SolarizedNight")
        assertEquals("the app goes on", process, Process.myPid())
        // What names the activity itself still finds it: notifications, scripts and shares.
        val packages = context.packageManager
        assertEquals(MainActivity::class.java.name, packages.resolveActivity(Intent(context, MainActivity::class.java), 0)?.activityInfo?.name)
        assertTrue(packages.queryIntentActivities(Intent(Intent.ACTION_SEND).setType("image/png").setPackage(context.packageName), 0).any { it.activityInfo.name == MainActivity::class.java.name })
        assertEquals("app.pi.icon.SolarizedNight", packages.getLaunchIntentForPackage(context.packageName)?.component?.className)
    }
}
