package app.pi.studio.board

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import app.pi.protocol.transport.WorkspaceFileProvider
import app.pi.remote.StudioHttpException
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

internal enum class BoardProblem { NotRendered, Unreachable, Unreadable }
internal class BoardException(val problem: BoardProblem) : Exception(problem.name)

/**
 * One board's files on the Mac, read through the workspace file API. Contents stay in memory: like the
 * file browser, nothing from the Mac is written to the phone's storage.
 */
internal class BoardFiles(private val provider: WorkspaceFileProvider, workspace: String, val path: String) {
    /** Names this board on this phone, for cached images and unsent feedback. */
    val key = "$workspace|$path"

    suspend fun board(revision: Int? = null): DesignBoard {
        val bytes = read(if (revision == null) "manifest.json" else "$revision/manifest.json", MAX_JSON)
        return BoardFormat.board(bytes.decodeToString()) ?: throw BoardException(BoardProblem.Unreadable)
    }

    suspend fun elements(screen: BoardScreen): List<BoardElement> =
        screen.elements?.let { BoardFormat.elements(read(it, MAX_JSON).decodeToString()) }.orEmpty()

    suspend fun page(screen: BoardScreen): String =
        read(screen.page ?: throw BoardException(BoardProblem.NotRendered), MAX_PAGE).decodeToString()

    /** Decoded no larger than [BoardImages.MAX_PIXELS]; null when it cannot be read or decoded. */
    suspend fun image(file: String): Bitmap? {
        val id = "$key|$file"
        BoardImages.bitmaps.get(id)?.let { return it }
        return try {
            gate.withPermit {
                BoardImages.bitmaps.get(id) ?: read(file, MAX_IMAGE).let { bytes ->
                    withContext(Dispatchers.Default) { BoardImages.decode(bytes) }?.also { BoardImages.bitmaps.put(id, it) }
                }
            }
        } catch (e: BoardException) { null }
    }

    private suspend fun read(file: String, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        try {
            while (true) {
                val chunk = provider.readFile("$path/.renders/$file", out.size().toLong(), CHUNK)
                out.write(chunk)
                if (out.size() > max) throw BoardException(BoardProblem.Unreadable)
                if (chunk.size < CHUNK) return out.toByteArray()
            }
        } catch (e: CancellationException) { throw e
        } catch (e: BoardException) { throw e
        } catch (e: StudioHttpException) {
            throw BoardException(if (e.status == 404) BoardProblem.NotRendered else BoardProblem.Unreachable)
        } catch (e: Exception) { throw BoardException(BoardProblem.Unreachable) }
    }

    /** Three at a time: enough to fill a board quickly without starving the conversation's own traffic. */
    private val gate = Semaphore(3)

    private companion object {
        const val CHUNK = 262_144
        const val MAX_JSON = 2 * 1024 * 1024
        const val MAX_PAGE = 12 * 1024 * 1024
        const val MAX_IMAGE = 32 * 1024 * 1024
    }
}

/** Decoded screens, shared by the card and the viewer. Trimmed by `PiMemoryTrimmer`. */
internal object BoardImages {
    /** Four bytes a pixel: 40 MB for the largest single image, well under what a Canvas will draw. */
    const val MAX_PIXELS = 10_000_000L
    private const val MAX_BYTES = 80 * 1024 * 1024

    val bitmaps = object : LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun decode(bytes: ByteArray): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight)
        })
    }.getOrNull()

    fun sampleFor(width: Int, height: Int): Int {
        var sample = 1
        while (width.toLong() / sample * (height / sample) > MAX_PIXELS) sample *= 2
        return sample
    }

    fun clear() = bitmaps.evictAll()
}

/** Feedback not sent yet: the owner's own words, kept per board and revision so closing the app loses nothing. */
internal class BoardDrafts(context: Context, private val board: String) {
    private val prefs = context.applicationContext.getSharedPreferences("design-board-feedback", Context.MODE_PRIVATE)
    private fun slot(revision: Int) = "$board|$revision"
    fun load(revision: Int): List<BoardNote> = BoardFeedback.decode(prefs.getString(slot(revision), null))
    fun save(revision: Int, notes: List<BoardNote>) {
        prefs.edit().apply { if (notes.isEmpty()) remove(slot(revision)) else putString(slot(revision), BoardFeedback.encode(notes)) }.apply()
    }
}
