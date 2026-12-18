package app.pi.studio

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import java.io.File

/** Opt-in device check. Pairing material is read once from the app's own files
 * directory and never passed through test arguments, logcat or screenshots. */
@RunWith(AndroidJUnit4::class)
class StudioPairingTest {
    @Test fun pairWithStudio() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val input = File(context.filesDir, "studio-test-input")
        assumeTrue(input.isFile)
        val lines = try { input.readLines() } finally { check(input.delete()) }
        require(lines.size == 3)
        val profile = StudioProfile(lines[0], lines[1], lines[2])
        val settings = StudioSettings(context)
        val api = profile.api()
        assertTrue(api.workspaces().any { it.id == profile.workspace })
        settings.selectRemote(profile)
        assertTrue(settings.remote)
        val recovered = checkNotNull(StudioSettings(context).load())
        assertEquals(profile.workspace, recovered.workspace)
        assertTrue(recovered.api().health().containsKey("piVersion"))
    }
}
