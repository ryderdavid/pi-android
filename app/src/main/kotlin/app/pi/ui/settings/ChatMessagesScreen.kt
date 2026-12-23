package app.pi.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.PiLocale
import app.pi.i18n.tr
import app.pi.ui.PiTopBar
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.serialization.json.JsonPrimitive
import androidx.compose.foundation.layout.padding
import app.pi.ui.components.PiCardGroup
import app.pi.ui.screens.ArchivedFooterCounts
import app.pi.ui.screens.ArchivedSessionsStore
import app.pi.ui.screens.AUTO_ARCHIVE_OFF
import app.pi.ui.screens.autoArchiveDayChoices
import app.pi.ui.screens.autoArchiveDaysLabel
import app.pi.ui.screens.manageArchivedSupporting
import app.pi.ui.screens.manageArchivedTitle

/**
 * 现代「对话与消息」专页（100% 对齐 Pi 1.6.0 `AgentSession` / `SettingsManager`）：
 * - 消息队列：`steeringMode`、`followUpMode` 全部改为卡片内 1-tap 分段切换，实时同步至当前会话；
 * - 会话与树：`treeFilterMode` 内联 1-tap 快捷选择 + `app.sessions.resumeLast` 启动续接开关；
 * - 会话归档：自动归档旧会话阈值、保留已命名会话开关、「管理已归档（N）」入口（仅本机 SharedPreferences，
 *   见 openspec sessions-archive-and-chat-pin D5）；
 * - 图片处理：`images.autoResize` / `images.blockImages` 开关，屏蔽图片时给出温和醒目提示防止遗忘。
 *
 * @param archivedCounts the Sessions drawer's live `Archived` counts, for `Manage archived (N)`.
 * @param onManageArchived opens the drawer's Archived sheet; null hides that row.
 */
