package app.pi.studio

import android.content.Context
import android.content.ContextWrapper
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Leaving the assistant's chat behind as the place to start must not change who the owner works with. */
@RunWith(AndroidJUnit4::class)
class StudioStartTest {
    private val names = HashSet<String>()
    /** The app's own pairing is not touched. */
    private val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences("test.$name".also(names::add), mode)
    }
    private val his = StudioProfile("https://studio.example.ts.net", "a".repeat(64), "assistant")
    @Before @After fun empty() { StudioSettings(context); for (n in names) InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences(n, Context.MODE_PRIVATE).edit(commit = true) { clear() } }

    @Test fun whoWorksOnThePhoneGoesOnThere() {
        StudioSettings(context).run { selectRemote(his); selectLocal() }
        assertEquals(SCRATCH_WORKSPACE, StudioSettings(context).load()?.workspace)
        assertFalse(StudioSettings(context).remote)
        assertEquals("it is saved", SCRATCH_WORKSPACE, StudioSettings(context).load()?.workspace)
    }
    @Test fun whoWorksOnTheMacGoesOnThere() {
        StudioSettings(context).selectRemote(his)
        assertEquals(SCRATCH_WORKSPACE, StudioSettings(context).load()?.workspace)
        assertTrue(StudioSettings(context).remote)
    }
}
