package app.pi.studio.agent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.pi.remote.StudioApi
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** How to cut the spritesheet: for each pose its frames as column, row and milliseconds. */
@Serializable internal data class ArtworkCell(val width: Int = 0, val height: Int = 0)
@Serializable internal data class ArtworkPose(val frames: List<List<Int>> = emptyList(), val loop: Boolean = false, val still: Int = 0)
@Serializable
internal data class ArtworkRules(val version: String = "", val cell: ArtworkCell = ArtworkCell(), val poses: Map<String, ArtworkPose> = emptyMap()) {
    fun pose(pose: AgentPose) = poses[pose.wire]?.takeIf { it.frames.isNotEmpty() } ?: poses[AgentPose.Idle.wire]
    val usable: Boolean get() = version.matches(Regex("[a-z0-9]{1,60}")) && cell.width in 8..1024 && cell.height in 8..1024 &&
        poses[AgentPose.Idle.wire] != null &&
        poses.values.all { p -> p.frames.isNotEmpty() && p.still in p.frames.indices && p.frames.all { it.size == 3 && it[0] in 0..63 && it[1] in 0..63 && it[2] >= 20 } }
}

/**
 * How a specialist is drawn, so that all of them stand as he does: the circle around the head, the feet below it (openspec
 * assistant-crew D10). [grow]: how much larger than its own size. [circle]: the circle's part of its usual size, and of its
 * usual height above the feet. Both come from the picture alone, so a new character needs no numbers of its own.
 */
internal data class AgentStance(val grow: Float, val circle: Float) {
    companion object {
        /** His own height and the widest that stays within the circle, as parts of the cell's height. */
        const val TALL = 0.8f
        private const val WIDE = 0.72f
        val his = AgentStance(1f, 1f)
        fun of(cell: Int, tall: Int, wide: Int): AgentStance {
            if (cell <= 0 || tall <= 0 || wide <= 0) return his
            val grow = minOf(TALL * cell / tall, WIDE * cell / wide)
            return AgentStance(grow, tall * grow / (TALL * cell))
        }
    }
}

/** One character, ready to draw. Frames are cut out one by one, because the whole sheet would fill 14 MB. */
internal class AgentSprite(val rules: ArtworkRules, private val sheet: File) {
    private val frames = HashMap<Long, ImageBitmap>()
    private fun key(column: Int, row: Int) = (row.toLong() shl 32) or column.toLong()

    /** The rows his body fills in the idle frame, measured once. The rest of a cell is empty margin. */
    var body: IntRange = 0 until rules.cell.height; private set
    /** How wide his body is there. */
    var breadth: Int = rules.cell.width; private set
    private var measured = false
    /** Only the still picture of [pose], for one who does not move. */
    fun still(pose: AgentPose) = rules.pose(pose)!!.let { ArtworkPose(listOf(it.frames[it.still])) }

    fun ready(frame: List<Int>): ImageBitmap? = synchronized(frames) { frames[key(frame[0], frame[1])] }

    /** Cuts out what [pose] needs. Blocking; false when the sheet cannot be read. */
    fun prepare(pose: ArtworkPose): Boolean {
        val missing = pose.frames.filter { ready(it) == null }.distinctBy { key(it[0], it[1]) }
        if (missing.isEmpty()) return true
        val decoder = try { open() } catch (_: IOException) { return false }
        try {
            for ((column, row) in missing) {
                val area = Rect(column * rules.cell.width, row * rules.cell.height, (column + 1) * rules.cell.width, (row + 1) * rules.cell.height)
                if (area.right > decoder.width || area.bottom > decoder.height) return false
                // Unscaled: one artwork pixel is drawn on one screen pixel.
                val cut = decoder.decodeRegion(area, BitmapFactory.Options().apply { inScaled = false }) ?: return false
                synchronized(frames) { frames[key(column, row)] = cut.asImageBitmap() }
            }
            if (!measured) rules.pose(AgentPose.Idle)!!.let { ready(it.frames[it.still]) }?.let { measure(it.asAndroidBitmap()); measured = true }
            return true
        } finally { decoder.recycle() }
    }
    private fun measure(image: Bitmap) {
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        // Nearly transparent pixels are left over from cutting him out.
        val first = pixels.indexOfFirst { it ushr 24 > 32 }; val last = pixels.indexOfLast { it ushr 24 > 32 }
        if (first < 0) return
        body = first / image.width..last / image.width
        val columns = (0 until image.width).filter { x -> body.any { y -> pixels[y * image.width + x] ushr 24 > 32 } }
        breadth = columns.last() - columns.first() + 1
    }
    @Suppress("DEPRECATION")
    private fun open(): BitmapRegionDecoder =
        if (android.os.Build.VERSION.SDK_INT >= 31) BitmapRegionDecoder.newInstance(sheet.path)
        else BitmapRegionDecoder.newInstance(sheet.path, false) ?: throw IOException("No decoder")

