package app.pi.studio.chat

import androidx.compose.runtime.MutableState
import app.pi.i18n.tr
import app.pi.remote.StudioHttpException
import app.pi.remote.StudioUpload
import app.pi.remote.UploadSourceException
import app.pi.studio.StudioSettings
import app.pi.ui.PiSessionViewModel
import app.pi.ui.StagedFile
import app.pi.ui.StagedFile.Reason
import app.pi.ui.StagedFile.Transfer
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Where a file attached now must go: a Mac, or null for the phone's own workspace. The live engine
 * decides. Between engines the saved target does, so a file attached while reconnecting is not kept on
 * the phone by mistake.
 */
internal suspend fun PiSessionViewModel.uploadTarget(): UploadTarget? {
    val engine = host.session.value
    val api = if (engine != null) (engine.process as? app.pi.remote.RemoteTailscaleTransport)?.api
        else withContext(Dispatchers.IO) { if (StudioSettings(getApplication()).remote) loadStudioProfile(getApplication())?.api() else null }
    return api?.let { lastMac = it.host; StudioUploadTarget(it) }
}

/** The device a message sent now goes to, as [StagedFile.mac] names it. */
internal fun PiSessionViewModel.sendingTo(): String? {
    val engine = host.session.value
    return when {
        engine != null -> studioTransport()?.api?.host
        StudioSettings(getApplication()).remote -> lastMac ?: "unknown"
        else -> null
    }
}

/** True when a file is not where the message would say it is. The owner is told; nothing is sent. */
internal fun PiSessionViewModel.holdForFiles(files: List<StagedFile>): Boolean {
    if (files.isEmpty()) return false
    val blocked = filesNotReady(files, sendingTo()) ?: return false
    val name = blocked.file.displayName
    notifyUser(
        when (blocked.why) {
            FilesNotReady.Why.Sending -> tr("$name 还在传到电脑，传完再发送。", "$name is still on its way to your Mac. Send again when it has arrived.")
            FilesNotReady.Why.Failed -> tr("$name 没有传到电脑。请重试或移除它。", "$name didn't reach your Mac. Retry it or remove it.")
            FilesNotReady.Why.OtherDevice -> tr("$name 是为另一台设备添加的。请移除后重新添加。", "$name was attached for a different device. Remove it and attach it again.")
        },
        warning = true,
    )
    return true
}

/** What uploads need from a Mac. `StudioApi` in the app, a fake in tests. */
internal interface UploadTarget {
    val host: String
    suspend fun upload(name: String, length: Long?, onProgress: (Long) -> Unit, open: () -> InputStream?): StudioUpload
    suspend fun delete(id: String)
}

internal class StudioUploadTarget(private val api: app.pi.remote.StudioApi) : UploadTarget {
    override val host get() = api.host
    override suspend fun upload(name: String, length: Long?, onProgress: (Long) -> Unit, open: () -> InputStream?) =
        api.upload(name, length, onProgress, open)
    override suspend fun delete(id: String) = withContext(Dispatchers.IO) { api.deleteUpload(id) }
}

/**
 * Files on their way to the Mac (openspec upload-attachments). The chips in [files] are the only record:
 * when one is gone, its upload stops, and a copy that had already arrived is removed. Owned by the view
 * model, so an upload goes on while the owner looks at another screen. Main thread only.
 */
internal class StudioUploads(
    private val scope: CoroutineScope,
    private val files: MutableState<List<StagedFile>>,
) {
    private class Entry(val name: String, val length: Long?, val open: () -> InputStream?, val target: UploadTarget, var job: Job? = null, var arrived: String? = null)
    private val entries = HashMap<Long, Entry>()
    private var next = 0L

    fun add(name: String, length: Long?, target: UploadTarget, open: () -> InputStream?) {
        val id = ++next
        entries[id] = Entry(name, length, open, target)
        files.value += StagedFile(relativePath = "", displayName = name, sizeBytes = length ?: 0L, mac = target.host, uploadId = id, transfer = Transfer.Sending(null))
        start(id)
    }

    fun retry(id: Long) {
        if (files.value.any { it.uploadId == id && it.transfer is Transfer.Failed }) start(id)
    }

    private fun start(id: Long) {
        val entry = entries[id] ?: return
        val total = entry.length?.takeIf { it > 0 }
        update(id) { it.copy(transfer = Transfer.Sending(total?.let { 0f })) }
        entry.job = scope.launch {
            // The transfer runs on its own thread; only whole percents are worth a redraw.
            var shown = -1
            try {
                val done = entry.target.upload(entry.name, entry.length, { sent ->
                    val percent = total?.let { (sent * 100 / it).toInt().coerceIn(0, 100) } ?: return@upload
                    if (percent != shown) {
                        shown = percent
                        scope.launch { update(id) { if (it.transfer is Transfer.Sending) it.copy(transfer = Transfer.Sending(percent / 100f)) else it } }
                    }
                }, entry.open)
                entry.arrived = done.id
                if (files.value.none { it.uploadId == id }) discard(id)
                else update(id) { it.copy(stored = done.id, relativePath = done.path, displayName = done.name, sizeBytes = done.size, transfer = Transfer.Done) }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { update(id) { it.copy(transfer = Transfer.Failed(reasonFor(e))) } }
        }
    }

    /** The owner took these files out of the message. */
    fun discard(removed: List<StagedFile>) = removed.forEach { f -> f.uploadId?.let(::discard) }

    private fun discard(id: Long) {
        val entry = entries.remove(id) ?: return
        val arrived = entry.arrived
        if (arrived == null) entry.job?.cancel()
        else scope.launch { try { entry.target.delete(arrived) } catch (e: CancellationException) { throw e } catch (_: Exception) {} }
    }

    /** These files went out with a message: they now belong to the conversation. */
    fun sent(files: List<StagedFile>) = files.forEach { f -> f.uploadId?.let(entries::remove) }

    private fun update(id: Long, change: (StagedFile) -> StagedFile) {
        if (files.value.any { it.uploadId == id }) files.value = files.value.map { if (it.uploadId == id) change(it) else it }
    }
}

internal fun reasonFor(e: Exception): Reason = when {
    // OkHttp may hand the reader's failure over directly or as the cause of its own.
    generateSequence<Throwable>(e) { it.cause }.take(5).any { it is UploadSourceException } -> Reason.SourceGone
    e is StudioHttpException && e.status == 404 -> Reason.MacOutdated
    e is StudioHttpException && e.status == 413 -> Reason.TooLarge
    e is StudioHttpException && e.status == 507 -> Reason.MacFull
    else -> Reason.Connection
}

/** Why a message's files cannot go yet, and which one is the reason. */
internal data class FilesNotReady(val file: StagedFile, val why: Why) {
    enum class Why { Sending, Failed, OtherDevice }
}

/** The first file a message to [mac] (null: the phone's own engine) would name before it exists there. */
internal fun filesNotReady(files: List<StagedFile>, mac: String?): FilesNotReady? {
    fun first(why: FilesNotReady.Why, test: (StagedFile) -> Boolean) = files.firstOrNull(test)?.let { FilesNotReady(it, why) }
    return first(FilesNotReady.Why.OtherDevice) { it.mac != mac }
        ?: first(FilesNotReady.Why.Failed) { it.transfer is Transfer.Failed }
        ?: first(FilesNotReady.Why.Sending) { it.transfer !is Transfer.Done || it.relativePath.isBlank() }
}
