package app.pi.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.pi.ui.theme.PiTheme
import app.pi.ui.theme.contrastOn
import kotlin.math.hypot
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** A map view follows the screen's life: it holds a renderer that must be started, paused and destroyed. */
private class MapHolder(context: Context, land: Int) {
    val view: MapView
    private var level = 0

    init {
        MapLibre.getInstance(context.applicationContext)
        // A texture moves with the window it is in; a surface would show through it.
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true).logoEnabled(false).attributionEnabled(false)
            .compassEnabled(false).rotateGesturesEnabled(false).tiltGesturesEnabled(false).foregroundLoadColor(land)
        view = MapView(context, options)
        view.onCreate(null)
    }

    fun follow(state: Lifecycle.State) {
        val want = when { state >= Lifecycle.State.RESUMED -> 2; state >= Lifecycle.State.STARTED -> 1; else -> 0 }
        while (level < want) { if (level == 0) view.onStart() else view.onResume(); level++ }
        while (level > want) { if (level == 2) view.onPause() else view.onStop(); level-- }
    }
    fun end() { follow(Lifecycle.State.CREATED); view.onDestroy() }
}

private const val PINS = "pins"
private const val EASE_MS = 320

/** The map itself. [selected] is a place's number; [clear] is the part of the view that nothing covers. */
@Composable
internal fun PiLiveMap(places: List<MapPlace>, selected: Int?, onSelect: (Int) -> Unit, clear: PaddingValues, modifier: Modifier = Modifier) {
    val palette = PiTheme.palette
    val context = LocalContext.current
    val density = LocalDensity.current
    val life = LocalLifecycleOwner.current.lifecycle
    val style = PiMapStyle.rememberJson()
    val holder = remember { MapHolder(context, palette.cardBg.toArgb()) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var drawn by remember { mutableStateOf<Style?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val choose by rememberUpdatedState(onSelect)

    DisposableEffect(holder, life) {
        val watch = LifecycleEventObserver { _, event -> if (event != Lifecycle.Event.ON_DESTROY) holder.follow(event.targetState) }
        life.addObserver(watch)
        onDispose { life.removeObserver(watch); holder.end() }
    }
    LaunchedEffect(holder) {
        holder.view.getMapAsync { m ->
            map = m
            m.addOnMapClickListener { at ->
                val tap = m.projection.toScreenLocation(at)
                val reach = with(density) { 28f * this.density }
                val near = m.queryRenderedFeatures(RectF(tap.x - reach, tap.y - reach, tap.x + reach, tap.y + reach), PINS)
                    .minByOrNull { f ->
                        val p = f.geometry() as Point
                        val s = m.projection.toScreenLocation(LatLng(p.latitude(), p.longitude()))
                        hypot(s.x - tap.x, s.y - tap.y)
                    }
                near?.getNumberProperty("n")?.toInt()?.let(choose)
                near != null
            }
        }
    }
    val colors = PinColors(palette.text, palette.cardBg, palette.accent, palette.contrastOn(palette.accent))
    LaunchedEffect(map, style, colors) {
        val m = map ?: return@LaunchedEffect
        drawn = null
        val builder = Style.Builder().fromJson(style).withSource(GeoJsonSource(PINS)).withLayer(
            SymbolLayer(PINS, PINS).withProperties(
                PropertyFactory.iconImage(Expression.get("icon")),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                // The chosen one lies on top, then the lower numbers.
                PropertyFactory.symbolSortKey(Expression.get("order")),
            ),
        )
        m.setStyle(builder) { drawn = it }
    }
    LaunchedEffect(drawn, places, selected) {
        val s = drawn ?: return@LaunchedEffect
        val features = places.filter { it.pinned }.map { p ->
            val on = p.number == selected
            val icon = "pin-${p.number}-$on"
            if (s.getImage(icon) == null) s.addImage(icon, pinBitmap("${p.number}", on, colors, context.resources.displayMetrics.densityDpi))
            Feature.fromGeometry(Point.fromLngLat(p.lng!!, p.lat!!)).apply {
                addNumberProperty("n", p.number); addStringProperty("icon", icon); addNumberProperty("order", if (on) 1000 else 500 - p.number)
            }
        }
        (s.getSource(PINS) as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }
    // Every place in view at first, and again when the filter changes; after that the owner moves the map.
    LaunchedEffect(map, places, size, clear) {
        val m = map ?: return@LaunchedEffect
        if (size == IntSize.Zero) return@LaunchedEffect
        // The layout may be scaled (`ProvidePiUiScale`), the map never is: it counts in the screen's own dp.
        fun px(dp: androidx.compose.ui.unit.Dp) = with(density) { dp.roundToPx() }
        val screen = context.resources.displayMetrics.density
        val (l, t) = px(clear.calculateStartPadding(LayoutDirection.Ltr)) to px(clear.calculateTopPadding())
        val (r, b) = px(clear.calculateEndPadding(LayoutDirection.Ltr)) to px(clear.calculateBottomPadding())
        m.setPadding(l, t, r, b)
        PiMapMath.fit(places, (size.width - l - r) / screen, (size.height - t - b) / screen, 36f)?.let {
            m.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder().target(LatLng(it.lat, it.lng)).zoom(it.zoom).build()))
        }
    }
    // Only a choice moves the map; with a new filter all of its places are shown instead.
    var last by remember { mutableStateOf(places to selected) }
    LaunchedEffect(places, selected) {
        val before = last
        last = places to selected
        if (before.first != places || before.second == selected) return@LaunchedEffect
        val p = places.firstOrNull { it.number == selected && it.pinned } ?: return@LaunchedEffect
        map?.easeCamera(CameraUpdateFactory.newLatLng(LatLng(p.lat!!, p.lng!!)), EASE_MS)
    }
    AndroidView({ holder.view }, modifier.onSizeChanged { size = it })
}

private data class PinColors(val fill: Color, val ink: Color, val accent: Color, val onAccent: Color)

private fun pinBitmap(label: String, on: Boolean, c: PinColors, dpi: Int): Bitmap {
    val d = dpi / 160f
    val high = (if (on) 38f else 30f) * d
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (if (on) c.onAccent else c.ink).toArgb(); textSize = (if (on) 15f else 13f) * d; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
    }
    val wide = maxOf(high, text.measureText(label) + 14f * d)
    val bitmap = Bitmap.createBitmap(wide.toInt(), high.toInt(), Bitmap.Config.ARGB_8888).apply { density = dpi }
    val canvas = Canvas(bitmap)
    val rim = 2f * d
    canvas.drawRoundRect(0f, 0f, wide, high, high / 2, high / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.ink.toArgb() })
    canvas.drawRoundRect(rim, rim, wide - rim, high - rim, high / 2, high / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (if (on) c.accent else c.fill).toArgb() })
    canvas.drawText(label, wide / 2, high / 2 - (text.ascent() + text.descent()) / 2, text)
    return bitmap
}
