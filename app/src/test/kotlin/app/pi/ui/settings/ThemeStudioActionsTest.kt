package app.pi.ui.settings

import app.pi.ui.themeSyncsToEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** openspec fix-theme-studio-actions D2, D3. */
class ThemeStudioActionsTest {
    @Test fun theSaveActionNamesWhereTheThemeGoes() {
        assertEquals("Save & Apply", studioSaveLabel(pair = false, autoSwitch = false, dark = true))
        assertEquals("Save & Apply", studioSaveLabel(pair = false, autoSwitch = false, dark = false))
        assertEquals("Save as Night theme", studioSaveLabel(pair = false, autoSwitch = true, dark = true))
        assertEquals("Save as Day theme", studioSaveLabel(pair = false, autoSwitch = true, dark = false))
        assertEquals("Save Pair & Apply", studioSaveLabel(pair = true, autoSwitch = true, dark = true))
    }

    @Test fun aThemeIsSentOnlyToAnEngineOnThePhone() {
        assertTrue(themeSyncsToEngine(remoteEngine = false))
        assertFalse(themeSyncsToEngine(remoteEngine = true))
    }
}
