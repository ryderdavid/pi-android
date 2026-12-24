package app.pi.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pi.i18n.tr
import app.pi.ui.components.PiHaptic
import app.pi.ui.components.PiTextAction
import app.pi.ui.components.PiType
import app.pi.ui.components.piClickable
import app.pi.ui.theme.PiShapes
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.snapshotter.MapSnapshotter

/** Still pictures of maps, so that a chat never holds a live one (openspec agent-everyday-cards D3). */
internal object PiMapPictures {
    private const val MAX_BYTES = 12 * 1024 * 1024
    private const val PATIENCE_MS = 20_000L
    private val cache = object : LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    /** One at a time: each needs its own renderer. */
    private val turn = Mutex()

    fun key(camera: MapCamera, width: Int, height: Int, scale: Float, style: String) = "${camera.lat},${camera.lng},${camera.zoom},$width,$height,$scale,${style.hashCode()}"
    fun cached(key: String): Bitmap? = cache.get(key)
    fun clear() = cache.evictAll()

    /** The map under [camera], [width] × [height] dp at [scale] pixels each, or null when it could not be loaded. */
    suspend fun take(context: Context, camera: MapCamera, width: Int, height: Int, scale: Float, style: String): Bitmap? {
        val key = key(camera, width, height, scale, style)
        return turn.withLock {
            cache.get(key) ?: withTimeoutOrNull(PATIENCE_MS) {
                withContext(Dispatchers.Main) {
                    MapLibre.getInstance(context.applicationContext)
                    suspendCancellableCoroutine { done ->
                        val shooter = MapSnapshotter(
                            context.applicationContext,
                            MapSnapshotter.Options(width, height).withStyleJson(style).withPixelRatio(scale).withLogo(false).withAttribution(false)
                                .withCameraPosition(CameraPosition.Builder().target(LatLng(camera.lat, camera.lng)).zoom(camera.zoom).build()),
                        )
                        done.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { shooter.cancel() } }
                        shooter.start({ shot -> if (done.isActive) done.resume(shot.bitmap) }, { if (done.isActive) done.resume(null) })
                    }
                }
            }?.also { cache.put(key, it) }
        }
    }
}

/**
 * The still map of a card: [places] as numbered pins on a picture of fixed height. A tap anywhere is [onOpen].
 * The pins are placed from the camera, so they stand before the picture has arrived.
 */
@Composable
internal fun PiMapPicture(places: List<MapPlace>, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val context = LocalContext.current
    val density = LocalDensity.current
    val style = PiMapStyle.rememberJson()
    var width by remember { mutableIntStateOf(0) }
    var attempt by remember { mutableIntStateOf(0) }
    val camera = remember(places, width) { if (width == 0) null else PiMapMath.fit(places, width.toFloat(), HEIGHT.toFloat(), EDGE) }
    val key = remember(camera, style) { camera?.let { PiMapPictures.key(it, width, HEIGHT, density.density, style) } }
    var picture by remember(key) { mutableStateOf(key?.let(PiMapPictures::cached)) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, attempt) {
        if (camera == null || picture != null) return@LaunchedEffect
        failed = false
        picture = PiMapPictures.take(context, camera, width, HEIGHT, density.density, style)
        failed = picture == null
    }
    val open = tr("打开地图", "Open the map")
    Box(
        modifier.fillMaxWidth().height(HEIGHT.dp).clipToBounds().background(MaterialTheme.colorScheme.surfaceContainerLow)
            .onSizeChanged { width = with(density) { it.width.toDp().value.roundToInt() } }
            .piClickable(role = Role.Button, onClickLabel = open, haptic = PiHaptic.Click, onClick = onOpen)
            .testTag("map-picture"),
    ) {
        picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        if (camera != null && !failed) {
            val pins = remember(places, camera, width) { PiMapMath.pins(places, camera, width.toFloat(), HEIGHT.toFloat()) }
            for (pin in pins) PiMapPinMark(pin.label, Modifier.pinAt(pin.x, pin.y).clearAndSetSemantics { })
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(PiSpacing.inline).size(36.dp).clip(PiShapes.cardInner).background(palette.cardBg)
                .semantics { contentDescription = open },
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.Maximize2, null, Modifier.size(16.dp), tint = palette.text) }
        if (failed) PiTextAction(tr("地图没有加载出来，重试", "The map didn’t load. Try again"), { attempt++ }, Modifier.align(Alignment.Center))
        else PiMapCredit(Modifier.align(Alignment.BottomEnd).padding(PiSpacing.small))
    }
}

private const val HEIGHT = 176
private const val EDGE = 28f

/** Centres the marker on a point given in dp. */
private fun Modifier.pinAt(x: Float, y: Float) = offset(x.dp, y.dp).layout { measurable, constraints ->
    val mark = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(0, 0) { mark.place(-mark.width / 2, -mark.height / 2) }
}

/** The number of a place, as on the map. */
@Composable
internal fun PiMapPinMark(label: String, modifier: Modifier = Modifier, selected: Boolean = false, quiet: Boolean = false) {
    val palette = PiTheme.palette
    val fill = when { selected -> palette.accent; quiet -> MaterialTheme.colorScheme.surfaceContainerHigh; else -> palette.text }
    Box(
        modifier.clip(PiShapes.chip).background(if (quiet || selected) fill else palette.cardBg).padding(if (quiet) 0.dp else 2.dp)
            .clip(PiShapes.chip).background(fill).widthIn(min = 24.dp).heightIn(min = 24.dp).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = PiType.chipLabel.copy(fontWeight = FontWeight.SemiBold), maxLines = 1,
            color = when { selected -> palette.contrastOn(fill); quiet -> palette.text; else -> palette.cardBg })
    }
}

/** Who drew the map. It has to stay visible wherever one is shown. */
@Composable
internal fun PiMapCredit(modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    Text(PiMapStyle.CREDIT, modifier.clip(PiShapes.tag).background(palette.cardBg.copy(alpha = 0.8f)).padding(horizontal = 5.dp),
        style = PiType.label.copy(fontWeight = FontWeight.Normal), color = palette.muted, maxLines = 1)
}