@Composable
internal fun ChatMessagesScreen(
    store: PiSettingsStore,
    freshness: Int,
    contentPadding: PaddingValues,
    onSettingWritten: (String) -> Unit,
    onBack: () -> Unit,
    highlightKey: String? = null,
    archivedCounts: ArchivedFooterCounts? = null,
    onManageArchived: (() -> Unit)? = null,
) {
    val palette = PiTheme.palette
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scrolled by remember(listState) {
        computedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    var explaining by remember { mutableStateOf<PiSetting?>(null) }
    var autoArchivePicker by remember { mutableStateOf(false) }

    // Local drawer state, loaded the first time this page is shown (never at cold start).
    LaunchedEffect(context) { ArchivedSessionsStore.ensureLoaded(context) }
    val autoArchiveDays = ArchivedSessionsStore.autoArchiveDays
    val autoArchiveKeepNamed = ArchivedSessionsStore.autoArchiveKeepNamed

    val byKey = remember(freshness, PiLocale.isZh) { PiSettingsCatalog.byKey }
    val steeringSetting = byKey["steeringMode"]
    val followUpSetting = byKey["followUpMode"]
    val treeFilterSetting = byKey["treeFilterMode"]
    val resumeLastSetting = byKey["app.sessions.resumeLast"]
    val autoResizeSetting = byKey["images.autoResize"]
    val blockImagesSetting = byKey["images.blockImages"]

    val steeringMode = remember(store, freshness) { steeringSetting?.textIn(store, "one-at-a-time") ?: "one-at-a-time" }
    val followUpMode = remember(store, freshness) { followUpSetting?.textIn(store, "one-at-a-time") ?: "one-at-a-time" }
    val treeFilterMode = remember(store, freshness) { treeFilterSetting?.textIn(store, "default") ?: "default" }
    val resumeLast = remember(store, freshness) { resumeLastSetting?.boolIn(store, true) ?: true }
    val autoResize = remember(store, freshness) { autoResizeSetting?.boolIn(store, true) ?: true }
    val blockImages = remember(store, freshness) { blockImagesSetting?.boolIn(store, false) ?: false }

    val paired = remember(context) { app.pi.studio.StudioSettings(context).paired }
    LaunchedEffect(highlightKey) {
        val targetIndex = when (highlightKey) {
            "steeringMode", "followUpMode" -> 0
            "treeFilterMode", "app.sessions.resumeLast" -> 1
            SESSION_ARCHIVE_SEARCH_KEY -> 2
            CHAT_NOTIFICATIONS_SEARCH_KEY -> if (paired) 3 else -1
            "images.autoResize", "images.blockImages" -> if (paired) 4 else 3
            else -> -1
        }
        if (targetIndex >= 0) listState.animateScrollToItem(targetIndex)
    }

    fun writeString(key: String, value: String) {
        store.write(key, JsonPrimitive(value))
        onSettingWritten(key)
    }

    fun writeBool(key: String, value: Boolean) {
        store.write(key, JsonPrimitive(value))
        onSettingWritten(key)
    }

    val deliveryChoices = remember(PiLocale.isZh) {
        listOf(
            "one-at-a-time" to tr("逐条送达", "One at a time"),
            "all" to tr("全部一起", "All at once"),
        )
    }
    val treeFilterChoices = remember(PiLocale.isZh) {
        listOf(
            "default" to tr("默认", "Default"),
            "no-tools" to tr("无工具", "No tools"),
            "user-only" to tr("仅用户", "User only"),
            "labeled-only" to tr("仅书签", "Labeled"),
            "all" to tr("全部", "All"),
        )
    }

    Column(Modifier.fillMaxSize().settingsPageTopInset(contentPadding)) {
        PiTopBar(
            title = tr("对话与消息", "Chat & Messages"),
            onBack = onBack,
            scrolled = scrolled,
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = contentPadding.calculateBottomPadding() + PiSpacing.scrollBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(PiSettingsMetrics.groupGap),
        ) {
            // 1. 消息队列送达方式（实时同步 AgentSession）
            item(key = "queue", contentType = "settings_section") {
                Column(verticalArrangement = Arrangement.spacedBy(PiSettingsMetrics.groupHeaderGap)) {
                    PiSettingsSectionHeader(tr("消息队列", "Message Queue"))
                    PiCardGroup(
                        modifier = Modifier.padding(horizontal = PiSettingsMetrics.pageHorizontal),
                    ) {
                        item(key = "steeringMode", contentPadding = PaddingValues(0.dp)) {
                            PiInlineSegmentRow(
                                title = steeringSetting?.title ?: tr("引导模式", "Steering Mode"),
                                description = tr(
                                    "回复流式输出途中继续发消息时，逐条插入还是合并一起送达。",
                                    "When sending messages mid-stream, deliver one at a time or all together.",
                                ),
                                options = deliveryChoices,
                                selected = steeringMode,
                                onSelect = { writeString("steeringMode", it) },
                                highlighted = highlightKey == "steeringMode",
                            )
                        }
                        item(key = "followUpMode", contentPadding = PaddingValues(0.dp)) {
                            PiInlineSegmentRow(
                                title = followUpSetting?.title ?: tr("后续模式", "Follow-up Mode"),
                                description = tr(
                                    "排队等待本轮结束的后续消息，按逐条还是合并方式送达。",
                                    "For messages queued until the turn ends, deliver one at a time or all at once.",
                                ),
                                options = deliveryChoices,
                                selected = followUpMode,
                                onSelect = { writeString("followUpMode", it) },
                                highlighted = highlightKey == "followUpMode",
                            )
                        }
                    }
                }
            }

            // 2. 会话树与启动行为
            item(key = "session-tree", contentType = "settings_section") {
                Column(verticalArrangement = Arrangement.spacedBy(PiSettingsMetrics.groupHeaderGap)) {
                    PiSettingsSectionHeader(tr("会话与分支树", "Sessions & Tree"))
                    PiCardGroup(
                        modifier = Modifier.padding(horizontal = PiSettingsMetrics.pageHorizontal),
                    ) {
                        item(key = "treeFilterMode", contentPadding = PaddingValues(0.dp)) {
                            val treeValueLabel = treeFilterChoices.firstOrNull { it.first == treeFilterMode }?.second ?: treeFilterMode
                            PiInlinePresetRow(
                                title = treeFilterSetting?.title ?: tr("会话树默认过滤", "Default Tree Filter"),
                                description = tr(
                                    "打开 /tree 时默认显示的节点范围，在树界面内仍可随时切换。",
                                    "Initial node filter when opening /tree; can be switched anytime inside the tree.",
                                ),
                                valueText = treeValueLabel,
                                presets = treeFilterChoices,
                                selected = treeFilterMode,
                                onSelect = { writeString("treeFilterMode", it) },
                                highlighted = highlightKey == "treeFilterMode",
                            )
                        }
                        if (resumeLastSetting != null) {
                            item(key = "resumeLast", contentPadding = PaddingValues(0.dp)) {
                                PiSettingRow(
                                    setting = resumeLastSetting,
                                    valueText = resumeLastSetting.display(resumeLastSetting.current(store)),
                                    checked = resumeLast,
                                    highlighted = highlightKey == "app.sessions.resumeLast",
                                    onToggle = { writeBool(resumeLastSetting.key, it) },
                                    onOpen = {},
                                    onExplainEffect = { explaining = resumeLastSetting },
                                )
                            }
                        }
                    }
                }
            }

            // 3. 会话归档（本机抽屉状态，不写 settings.json）
            item(key = "session-archive", contentType = "settings_section") {
                Column(verticalArrangement = Arrangement.spacedBy(PiSettingsMetrics.groupHeaderGap)) {
                    PiSettingsSectionHeader(tr("会话归档", "Session archive"))
                    PiCardGroup(
                        modifier = Modifier.padding(horizontal = PiSettingsMetrics.pageHorizontal),
                    ) {
                        item(key = "autoArchiveDays", contentPadding = PaddingValues(0.dp)) {
                            PiSettingsEntryRow(
                                title = tr("自动归档旧会话", "Auto-archive old sessions"),
                                supporting = tr(
                                    "超过这段时间没有活动的会话收进抽屉底部的「已归档」，不会删除。",
                                    "Sessions idle longer than this move to Archived at the bottom of the drawer. Nothing is deleted.",
                                ),
                                onClick = { autoArchivePicker = true },
                                trailingBadge = {
                                    Text(
                                        autoArchiveDaysLabel(autoArchiveDays),
                                        style = PiTheme.text.mono,
                                        color = if (autoArchiveDays == AUTO_ARCHIVE_OFF) palette.muted else palette.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                        item(key = "autoArchiveKeepNamed", contentPadding = PaddingValues(0.dp)) {
                            PiSettingsToggleRow(
                                title = tr("保留已命名会话", "Keep named sessions visible"),
                                supporting = if (autoArchiveDays == AUTO_ARCHIVE_OFF) {
                                    tr("自动归档开启后生效。", "Applies when auto-archive is on.")
                                } else {
                                    tr("命名过的会话不会被自动归档。", "Named sessions are never auto-archived.")
                                },
                                checked = autoArchiveKeepNamed,
                                enabled = autoArchiveDays != AUTO_ARCHIVE_OFF,
                                onCheckedChange = { ArchivedSessionsStore.setKeepNamed(context, it) },
                            )
                        }
                        if (onManageArchived != null) {
                            item(key = "manageArchived", contentPadding = PaddingValues(0.dp)) {
                                PiSettingsEntryRow(
                                    title = manageArchivedTitle(archivedCounts),
                                    supporting = manageArchivedSupporting(archivedCounts),
                                    onClick = onManageArchived,
                                )
                            }
                        }
                    }
                }
            }

            // 4. Notifications of chats on the Mac; nothing to set up without a pairing.
            if (paired) item(key = "chat-notifications", contentType = "settings_section") { ChatNotificationsSection() }

            // 5. 图片处理
            item(key = "images", contentType = "settings_section") {
                Column(verticalArrangement = Arrangement.spacedBy(PiSettingsMetrics.groupHeaderGap)) {
                    PiSettingsSectionHeader(tr("图片处理", "Images"))
                    PiCardGroup(
                        modifier = Modifier.padding(horizontal = PiSettingsMetrics.pageHorizontal),
                    ) {
                        if (autoResizeSetting != null) {
                            item(key = "images.autoResize", contentPadding = PaddingValues(0.dp)) {
                                PiSettingRow(
                                    setting = autoResizeSetting,
                                    valueText = autoResizeSetting.display(autoResizeSetting.current(store)),
                                    checked = autoResize,
                                    highlighted = highlightKey == "images.autoResize",
                                    enabled = !blockImages,
                                    onToggle = { writeBool(autoResizeSetting.key, it) },
                                    onOpen = {},
                                    onExplainEffect = { explaining = autoResizeSetting },
                                )
                            }
                        }
                        if (blockImagesSetting != null) {
                            item(key = "images.blockImages", contentPadding = PaddingValues(0.dp)) {
                                PiSettingRow(
                                    setting = blockImagesSetting,
                                    valueText = blockImagesSetting.display(blockImagesSetting.current(store)),
                                    checked = blockImages,
                                    highlighted = highlightKey == "images.blockImages",
                                    onToggle = { writeBool(blockImagesSetting.key, it) },
                                    onOpen = {},
                                    onExplainEffect = { explaining = blockImagesSetting },
                                )
                            }
                        }
                    }
                    AnimatedVisibility(visible = blockImages) {
                        PiInfoNote(
                            text = tr(
                                "已开启屏蔽图片：发送消息或 read 工具读取的图片不会传给模型。",
                                "Block Images is on: attached images and images read by tools will not be sent to providers.",
                            ),
                            tone = palette.warning,
                        )
                    }
                }
            }
        }
    }

    if (autoArchivePicker) {
        val choices = remember(PiLocale.isZh) { autoArchiveDayChoices() }
        PiOptionPickerSheet(
            title = tr("自动归档旧会话", "Auto-archive old sessions"),
            description = tr(
                "按最后活动时间计算，随时可改回关闭。当前打开、正在回复和置顶的会话不会被归档。",
                "Based on last activity; switch back to Off anytime. Open, replying and pinned sessions are never archived.",
            ),
            options = choices.map { (days, label) -> PiOption(wire = days.toString(), label = label) },
            currentWire = autoArchiveDays.toString(),
            allowCustom = false,
            onPick = { wire -> wire.toIntOrNull()?.let { ArchivedSessionsStore.setAutoArchiveDays(context, it) } },
            onDismiss = { autoArchivePicker = false },
        )
    }

    explaining?.let { setting ->
        PiEffectiveDialog(
            kind = setting.effective,
            settingTitle = setting.title,
            onDismiss = { explaining = null },
            onRunAction = null,
        )
    }
}
