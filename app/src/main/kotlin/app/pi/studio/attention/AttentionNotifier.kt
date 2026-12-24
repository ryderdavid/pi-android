package app.pi.studio.attention

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.pi.MainActivity
import app.pi.R
import app.pi.i18n.tr
import app.pi.studio.projectLabel

/** One notification per chat, replaced by the next and removed once the chat is dealt with (D7, D8). */
internal object AttentionNotifier {
    const val CHANNEL_NEEDS_YOU = "pi.chat.needs-you"
    const val CHANNEL_REPLIES = "pi.chat.replies"
    private const val ACTION = "app.pi.OPEN_CHAT"
    private const val ACTION_SESSIONS = "app.pi.OPEN_SESSIONS"
    private const val ID = 2001
    private const val BUNDLE_ID = 2000
    private const val TAG = "chat:"

    /** Creating a channel again only updates its name, so this also follows a language change. */
    fun createChannels(context: Context) {
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(listOf(
            NotificationChannelCompat.Builder(CHANNEL_NEEDS_YOU, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(tr("需要你处理", "Needs you"))
                .setDescription(tr("会话在等你回答，或已出错", "A chat is waiting for your answer, or failed")).build(),
            NotificationChannelCompat.Builder(CHANNEL_REPLIES, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(tr("新回复", "New replies"))
                .setDescription(tr("会话在你离开时完成了", "A chat finished while you were away")).build(),
        ))
    }

    fun title(kind: AttentionKind) = when (kind) {
        AttentionKind.Question, AttentionKind.Answer -> tr("需要你处理", "Needs you")
        AttentionKind.Failed -> tr("会话出错了", "Chat failed")
        AttentionKind.Done -> tr("新回复", "New reply")
    }

    fun raise(context: Context, chat: ChatAttention) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        createChannels(context)
        val open = PendingIntent.getActivity(
            context, chat.id.hashCode(),
            Intent(context, MainActivity::class.java).setAction(ACTION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("id", chat.id).putExtra("kind", chat.kind.wire).putExtra("at", chat.at).putExtra("name", chat.name)
                .putExtra("workspace", chat.workspaceId).putExtra("file", chat.sessionFile),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // An agent that speaks first has a reason to; an ordinary reply can wait quietly.
        val urgent = chat.kind != AttentionKind.Done || chat.unprompted
        val channel = if (urgent) CHANNEL_NEEDS_YOU else CHANNEL_REPLIES
        val name = chat.name ?: tr("未命名会话", "Untitled chat")
        fun builder() = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setGroup(channel)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setCategory(if (chat.kind == AttentionKind.Failed) NotificationCompat.CATEGORY_ERROR else NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(if (urgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
        val heading = if (chat.agent && chat.kind == AttentionKind.Done) tr("新消息", "New message") else title(chat.kind)
        val body = chat.text.ifBlank { heading }
        val notification = builder()
            .setContentTitle(name)
            .setContentText(body)
            .setSubText(if (chat.agent) heading else heading + " · " + projectLabel(chat.workspaceId))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            // Shown instead while the lock screen hides content.
            .setPublicVersion(builder().setContentTitle(heading).build())
            .build()
        try {
            manager.notify(TAG + chat.id, ID, notification)
            manager.notify(channel, BUNDLE_ID, bundle(context, channel))
        } catch (_: SecurityException) { /* permission withdrawn just now */ }
        // The chat may have moved from one kind to the other, leaving that bundle empty.
        dropEmptyBundles(context)
    }

    /**
     * What Android shows for several of a kind. Without one it makes its own, and a tap on that only
     * starts the app. Ours opens the Sessions drawer, where the same chats are on top.
     */
    private fun bundle(context: Context, channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(if (channel == CHANNEL_NEEDS_YOU) tr("需要你处理", "Needs you") else tr("新回复", "New replies"))
        .setContentIntent(PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(ACTION_SESSIONS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ))
        .setAutoCancel(true)
        .setGroup(channel)
        .setGroupSummary(true)
        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        .build()

    private fun dropEmptyBundles(context: Context, except: Set<String> = emptySet()) {
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        val active = runCatching { system.activeNotifications }.getOrNull().orEmpty()
        val used = active.filter { it.id == ID && it.tag !in except }.mapTo(HashSet()) { it.notification.group }
        for (n in active) if (n.id == BUNDLE_ID && n.tag !in used) system.cancel(n.tag, BUNDLE_ID)
    }

    /** Removes the notifications of chats not in [waiting], including those of an earlier app process. */
    fun withdraw(context: Context, waiting: Set<String>) {
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        val gone = HashSet<String>()
        for (n in runCatching { system.activeNotifications }.getOrNull().orEmpty()) {
            val tag = n.tag ?: continue
            if (n.id == ID && tag.startsWith(TAG) && tag.removePrefix(TAG) !in waiting) {
                system.cancel(tag, ID)
                gone += tag
            }
        }
        // Android lists a cancelled notification a moment longer, so say which ones are going.
        dropEmptyBundles(context, gone)
    }

    /** Whether a tapped bundle asks for the Sessions drawer; taken once, like [take]. */
    fun takeSessions(intent: Intent?): Boolean {
        if (intent?.action != ACTION_SESSIONS) return false
        intent.action = Intent.ACTION_MAIN
        return intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
    }

    /** The chat a tapped notification names, taken once: a relaunch from recents must not open it again. */
    fun take(intent: Intent?): ChatAttention? {
        if (intent?.action != ACTION) return null
        intent.action = Intent.ACTION_MAIN
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        return ChatAttention(
            id = intent.getStringExtra("id") ?: return null,
            kind = AttentionKind.entries.firstOrNull { it.wire == intent.getStringExtra("kind") } ?: AttentionKind.Done,
            at = intent.getLongExtra("at", 0L), name = intent.getStringExtra("name"), text = "",
            workspaceId = intent.getStringExtra("workspace") ?: return null,
            sessionFile = intent.getStringExtra("file") ?: return null,
        )
    }
}
