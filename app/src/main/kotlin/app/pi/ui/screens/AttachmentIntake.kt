package app.pi.ui.screens

import android.content.Context
import app.pi.i18n.tr
import app.pi.protocol.PiResponses
import app.pi.studio.chat.StudioUploads
import app.pi.studio.chat.uploadTarget
import app.pi.ui.ComposerDraft
import app.pi.ui.PiSessionViewModel
import app.pi.settings.readBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Turns what was picked, shared or pasted into attachments of [draft], for the chat's composer and the start bar
 * (openspec start-bar): pictures small enough for [model] go with the message, everything else as a file.
 */
internal suspend fun PiSessionViewModel.takeAttachments(
    context: Context,
    uris: List<android.net.Uri>,
    draft: ComposerDraft,
    uploads: StudioUploads,
    model: PiResponses.ModelInfo?,
) {
    val resolver = context.contentResolver
    val workspaceDir = state.value.workspace.hostPath?.let { java.io.File(it) }
    // In a Mac session files go to the Mac, never into this phone's workspace (upload-attachments).
    val mac = uploadTarget()
    val limits = AttachmentBudget.limitsFor(model?.inputLimits)
    val maxPerMessage = model?.inputLimits?.images?.maxPerMessage
    val autoResize = settingsStore.readBoolean("images.autoResize") ?: true

    fun stageCopiedFile(copied: WorkspaceCopy.Copied) {
        val staged = app.pi.ui.StagedFile(
            relativePath = copied.relativePath,
            displayName = copied.displayName,
            sizeBytes = copied.sizeBytes,
            hostPath = copied.hostPath,
        )
        draft.files.value = draft.files.value + staged
    }

    fun reportCopyFailure(failure: WorkspaceCopy) {
        when (failure) {
            WorkspaceCopy.Unreadable -> notifyUser(
                tr(
                    "读不到这个文件：来源没有把它打开（权限被拒或文件已被删除）。请重新选择，或先把文件存到手机上再选。",
                    "Cannot read this file: the source could not open it (permission denied or file deleted). Try picking it again or save it locally first.",
                ),
                warning = true,
            )
            is WorkspaceCopy.OutOfSpace -> notifyUser(workspaceOutOfSpaceText(failure), warning = true)
            WorkspaceCopy.WriteFailed -> notifyUser(
                tr(
                    "写不进工作区（目录不可写，或写入过程中空间用尽）。这个文件没有被复制，也没有加进这条消息。",
                    "Could not write to workspace (directory not writable or disk full). The file was not copied or added to this message.",
                ),
                warning = true,
            )
            is WorkspaceCopy.Copied -> Unit
        }
    }

    suspend fun fallbackInline(
        uri: android.net.Uri,
        displayName: String?,
        sourceUri: android.net.Uri?,
        bytes: ByteArray?,
        why: String,
    ) {
        if (mac != null) {
            val name = displayName ?: "image"
            if (sourceUri != null) uploads.add(name, withContext(Dispatchers.IO) { sizeOf(context, sourceUri) }, mac) { resolver.openInputStream(sourceUri) }
            else if (bytes != null) uploads.add(name, bytes.size.toLong(), mac) { bytes.inputStream() }
            notifyUser(tr("$name 会作为文件传到电脑：$why。模型可以用工具读取它。", "$name goes to your Mac as a file: $why. The model can read it with its tools."))
            return
        }
        val fallback = withContext(Dispatchers.IO) {
            when {
                sourceUri != null -> copyIntoWorkspace(context, sourceUri, workspaceDir)
                bytes != null -> copyBytesIntoWorkspace(context, bytes, displayName, workspaceDir)
                else -> WorkspaceCopy.WriteFailed
            }
        }
        when (fallback) {
            is WorkspaceCopy.Copied -> {
                stageCopiedFile(fallback)
                notifyUser(inlineDowngradeText(fallback.relativePath, why))
            }
            else -> reportCopyFailure(fallback)
        }
    }

    for (uri in uris) {
        val displayName = withContext(Dispatchers.IO) { displayNameOf(context, uri) }
        val imageMime = app.pi.ui.chat.inferImageMime(resolver.getType(uri), displayName)
        if (imageMime == null && mac != null) {
            val size = withContext(Dispatchers.IO) { sizeOf(context, uri) }
            uploads.add(displayName ?: "attachment", size, mac) { resolver.openInputStream(uri) }
            continue
        }
        if (imageMime == null) {
            val result = withContext(Dispatchers.IO) { copyIntoWorkspace(context, uri, workspaceDir) }
            when (result) {
                is WorkspaceCopy.Copied -> stageCopiedFile(result)
                else -> reportCopyFailure(result)
            }
            continue
        }

        // 遵守模型声明的单条消息图片上限（`inputLimits.images.maxPerMessage`）：超额不丢弃，自动降级为工作区文件附件。
        if (maxPerMessage != null && draft.attachments.value.size >= maxPerMessage) {
            fallbackInline(
                uri = uri,
                displayName = displayName,
                sourceUri = uri,
                bytes = null,
                why = tr(
                    "当前模型单条消息最多内联 $maxPerMessage 张图片",
                    "the current model allows at most $maxPerMessage inline images per message",
                ),
            )
            continue
        }

        val bytes = withContext(Dispatchers.IO) {
            runCatching {
                resolver.openInputStream(uri)
                    ?.use { readBounded(it, AttachmentBudget.MAX_PICKED_IMAGE_BYTES) }
            }.getOrNull()
        }
        when {
            bytes == null || bytes.isEmpty() -> notifyUser(
                tr(
                    "读取所选图片失败：无法打开这个文件（权限被拒或文件已被删除）。请重新选择，或换一张本地图片。",
                    "Failed to read selected image: unable to open file (permission denied or deleted). Please pick another image.",
                ),
                warning = true,
            )
            bytes.size > AttachmentBudget.MAX_PICKED_IMAGE_BYTES -> fallbackInline(
                uri = uri,
                displayName = displayName,
                sourceUri = uri,
                bytes = null,
                why = tr(
                    "原图超过 ${mibLabel(AttachmentBudget.MAX_PICKED_IMAGE_BYTES)} MB，没有整张读进内存来压缩",
                    "original image exceeds ${mibLabel(AttachmentBudget.MAX_PICKED_IMAGE_BYTES)} MB and was not loaded into memory for resizing",
                ),
            )
            else -> {
                val image = withContext(Dispatchers.IO) {
                    compressAttachment(bytes, imageMime, limits, autoResize)
                }
                if (image == null) {
                    fallbackInline(
                        uri = uri,
                        displayName = displayName,
                        sourceUri = null,
                        bytes = bytes,
                        why = if (autoResize) {
                            tr(
                                "按当前模型的上限（最长边 ${limits.maxWidth}×${limits.maxHeight}、" +
                                    "base64 ${mibLabel(limits.maxBase64Chars)} MB）压不出足够小的版本",
                                "could not resize within the current model's limits (max ${limits.maxWidth}×${limits.maxHeight}, " +
                                    "base64 ${mibLabel(limits.maxBase64Chars)} MB)",
                            )
                        } else {
                            tr(
                                "自动缩放关着（images.autoResize: false），这张图也不是 pi 能直接内联的格式，转换不出来",
                                "auto-resize is off (images.autoResize: false) and this format could not be converted for inline sending",
                            )
                        },
                    )
                } else {
                    val staged = draft.attachments.value.map { it.base64.length }
                    when (val verdict = AttachmentBudget.decide(staged, image.base64.length)) {
                        AttachmentBudget.Verdict.Fits -> {
                            draft.attachments.value = draft.attachments.value + image
                        }
                        is AttachmentBudget.Verdict.MessageFull -> fallbackInline(
                            uri = uri,
                            displayName = displayName,
                            sourceUri = null,
                            bytes = bytes,
                            why = tr(
                                "本条消息的内联额度不够（上限 ${mibLabel(verdict.limitBytes)} MB，" +
                                    "已用 ${mibLabel(verdict.usedBytes)} MB，这张" +
                                    (if (autoResize) "压缩后 " else "原图 ") +
                                    "${mibLabel(verdict.candidateBytes)} MB）",
                                "not enough inline budget left in this message (limit ${mibLabel(verdict.limitBytes)} MB, " +
                                    "used ${mibLabel(verdict.usedBytes)} MB, this image " +
                                    (if (autoResize) "resized " else "original ") +
                                    "${mibLabel(verdict.candidateBytes)} MB)",
                            ),
                        )
                    }
                }
            }
        }
    }
}
