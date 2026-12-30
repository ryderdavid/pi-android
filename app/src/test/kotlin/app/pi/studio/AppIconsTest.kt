package app.pi.studio

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.pi.studio.icon.AppIcons
import app.pi.studio.icon.ThemeIcon
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pictures of the app icon belong to the themes (openspec app-icon-in-theme D5). */
class AppIconsTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "tools/octo-icon.py").exists() }
    private val colours = File(root, "tools/octo-icon-colours.json")
    private val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
    private fun Color.hex() = "#%06X".format(toArgb() and 0xFFFFFF)
    private fun line(t: ThemeIcon) = """{"id":"${t.id}","dark":${t.dark},"accent":"${t.palette.accent.hex()}","page":"${t.palette.pageBg.hex()}","text":"${t.palette.text.hex()}","card":"${t.palette.cardBg.hex()}"}"""

    /** After a change of a theme: OCTO_WRITE=1, then uv run tools/octo-icon.py. */
    @Test fun theColoursAreThoseOfTheThemes() {
        val now = AppIcons.all.joinToString(",\n", "[\n", "\n]\n") { line(it) }
        if (System.getenv("OCTO_WRITE") == "1") colours.writeText(now)
        assertEquals("a theme has changed: see the comment above", now, colours.readText())
    }
    @Test fun everyIconHasItsPlaceAndOneIsOn() {
        val places = Regex("""<activity-alias android:name="\.icon\.(\w+)"[^>]*android:icon="@mipmap/(\w+)" android:enabled="(\w+)"""").findAll(manifest).map { it.destructured.toList() }.toList()
        assertEquals(listOf(AppIcons.DEFAULT) + AppIcons.all.map { it.name }, places.map { it[0] })
        assertEquals(listOf(AppIcons.DEFAULT), places.filter { it[2] == "true" }.map { it[0] })
        for ((_, icon) in places) assertTrue(icon, File(root, "app/src/main/res/mipmap-anydpi-v26/$icon.xml").exists())
        assertEquals("only the aliases stand on the home screen", places.size, Regex("android.intent.category.LAUNCHER").findAll(manifest).count())
    }
    @Test fun aThemeGetsItsOwnIconAndAnyOtherTheNearest() {
        for (t in AppIcons.all) assertEquals(t.palette.accent, AppIcons.all.first { it.name == AppIcons.nearest(t.palette.accent, t.dark) }.palette.accent)
        assertEquals("GruvboxNight", AppIcons.nearest(Color(0xFFE8A050), dark = true))
        assertTrue(AppIcons.nearest(Color(0xFF1C708B), dark = false) == "SolarizedDay")
        assertTrue(AppIcons.nearest(Color(0xFF1C708B), dark = true).endsWith("Night"))
    }
}
