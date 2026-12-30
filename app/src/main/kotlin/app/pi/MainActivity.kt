package app.pi

import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import app.pi.bridge.PiLocationPermissionBridge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import app.pi.i18n.LocalPiResources
import app.pi.i18n.PiLocale
import app.pi.ui.PiMemoryTrimmer
import app.pi.studio.LocalAppIcon
import app.pi.studio.StudioRoot
import app.pi.studio.icon.AppIcons
import app.pi.ui.PiSessionViewModel
import app.pi.ui.render.PiRichBlockHeightCache
import app.pi.ui.render.RowHeightCache
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.PiUiScale
import app.pi.ui.theme.ProvidePiBaseScaleSource
import app.pi.ui.theme.ProvidePiUiScale
import app.pi.ui.theme.applyPiSystemBars

class MainActivity : ComponentActivity() {

    private var pendingLocationPermissionCallback: ((Map<String, Boolean>) -> Unit)? = null
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val cb = pendingLocationPermissionCallback
        pendingLocationPermissionCallback = null
        cb?.invoke(grants)
    }

    override fun onStart() {
        super.onStart()
        ViewModelProvider(this)[PiSessionViewModel::class.java].ensureKeepAliveRunning()
    }

    override fun onDestroy() {
        PiLocationPermissionBridge.detach()
        pendingLocationPermissionCallback = null
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        PiMemoryTrimmer.onTrimMemory(level)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val session = ViewModelProvider(this)[PiSessionViewModel::class.java]
        dispatchNotificationTap(intent, session)
        dispatchShareIntent(intent, session)
    }

    private fun dispatchNotificationTap(intent: Intent?, session: PiSessionViewModel) {
        val chat = app.pi.studio.attention.AttentionNotifier.take(intent)
        if (chat != null) app.pi.studio.attention.StudioAttention.opening = chat
        else if (app.pi.studio.attention.AttentionNotifier.takeSessions(intent)) session.requestNav(app.pi.ui.NavRequest.SessionList)
    }

    private fun dispatchShareIntent(intent: Intent?, session: PiSessionViewModel) {
        if (intent == null) return
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val uris = LinkedHashSet<Uri>()
        if (action == Intent.ACTION_SEND) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { uris.add(it) }
        } else {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.forEach { if (it != null) uris.add(it) }
        }
        // ClipData fallback (modern Android shares often place URIs in ClipData).
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uris.add(it) }
            }
        }
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        val extraText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        val combinedText = when {
            subject.isNotEmpty() && extraText.isNotEmpty() && !extraText.contains(subject) -> "$subject\n$extraText"
            extraText.isNotEmpty() -> extraText
            subject.isNotEmpty() -> subject
            else -> null
        }

        if (combinedText != null || uris.isNotEmpty()) {
            session.enqueueIncomingShare(combinedText, uris.toList())
        }
        // Clear action so configuration changes or relaunch from recents never replay this share.
        intent.action = Intent.ACTION_MAIN
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemNight = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        applyPiSystemBars(window, dark = systemNight == Configuration.UI_MODE_NIGHT_YES)

        PiLocationPermissionBridge.attach { permissions, onResult ->
            if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                return@attach false
            }
            pendingLocationPermissionCallback = onResult
            locationPermissionLauncher.launch(permissions)
            true
        }

        // 在 Compose 首次组合前即触发引擎冷启动（`boot()` 有幂等守卫，PiRoot 重复调用为零开销），
        // 让引擎进程拉起与首帧 UI 布局完全并行。
        val session = ViewModelProvider(this)[PiSessionViewModel::class.java]
        session.boot()
        if (savedInstanceState == null) {
            dispatchNotificationTap(intent, session)
            dispatchShareIntent(intent, session)
        }

        setContent {
            // isSystemInDarkTheme() is @Composable, so it has to be read in the
            // composition. It is only an input to the theme resolution: pi's
            // `theme` setting may name one theme ("dark", "my-theme") or the
            // automatic pair "lightTheme/darkTheme", and the pair is resolved
            // against this value — the same job `resolveThemeSetting` does for
            // pi's own terminal background detection (`theme.ts:597-608`).
            val systemDark = isSystemInDarkTheme()
            val theme by session.theme.collectAsStateWithLifecycle()
            // 仅订阅 typographyProfile：避免流式输出每 token / 1Hz 工具计时都触发整个 MainActivity 根重组。
            val typographyProfile by remember(session) {
                session.state.map { it.prefs.typographyProfile }.distinctUntilChanged()
            }.collectAsStateWithLifecycle(initialValue = session.state.value.prefs.typographyProfile)

            val appIcon by remember(session) { session.state.map { it.prefs.appIcon }.distinctUntilChanged() }.collectAsStateWithLifecycle(initialValue = null)

            LaunchedEffect(systemDark) { session.startUiPreferences(systemDark) }

            // The system bars follow pi's theme, not the platform's day/night mode.
            LaunchedEffect(theme.dark) { applyPiSystemBars(window, theme.dark) }

            // The palette is the resolved pi theme, not two hand-written
            // constants: a theme file the user tuned on their desktop changes
            // this app as well, which is the stated intent of `PiPalette.kt`.
            //
            // The window's own ground is re-pointed at that palette's page colour
            // here. `res/values/colors.xml` (day) and `res/values-night/colors.xml`
            // (night) can only carry the *system* polarity's page, because at the
            // moment the starting window is drawn nothing has read pi's `theme`
            // setting yet. Once it has been resolved, a pi theme pinned to the
            // opposite polarity would otherwise leave the window ground on the
            // wrong side of the hand-over for every later frame the system draws
            // (a resize, an activity recreate). The colour is opaque, so this
            // cannot leak a previous frame through.
            LaunchedEffect(theme.palette.pageBg) {
                window.setBackgroundDrawable(ColorDrawable(theme.palette.pageBg.toArgb()))
            }

            val activeLanguage = PiLocale.language
            val localizedResources = remember(activeLanguage, PiLocale.isZh) {
                PiLocale.localizedResources(this@MainActivity, activeLanguage)
            }
            val uiScalePercent = PiUiScale.scalePercent
            var initialScaleObserved by remember { mutableStateOf(false) }
            LaunchedEffect(uiScalePercent) {
                if (initialScaleObserved) {
                    RowHeightCache.shared.clear()
                    PiRichBlockHeightCache.clear()
                } else {
                    initialScaleObserved = true
                }
            }

            ProvidePiBaseScaleSource {
                ProvidePiUiScale(uiScalePercent) {
                    CompositionLocalProvider(LocalPiResources provides localizedResources) {
                        PiTheme(
                            dark = theme.dark,
                            palette = theme.palette,
                            // `app.appearance.typography` / `.lineHeight` / `.fontSize`, resolved
                            // once in `readPrefs`. It replaced the bare `fontScaleDelta`: the same
                            // offset is inside the profile, together with the preset's sizes, gaps,
                            // headings and radii.
                            typographyProfile = typographyProfile,
                        ) {
                            AppIcons.Follow(appIcon)
                            CompositionLocalProvider(LocalAppIcon provides (appIcon ?: AppIcons.PI)) { StudioRoot() }
                        }
                    }
                }
            }
        }
    }
}
