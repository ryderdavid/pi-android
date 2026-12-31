package app.pi.ui.a2ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.protocol.a2ui.A2uiOutbound
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiIcons
import app.pi.ui.components.PiSkeletonBlock
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.components.rememberPiShimmerPhase
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Images in surfaces (D13). An Image loads by itself only when its exact URL came back in a
 * tool result this session; any other shows its host and loads on a tap. In the assistant's chats the Mac names those
 * addresses and fetches the pictures ([LocalMacPictures]). Only https, at
 * most 4 MiB, decoded down to 1280 px. Bitmaps live in [A2uiImageCache], which
 * `PiMemoryTrimmer` clears.
 */
internal object A2uiImageCache {
    private const val MAX_BYTES = 24 * 1024 * 1024
    private val cache = object : LruCache<String, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun get(url: String): ImageBitmap? = cache.get(url)

    suspend fun load(url: String): ImageBitmap? {
        cache.get(url)?.let { return it }
        if (!url.startsWith("https://", ignoreCase = true)) return null
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "image/*")
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val bytes = conn.inputStream.use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_DOWNLOAD) return@runCatching null
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    }
                    decode(bytes)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        } ?: return null
        val image = bitmap.asImageBitmap()
        cache.put(url, image)
        return image
    }

    private fun decode(bytes: ByteArray): android.graphics.Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > MAX_EDGE || bounds.outHeight / sample > MAX_EDGE) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** The picture at [url] by way of the Mac. It is never fetched around a Mac that knows how. */
    suspend fun loadBy(mac: suspend (String) -> FromMac, url: String): ImageBitmap? {
        cache.get(url)?.let { return it }
        if (!url.startsWith("https://", ignoreCase = true)) return null
        for (wait in RETRY_MS) {
            kotlinx.coroutines.delay(wait)
            when (val got = mac(url)) {
                is FromMac.Bytes -> return withContext(Dispatchers.Default) { runCatching { decode(got.bytes) }.getOrNull() }?.asImageBitmap()?.also { cache.put(url, it) }
                FromMac.NoRoute -> return load(url)
                FromMac.None -> return null
                FromMac.Away -> Unit
            }
        }
        return null
    }

    /** A picture that comes from the Mac instead of the web; [key] is not an address. */
    suspend fun load(key: String, bytes: suspend () -> ByteArray?): ImageBitmap? {
        cache.get(key)?.let { return it }
        val data = bytes() ?: return null
        val image = withContext(Dispatchers.Default) { runCatching { BitmapFactory.decodeByteArray(data, 0, data.size) }.getOrNull() }?.asImageBitmap() ?: return null
        cache.put(key, image)
        return image
    }

    fun clear() {
        cache.evictAll()
        A2uiSpacePictures.clear()
    }

    private const val MAX_DOWNLOAD = 4 * 1024 * 1024
    private const val MAX_EDGE = 1280
    /** After a restart the connection may take a moment. */
    private val RETRY_MS = longArrayOf(0, 1500, 5000)
}

/** What the Mac says about a picture. */
internal sealed interface FromMac {
    class Bytes(val bytes: ByteArray) : FromMac
    /** There is no picture at this address. */
    data object None : FromMac
    /** A daemon from before it could fetch them. */
    data object NoRoute : FromMac
    data object Away : FromMac
}

/** Set where the Mac fetches the pictures of cards: the assistant's chat and those of his specialists. */
internal val LocalMacPictures = staticCompositionLocalOf<(suspend (String) -> FromMac)?> { null }

@Composable
internal fun A2uiRemoteImage(
    url: String,
    description: String?,
    autoLoad: Boolean,
    compact: Boolean,
    modifier: Modifier,
    /** In a row that is itself tapped: one that doesn't come leaves its place empty instead of asking for a tap. */
    quiet: Boolean = false,
) {
    val palette = PiTheme.palette
    if (LocalOfflinePicture.current) {
        // The hidden renderer must neither fetch an address nor reveal a cached private image.
        Box(modifier) {
            Image(
                painter = androidx.compose.ui.res.painterResource(app.pi.R.drawable.pi_preview_sample),
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            if (!compact) Text(
                tr("示例图片", "Sample photo"),
                Modifier.align(Alignment.BottomStart).background(palette.cardBg).padding(app.pi.ui.theme.PiSpacing.small),
                style = PiType.caption,
                color = palette.text,
            )
        }
        return
    }
    val mac = LocalMacPictures.current
    var requested by rememberSaveable(url) { mutableStateOf(autoLoad) }
    var image by remember(url) { mutableStateOf(A2uiImageCache.get(url)) }
    var failed by remember(url) { mutableStateOf(false) }
    var tries by remember(url) { mutableIntStateOf(0) }
    // Where an address came from can be known a moment after the row is drawn.
    LaunchedEffect(url, autoLoad) { if (autoLoad) requested = true }
    LaunchedEffect(url, requested, tries) {
        if (requested && image == null) {
            image = if (mac != null) A2uiImageCache.loadBy(mac, url) else A2uiImageCache.load(url)
            failed = image == null
        }
    }
    val loaded = image
    when {
        loaded != null -> Image(
            bitmap = loaded,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
        requested && !failed -> {
            val phase = rememberPiShimmerPhase()
            PiSkeletonBlock(modifier, PiShapes.cardInner, phase)
        }
        quiet && autoLoad -> Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
        else -> {
            val host = A2uiOutbound.host(url)
            val label = tr("点按加载图片", "Tap to load image")
            Box(
                modifier = modifier
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .piClickable(enabled = host != null, role = Role.Button, onClickLabel = label, haptic = PiHaptic.Tick) {
                        failed = false
                        requested = true
                        tries++
                    }
                    .semantics { contentDescription = description ?: label },
                contentAlignment = Alignment.Center,
            ) {
                if (compact) {
                    Icon(PiIcons.ImageOff, contentDescription = null, tint = palette.dim, modifier = Modifier.size(16.dp))
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(PiSpacing.small),
                        modifier = Modifier.padding(PiSpacing.inline),
                    ) {
                        Icon(PiIcons.ImageOff, contentDescription = null, tint = palette.muted, modifier = Modifier.size(20.dp))
                        Text(
                            text = host ?: tr("无法加载", "Can't load"),
                            style = PiTheme.text.monoSmall,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (host != null) Text(if (failed) tr("加载失败，点按重试", "Didn't load. Tap to retry") else label, style = PiType.caption, color = palette.dim)
                    }
                }
            }
        }
    }
}
