package app.pi.ui.settings

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.pi.i18n.tr
import app.pi.studio.attention.AttentionNotifier
import app.pi.ui.components.PiCardGroup
import app.pi.ui.theme.PiTheme

internal const val CHAT_NOTIFICATIONS_SEARCH_KEY = "chat:notifications"

private fun Context.open(vararg intents: Intent) {
    for (intent in intents) try { return startActivity(intent) } catch (_: ActivityNotFoundException) { }
}

/** Notifications of Mac chats (openspec chat-attention D8). Android's own pages hold the switches. */
@SuppressLint("BatteryLife") // Installed privately. The connection to the Mac has no push service to fall back on.
@Composable
internal fun ChatNotificationsSection() {
    val context = LocalContext.current
    // Both answers change outside the app, so they are read again on every return.
    var visit by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { visit++ }
    val allowed = remember(visit) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val unrestricted = remember(visit) {
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
    Column(verticalArrangement = Arrangement.spacedBy(PiSettingsMetrics.groupHeaderGap)) {
        PiSettingsSectionHeader(tr("通知", "Notifications"))
        PiCardGroup(modifier = Modifier.padding(horizontal = PiSettingsMetrics.pageHorizontal)) {
            item(key = "chatNotifications", contentPadding = PaddingValues(0.dp)) {
                PiSettingsEntryRow(
                    title = tr("会话通知", "Chat notifications"),
                    supporting = tr(
                        "电脑上的会话需要你、出错或完成时通知。每种都可单独设置声音或关闭。",
                        "When a chat on your computer needs you, fails or finishes. Each kind has its own sound and switch.",
                    ),
                    onClick = {
                        AttentionNotifier.createChannels(context)
                        context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    },
                    trailingBadge = { Value(allowed, tr("已开启", "On"), tr("已关闭", "Off")) },
                )
            }
            item(key = "chatNotificationsBattery", contentPadding = PaddingValues(0.dp)) {
                PiSettingsEntryRow(
                    title = tr("及时送达", "Deliver on time"),
                    supporting = if (unrestricted) {
                        tr("手机闲置时也会保持与电脑的连接。", "The connection to your computer stays up while the phone is idle.")
                    } else {
                        tr("手机闲置时通知可能延迟。点按以允许后台连接。", "Notifications can be late while the phone is idle. Tap to allow the connection in the background.")
                    },
                    onClick = {
                        val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        if (unrestricted) context.open(list)
                        else context.open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + context.packageName)), list)
                    },
                    trailingBadge = { Value(unrestricted, tr("已允许", "Allowed"), tr("未允许", "Not allowed")) },
                )
            }
        }
    }
}

@Composable
private fun Value(on: Boolean, yes: String, no: String) {
    Text(if (on) yes else no, style = PiTheme.text.meta, color = if (on) PiTheme.palette.accent else PiTheme.palette.muted, maxLines = 1)
}
