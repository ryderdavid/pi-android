package app.pi.ui.theme

import android.content.res.Configuration
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** A fold or rotation must not bring back the platform's navigation-bar scrim or its icon colours. */
@RunWith(AndroidJUnit4::class)
class SystemBarsConfigurationTest {

    @Test
    fun configurationChangeKeepsPiBars() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.moveToState(Lifecycle.State.RESUMED)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            Thread.sleep(2_000)
            scenario.onActivity { activity ->
                val window = activity.window
                val decor = window.decorView
                val bars = WindowCompat.getInsetsController(window, decor)
                assertFalse("scrim before the change", window.isNavigationBarContrastEnforced)
                val current = Configuration(activity.resources.configuration)

                // The opposite of the current icons stands in for a Pi theme that differs from the system mode.
                val light = !bars.isAppearanceLightNavigationBars
                bars.isAppearanceLightNavigationBars = light
                bars.isAppearanceLightStatusBars = light

                decor.dispatchConfigurationChanged(
                    Configuration(current).apply {
                        screenWidthDp = current.screenHeightDp
                        screenHeightDp = current.screenWidthDp
                    },
                )

                assertFalse("scrim after the change", window.isNavigationBarContrastEnforced)
                assertEquals("navigation icons", light, bars.isAppearanceLightNavigationBars)
                assertEquals("status icons", light, bars.isAppearanceLightStatusBars)
            }
        }
    }
}
