package app.pi.studio.icon

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.pi.ui.theme.PiContrast
import app.pi.ui.theme.PiPalette
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiThemeStudio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One of the pictures that come with the app: the octopus in the colours of a built-in theme. [name] is that of its alias in the manifest. */
internal data class ThemeIcon(val id: String, val dark: Boolean, val palette: PiPalette) {
    val name = id.split('-').joinToString("") { it.replaceFirstChar(Char::uppercase) } + if (dark) "Night" else "Day"
}

/**
 * The app icon on the home screen (openspec app-icon-in-theme). A launcher shows only pictures from the package, each under an activity-alias
 * of its own, of which exactly one is on.
 */
internal object AppIcons {
    const val SETTING = "app.appearance.appIcon"
    const val PI = "pi"
    const val OCTO = "octo"
    /** The alias that is on after an install. */
    const val DEFAULT = "Pi"
    private const val PACKAGE = "app.pi.icon."

    fun choice(raw: String?) = if (raw == OCTO) OCTO else PI

    /** The themes of tools/octo-icon-colours.json, which AppIconsTest checks. */
    val all: List<ThemeIcon> by lazy {
        listOf(false, true).map { ThemeIcon("plain", it, if (it) PiPalette.Dark else PiPalette.Light) } +
            PiThemeStudio.masterPresets.flatMap { p -> listOf(false, true).map { ThemeIcon(p.id, it, PiThemeStudio.synthesize(p.canvasFor(it), p.accentHue, p.monochrome, p.mood)) } }
    }

    /** The picture for a theme: its own, or the one of the same brightness whose accent colour is nearest. */
    fun nearest(accent: Color, dark: Boolean): String = all.filter { it.dark == dark }.minBy { PiContrast.distance(it.palette.accent, accent) }.name

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val one = Mutex()

    /** The icons that Android has on: one, unless a switch was cut off in the middle. */
    fun on(context: Context): List<String> = context.packageManager
        .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0).map { it.activityInfo.name.removePrefix(PACKAGE) }

    /** Puts [name] on the home screen, if something else is there. It is on before the old one goes, so that there is always one. */
    suspend fun put(context: Context, name: String): Boolean = one.withLock {
        val now = runCatching { on(context) }.getOrDefault(emptyList())
        if (now == listOf(name)) return@withLock false
        fun set(n: String, state: Int) = context.packageManager.setComponentEnabledSetting(ComponentName(context, PACKAGE + n), state, PackageManager.DONT_KILL_APP)
        runCatching {
            set(name, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            for (old in now - name) set(old, PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }.isSuccess
    }

    /**
     * The icon follows when the owner leaves the app: he does not see it before, and trying several themes switches once. [choice] is null until
     * the settings are read.
     */
    @Composable
    fun Follow(choice: String?) {
        val context = LocalContext.current.applicationContext
        val palette = PiTheme.palette; val dark = PiTheme.isDark
        val wanted by rememberUpdatedState(choice?.let { c -> { if (c == OCTO) nearest(palette.accent, dark) else DEFAULT } })
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { wanted?.let { name -> scope.launch { put(context, name()) } } }
    }
}