    fun trim() = synchronized(frames) { frames.clear() }
}

/**
 * The character's artwork (openspec add-agent-chat). It is private, so it is never part of the app: the Mac
 * serves it and the phone keeps a copy in its cache. Nothing here runs before a screen draws the character.
 */
internal object AgentArtwork {
    private val loading = Mutex()
    var sprite by mutableStateOf<AgentSprite?>(null); private set
    /** His specialists (openspec assistant-crew), by name. */
    private val others = mutableStateMapOf<String, AgentSprite>()
    fun of(who: String?): AgentSprite? = if (who == null) sprite else others[who]

    /** Shows [version], from the cache or the Mac. Null, or anything that goes wrong, leaves the neutral icon. */
    suspend fun load(context: Context, api: StudioApi?, version: String?, who: String? = null) {
        if (version == null) { if (who == null) sprite = null else others.remove(who); return }
        if (who != null && !who.matches(Regex("[a-z][a-z0-9-]{0,30}"))) return
        if (of(who)?.rules?.version == version) return
        val next = loading.withLock {
            if (of(who)?.rules?.version == version) return
            withContext(Dispatchers.IO) { runCatching { fetch(File(context.cacheDir, if (who == null) "agent" else "agent-crew/$who"), api, version, who) } }
                .onFailure { if (it is CancellationException) throw it; Log.i("PiStudio", "agent artwork: " + it.javaClass.simpleName) }.getOrNull()
        }
        // An older character is better than none while the new one cannot be had.
        if (next != null) { if (who == null) sprite = next else others[who] = next }
    }

    private fun fetch(dir: File, api: StudioApi?, version: String, who: String?): AgentSprite? {
        dir.mkdirs()
        if (!version.matches(Regex("[a-z0-9]{1,60}"))) return null
        val rules = File(dir, "$version.json"); val sheet = File(dir, "$version.sheet")
        read(rules, sheet)?.let { return it }
        val wanted = api?.agentArtwork(who) ?: return null
        val parsed = AgentJson.decodeFromJsonElement(ArtworkRules.serializer(), wanted)
        if (!parsed.usable || parsed.version != version) return null
        val part = File(dir, "$version.part")
        part.writeBytes(api.agentSheet(who))
        if (!part.renameTo(sheet)) throw IOException("Cache")
        // Written last: its presence says that the sheet is whole.
        rules.writeText(AgentJson.encodeToString(ArtworkRules.serializer(), parsed))
        val made = read(rules, sheet)
        if (made != null) dir.listFiles()?.filterNot { it.name.startsWith("$version.") }?.forEach { it.delete() }
        return made
    }
    private fun read(rules: File, sheet: File): AgentSprite? {
        if (!rules.isFile || !sheet.isFile) return null
        val parsed = runCatching { AgentJson.decodeFromString(ArtworkRules.serializer(), rules.readText()) }.getOrNull()?.takeIf { it.usable }
        val made = parsed?.let { AgentSprite(it, sheet) }?.takeIf { it.prepare(it.still(AgentPose.Idle)) }
        if (made == null) { rules.delete(); sheet.delete() }
        return made
    }

    /** Memory is short. The sheet stays on disk, and frames are cut out again when the character is next drawn. */
    fun trim() { sprite?.trim(); sprite = null; others.values.forEach { it.trim() }; others.clear() }
}
