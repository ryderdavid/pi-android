package app.pi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiCardGroup
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSheet
import app.pi.ui.components.PiSwitch
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * Long-press on the composer's bulb (openspec unify-chat-into-idea-mode, board 4 of
 * `docs/design/idea-mode/Idea.html`): what Idea mode does, its switch, and what it costs.
 */
@Composable
internal fun IdeaModeSheet(on: Boolean, onToggle: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val palette = PiTheme.palette
    PiSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PiSpacing.pageHorizontal)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.infoBg),
                    contentAlignment = Alignment.Center,
                ) {
                    PiIcon(PiIcons.Lightbulb, size = PiIconSize.Control, tint = palette.warning, contentDescription = null)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("创意模式", "Idea mode"), style = PiType.title, color = palette.text)
                    Text(
                        if (on) tr("本会话已开启", "On for this session") else tr("本会话已关闭", "Off for this session"),
                        style = PiType.caption,
                        color = palette.muted,
                    )
                }
                PiSwitch(checked = on, onCheckedChange = onToggle)
            }
            Text(
                tr(
                    "图示比文字更清楚时，Pi 会画出来：对比表、流程、图表、草图，以及可以直接作答的表单。读写文件、运行命令照常进行。",
                    "Pi draws when a picture explains it better: comparisons, flows, charts, sketches, and forms you can answer. It still reads, edits and runs things as usual.",
                ),
                style = PiTheme.text.prose,
                color = palette.text,
            )
            val facts = listOf(
                tr("在 Scratch 中默认开启", "On by default in Scratch") to
                    tr("项目文件夹里的新会话默认关闭。", "New sessions in a project folder start with it off."),
                tr("每轮约多 5k 个令牌", "About 5k tokens per turn") to
                    tr("开启时，说明会加进系统提示；切换后的第一轮不命中提示缓存。", "While on, the instructions are added to the system prompt; the first turn after a switch misses the prompt cache."),
            )
            PiCardGroup {
                facts.forEach { (title, detail) -> item { IdeaFact(title, detail) } }
            }
        }
    }
}

@Composable
private fun IdeaFact(title: String, detail: String) {
    val palette = PiTheme.palette
    Text(title, style = PiType.rowTitle, color = palette.text)
    Text(detail, style = PiTheme.text.meta, color = palette.muted)
}
