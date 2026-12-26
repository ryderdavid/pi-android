package app.pi.ui.genui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pi.protocol.a2ui.A2uiOutbound
import app.pi.ui.a2ui.A2uiRemoteImage
import app.pi.ui.a2ui.LocalA2uiEnv
import app.pi.ui.a2ui.LocalA2uiStore
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme

/**
 * An option chosen by its look (openspec draw-assistant-packages D9): its picture, its name, and the few words that
 * decide. The picture has its size before it is there. It loads by itself only when its address came from a tool.
 */
@Composable
internal fun GenPictureOption(label: String, detail: String?, fact: String?, image: String?, selected: Boolean, selection: Modifier, mark: @Composable () -> Unit) {
    val palette = PiTheme.palette
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(PiShapes.card).background(if (selected) palette.selectedBg else palette.pageBg)
            .border(if (selected) PiSpacing.hairline else PiSpacing.hairlineThin, if (selected) palette.accent else MaterialTheme.colorScheme.outlineVariant, PiShapes.card)
            .then(selection).padding(start = if (image == null) PiSpacing.cardPadding else 6.dp, end = PiSpacing.cardPadding, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(PiSpacing.cardPadding), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (image != null) A2uiRemoteImage(image, null, A2uiOutbound.autoLoads(image, toolUrls()), compact = true, Modifier.size(84.dp).clip(PiShapes.cardInner), quiet = true)
        Column(Modifier.weight(1f)) {
            Text(label, style = PiType.rowTitle.copy(fontWeight = FontWeight.SemiBold), color = palette.text)
            if (!detail.isNullOrBlank()) Text(detail, style = PiType.caption, color = palette.muted)
            if (!fact.isNullOrBlank()) Text(fact, style = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold), color = palette.accent)
        }
        mark()
    }
}

@Composable
private fun toolUrls(): Set<String> {
    LocalA2uiEnv.current?.let { return it.toolUrls }
    val handle = LocalA2uiStore.current ?: return emptySet()
    val view by remember(handle) { handle() }.view.collectAsStateWithLifecycle()
    return view.toolUrls
}
