package app.pi.studio.agent

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.PiImage
import app.pi.remote.StudioApi
import app.pi.ui.StagedFile
import app.pi.ui.blocks.PiImageViewer
import app.pi.ui.blocks.decodePiImageFile
import app.pi.ui.chat.inferImageMime
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcon
import app.pi.ui.components.PiIconSize
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiType
import app.pi.ui.components.PiComposerAttachButton
import app.pi.ui.components.piClickable
import app.pi.ui.screens.AttachmentBudget
import app.pi.ui.screens.AttachmentPickerSheet
import app.pi.ui.screens.AttachmentStrip
import app.pi.ui.screens.AttachmentTile
import app.pi.ui.screens.StagedFileChip
import app.pi.ui.screens.compressAttachment
import app.pi.ui.screens.displayNameOf
import app.pi.ui.screens.readBounded
import app.pi.ui.screens.sizeOf
import app.pi.ui.theme.PiMotion
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Files for the assistant (openspec assistant-attachments): choosing them, and how they look before and after sending.

/** Small copies of what was attached, as the Mac makes them. */
internal object AgentPreviews {
    private fun folder(context: Context) = File(context.cacheDir, "agent-files")
    /** Loads the picture once. Null: the Mac has none, or is not there. */
    suspend fun preview(context: Context, api: StudioApi?, id: String): File? = withContext(Dispatchers.IO) {
        if (!Regex("[0-9a-f-]{1,64}").matches(id)) return@withContext null
        val file = File(folder(context), "$id.jpg")
        if (file.exists()) return@withContext file
        try {
            val bytes = api?.uploadPreview(id) ?: return@withContext null
            file.parentFile?.mkdirs()
            val part = File(file.parentFile, "$id.${UUID.randomUUID()}")
            part.writeBytes(bytes)
            file.takeIf { part.renameTo(it) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }
    fun forget(context: Context) { folder(context).deleteRecursively() }
}

/** Opens the same sheet as in every other chat. What is chosen goes to the Mac at once. */
@Composable
internal fun rememberAgentAttach(): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    fun take(uris: List<Uri>) { scope.launch { for (uri in uris) attach(context, uri) } }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(AgentStore.MAX_FILES)) { take(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { take(it) }
    if (open) {
        val copied = remember { copiedPicture(context) }
        AttachmentPickerSheet(
            hasClipboardImage = copied != null, stagedCount = AgentStore.staged.size, maxPerMessage = null,
            onPickPhotos = { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            onPickFiles = { files.launch(arrayOf("*/*")) },
            onPasteClipboardImage = { copiedPicture(context)?.let { take(listOf(it)) } },
            onInsertMention = null, onDismiss = { open = false },
        )
    }
    return { open = true }
}

private fun copiedPicture(context: Context): Uri? {
    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip ?: return null
    return (0 until clip.itemCount).firstNotNullOfOrNull { i -> clip.getItemAt(i)?.uri?.takeIf { context.contentResolver.getType(it).orEmpty().startsWith("image/") } }
}

/** The file as it is. Only a picture in a format no model reads, such as HEIC, is turned into one that they do. */
internal suspend fun attach(context: Context, uri: Uri) {
    val resolver = context.contentResolver
    val (name, size) = withContext(Dispatchers.IO) { displayNameOf(context, uri) to sizeOf(context, uri) }
    val mime = inferImageMime(resolver.getType(uri), name)
    val readable = if (mime == null || AttachmentBudget.piInlineSupported(mime)) null else withContext(Dispatchers.IO) {
        runCatching {
            resolver.openInputStream(uri)?.use { readBounded(it, AttachmentBudget.MAX_PICKED_IMAGE_BYTES) }
                ?.takeIf { it.size <= AttachmentBudget.MAX_PICKED_IMAGE_BYTES }?.let { compressAttachment(it, mime, AttachmentBudget.limitsFor(null), true) }
        }.getOrNull()
    }
    if (readable == null) return AgentStore.attach(name ?: mime?.let { "image." + it.substringAfter('/').replace("jpeg", "jpg") } ?: "attachment", size) { resolver.openInputStream(uri) }
    val bytes = Base64.decode(readable.base64, Base64.DEFAULT)
    AgentStore.attach((name?.substringBeforeLast('.') ?: "image") + "." + readable.mimeType.substringAfter('/').replace("jpeg", "jpg"), bytes.size.toLong()) { bytes.inputStream() }
}

@Composable
internal fun AgentAttachButton(onClick: () -> Unit) = PiComposerAttachButton(tr("添加图片或文件", "Attach image or file"), onClick, Modifier.testTag("agent-attach"))

/** What goes with the next message, as in every other chat: pictures first, then files (openspec one-job-line). */
@Composable
internal fun AgentStagedFiles(files: List<StagedFile>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var viewed by remember { mutableStateOf<Pair<List<PiImage>, Int>?>(null) }
    // One that did not arrive says why, which a square has no room for.
    val (pictures, others) = files.partition { it.transfer !is StagedFile.Transfer.Failed && inferImageMime(null, it.displayName) != null }
    AttachmentStrip(files.size, onClear = { AgentStore.remove(files) }, Modifier.testTag("agent-staged")) {
        pictures.forEachIndexed { index, file -> key(file.uploadId) {
            StagedPicture(file, index, pictures.size, onRemove = { AgentStore.remove(AgentStore.staged.filter { it.uploadId == file.uploadId }) }) {
                scope.launch {
                    val there = pictures.mapNotNull { p -> p.stored?.let { asImage(context, it) }?.let { p.uploadId to it } }
                    val at = there.indexOfFirst { it.first == file.uploadId }
                    if (at >= 0) viewed = there.map { it.second } to at
                }
            }
        } }
        for (file in others) key(file.uploadId) { StagedFileChip(file, onRemove = { AgentStore.remove(AgentStore.staged.filter { it.uploadId == file.uploadId }) }, onRetry = { AgentStore.retry(file) }) }
    }
    viewed?.let { (images, at) -> PiImageViewer(images, at, onDismiss = { viewed = null }, onMessage = { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show() }) }
}

/** Its picture comes from the Mac, once it has arrived there. */
@Composable
private fun StagedPicture(file: StagedFile, index: Int, count: Int, onRemove: () -> Unit, onPreview: () -> Unit) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { 68.dp.roundToPx() }
    var asked by remember(file.stored) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, file.stored, px, AgentStore.heard) {
        val id = file.stored ?: return@produceState
        if (value == null) value = AgentPreviews.preview(context, AgentStore.artworkSource(), id)?.let { withContext(Dispatchers.IO) { decodePiImageFile(it, px, px) } }
        asked = true
    }
    AttachmentTile(bitmap, index, count, onPreview, onRemove, waiting = bitmap == null && !asked, kind = file.displayName.substringAfterLast('.', ""))
}

private suspend fun asImage(context: Context, id: String): PiImage? {
    val small = AgentPreviews.preview(context, AgentStore.artworkSource(), id) ?: return null
    return withContext(Dispatchers.IO) { runCatching { PiImage(Base64.encodeToString(small.readBytes(), Base64.NO_WRAP), "image/jpeg") }.getOrNull() }
}

/** What was attached to a message: pictures as pictures, everything else by its name. */
@Composable
internal fun AgentFilesView(files: List<AgentFile>, modifier: Modifier = Modifier) = Column(
    modifier.fillMaxWidth(0.88f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    val (pictures, others) = files.partition { it.image }
    if (pictures.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (p in pictures) SentPicture(p, if (pictures.size == 1) 200.dp else 124.dp)
    }
    for (f in others) Row(
        Modifier.bubble(owner = true).padding(horizontal = 14.dp, vertical = 10.dp).testTag("agent-file"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PiIcon(PiIcons.FileText, size = PiIconSize.Tile, tint = PiTheme.palette.accent)
        Column(Modifier.weight(1f, fill = false)) {
            Text(f.name, style = PiType.rowTitle, color = PiTheme.palette.userMessageText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(f.size, style = PiType.caption, color = PiTheme.palette.muted)
        }
    }
}

@Composable
private fun SentPicture(file: AgentFile, side: Dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var viewed by remember(file.id) { mutableStateOf<PiImage?>(null) }
    val open: () -> Unit = {
        scope.launch { viewed = asImage(context, file.id) }
    }
    Picture(file.id, side, Modifier.clip(PiShapes.bubbleOwner).piClickable(role = Role.Button, haptic = PiHaptic.Click, onClickLabel = tr("查看大图", "View full screen"), onClick = open).testTag("agent-picture"), file.name)
    viewed?.let { image -> PiImageViewer(image, onDismiss = { viewed = null }, onMessage = { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show() }) }
}

/** A square that has its size before the picture is there. Without one it says what it is. */
@Composable
private fun Picture(id: String, side: Dp, modifier: Modifier, name: String? = null) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { side.roundToPx() }
    // Asked for again when the Mac is back.
    val bitmap by produceState<Bitmap?>(null, id, px, AgentStore.heard) {
        if (value == null) value = AgentPreviews.preview(context, AgentStore.artworkSource(), id)?.let { withContext(Dispatchers.IO) { decodePiImageFile(it, px, px) } }
    }
    Box(modifier.size(side).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        val shown = bitmap
        if (shown != null) Image(shown.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else PiIcon(PiIcons.Gallery, size = PiIconSize.Tile, tint = PiTheme.palette.muted, contentDescription = name)
    }
}
