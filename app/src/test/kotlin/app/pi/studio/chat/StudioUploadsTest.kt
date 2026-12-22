package app.pi.studio.chat

import androidx.compose.runtime.mutableStateOf
import app.pi.remote.StudioHttpException
import app.pi.remote.StudioUpload
import app.pi.remote.UploadSourceException
import app.pi.ui.StagedFile
import app.pi.ui.StagedFile.Reason
import app.pi.ui.StagedFile.Transfer
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioUploadsTest {
    private class Mac : UploadTarget {
        override val host = "mac:443"
        val calls = mutableListOf<Pair<(Long) -> Unit, CompletableDeferred<StudioUpload>>>()
        val deleted = mutableListOf<String>()
        override suspend fun upload(name: String, length: Long?, onProgress: (Long) -> Unit, open: () -> InputStream?): StudioUpload {
            val answer = CompletableDeferred<StudioUpload>()
            calls += onProgress to answer
            return answer.await()
        }
        override suspend fun delete(id: String) { deleted += id }
        fun finish(i: Int) = calls[i].second.complete(StudioUpload("id$i", "/Users/me/.pi/attachments/id$i/a.zip", "a.zip", 10))
    }

    private val files = mutableStateOf<List<StagedFile>>(emptyList())
    private val uploads = StudioUploads(CoroutineScope(Dispatchers.Unconfined), files)
    private val mac = Mac()
    private fun why() = filesNotReady(files.value, mac.host)?.why

    @Test fun `a message waits for its file and then names the path on the Mac`() {
        uploads.add("a.zip", 10, mac) { null }
        assertEquals(FilesNotReady.Why.Sending, why())
        mac.calls[0].first(5)
        assertEquals(Transfer.Sending(0.5f), files.value.single().transfer)
        mac.finish(0)
        assertNull(why())
        assertEquals("/Users/me/.pi/attachments/id0/a.zip", files.value.single().relativePath)
        val sent = files.value
        files.value = emptyList()
        uploads.sent(sent)
        uploads.discard(sent)
        assertEquals("a file in a sent message is never deleted", emptyList<String>(), mac.deleted)
    }

    @Test fun `a failure is shown, blocks sending, and can be retried`() {
        uploads.add("a.zip", 10, mac) { null }
        mac.calls[0].second.completeExceptionally(IOException("dropped"))
        assertEquals(Transfer.Failed(Reason.Connection), files.value.single().transfer)
        assertEquals(FilesNotReady.Why.Failed, why())
        uploads.retry(files.value.single().uploadId!!)
        uploads.retry(files.value.single().uploadId!!)
        assertEquals("a second tap does not send it twice", 2, mac.calls.size)
        mac.finish(1)
        assertNull(why())
    }

    @Test fun `removing a file stops its upload, or deletes the copy that had arrived`() {
        uploads.add("a.zip", null, mac) { null }
        uploads.add("b.zip", null, mac) { null }
        mac.finish(1)
        val both = files.value
        files.value = emptyList()
        uploads.discard(both)
        assertTrue(mac.calls[0].second.isActive)
        mac.finish(0)
        assertEquals(listOf("id1"), mac.deleted)
        assertEquals(emptyList<StagedFile>(), files.value)
    }

    @Test fun `a file prepared for another device is never named`() {
        val phone = StagedFile("attachments/a.pdf", "a.pdf", 1)
        assertNull(filesNotReady(listOf(phone), null))
        assertEquals(FilesNotReady.Why.OtherDevice, filesNotReady(listOf(phone), "mac:443")?.why)
        assertEquals(FilesNotReady.Why.OtherDevice, filesNotReady(listOf(phone.copy(mac = "mac:443")), null)?.why)
        assertEquals(FilesNotReady.Why.OtherDevice, filesNotReady(listOf(phone.copy(mac = "mac:443")), "other:443")?.why)
        assertNull(filesNotReady(emptyList(), "mac:443"))
    }

    @Test fun `each refusal says what to do about it`() {
        assertEquals(Reason.MacOutdated, reasonFor(StudioHttpException(404)))
        assertEquals(Reason.TooLarge, reasonFor(StudioHttpException(413)))
        assertEquals(Reason.MacFull, reasonFor(StudioHttpException(507)))
        assertEquals(Reason.Connection, reasonFor(StudioHttpException(502)))
        assertEquals(Reason.SourceGone, reasonFor(IOException(UploadSourceException())))
    }

    @Test fun `a chip never claims a file is there before the Mac says so`() {
        val f = StagedFile("", "a.zip", 10, mac = "mac:443", uploadId = 1)
        fun says(t: Transfer) = app.pi.ui.screens.stagedFileStatus(f.copy(transfer = t))
        assertEquals(3, setOf(says(Transfer.Sending(0.4f)), says(Transfer.Sending(1f)), says(Transfer.Done)).size)
        assertTrue("100" !in says(Transfer.Sending(1f)))
    }
}
