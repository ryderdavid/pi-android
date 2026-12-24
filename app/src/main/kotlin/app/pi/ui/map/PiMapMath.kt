package app.pi.ui.map

import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/** A numbered place. Without [lat] and [lng] it is listed and not pinned. */
data class MapPlace(
    val id: String,
    val number: Int,
    val name: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val hours: String? = null,
    /** It closes early, or the hours are not confirmed: worth a second look. */
    val caution: Boolean = false,
    val detail: String? = null,
    /** Where the facts come from, and when they were read. */
    val source: String? = null,
    val address: String? = null,
    val tags: List<String> = emptyList(),
) {
    val pinned: Boolean get() = lat != null && lng != null
}

data class MapCamera(val lat: Double, val lng: Double, val zoom: Double)

/** One marker of the still map: a place, or several that would overlap. */
data class MapPin(val x: Float, val y: Float, val numbers: List<Int>) {
    /** "7", "1–5" or "2, 4". */
    val label: String get() = when {
        numbers.size == 1 -> "${numbers[0]}"
        numbers.last() - numbers.first() == numbers.size - 1 -> "${numbers.first()}–${numbers.last()}"
        numbers.size == 2 -> numbers.joinToString(", ")
        else -> "${numbers.first()} +${numbers.size - 1}"
    }
}

/** Web Mercator at MapLibre's scale: the world is 512 px wide at zoom 0. */
object PiMapMath {
    private const val TILE = 512.0
    const val MAX_LAT = 85.0
    private const val CLOSEST = 14.0

    fun valid(lat: Double?, lng: Double?): Boolean =
        lat != null && lng != null && abs(lat) <= MAX_LAT && abs(lng) <= 180.0 && !(lat == 0.0 && lng == 0.0)

    private fun worldX(lng: Double) = (lng + 180.0) / 360.0
    private fun worldY(lat: Double) = (1 - ln(tan(lat * PI / 180) + 1 / kotlin.math.cos(lat * PI / 180)) / PI) / 2

    /** The camera that shows every pinned place inside a [width] × [height] dp view with [pad] dp around. */
    fun fit(places: List<MapPlace>, width: Float, height: Float, pad: Float): MapCamera? {
        val at = places.filter { it.pinned }.ifEmpty { return null }
        val xs = at.map { worldX(it.lng!!) }; val ys = at.map { worldY(it.lat!!) }
        val spanX = xs.max() - xs.min(); val spanY = ys.max() - ys.min()
        val room = { size: Float -> (size - 2 * pad).coerceAtLeast(24f).toDouble() }
        val zoom = min(
            if (spanX > 0) log2(room(width) / (spanX * TILE)) else CLOSEST,
            if (spanY > 0) log2(room(height) / (spanY * TILE)) else CLOSEST,
        ).coerceIn(1.0, CLOSEST)
        val y = (ys.max() + ys.min()) / 2
        return MapCamera(lat = atan(sinh(PI * (1 - 2 * y))) * 180 / PI, lng = (xs.max() + xs.min()) / 2 * 360 - 180, zoom = zoom)
    }

    /** Where a position is drawn, in dp from the view's top left corner. */
    fun project(lat: Double, lng: Double, camera: MapCamera, width: Float, height: Float): Pair<Float, Float> {
        val scale = TILE * 2.0.pow(camera.zoom)
        return ((worldX(lng) - worldX(camera.lng)) * scale + width / 2).toFloat() to ((worldY(lat) - worldY(camera.lat)) * scale + height / 2).toFloat()
    }

    /** The markers of the still map. Places closer than [reach] dp share one, in the middle of them. */
    fun pins(places: List<MapPlace>, camera: MapCamera, width: Float, height: Float, reach: Float = 26f): List<MapPin> {
        var groups = places.filter { it.pinned }.map { p ->
            val (x, y) = project(p.lat!!, p.lng!!, camera, width, height)
            MapPin(x, y, listOf(p.number))
        }
        while (true) {
            val pair = groups.indices.firstNotNullOfOrNull { i ->
                (i + 1 until groups.size).firstOrNull { j ->
                    // A marker with a longer label is wider.
                    val wide = reach + 8f * (groups[i].label.length + groups[j].label.length - 2) / 2
                    abs(groups[i].x - groups[j].x) < wide && abs(groups[i].y - groups[j].y) < reach
                }?.let { i to it }
            } ?: return groups.sortedBy { it.numbers.first() }
            val (a, b) = groups[pair.first] to groups[pair.second]
            val n = a.numbers.size + b.numbers.size
            val joined = MapPin((a.x * a.numbers.size + b.x * b.numbers.size) / n, (a.y * a.numbers.size + b.y * b.numbers.size) / n, (a.numbers + b.numbers).sorted())
            groups = groups.filterIndexed { k, _ -> k != pair.first && k != pair.second } + joined
        }
    }

    private fun target(p: MapPlace): String = when {
        !p.address.isNullOrBlank() -> if (p.address.contains(p.name, ignoreCase = true)) p.address else "${p.name}, ${p.address}"
        p.pinned -> "${p.lat},${p.lng}"
        else -> p.name
    }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Google Maps with the route to [stops], in order, from where the owner is. */
    fun routeUrl(stops: List<MapPlace>): String? {
        if (stops.isEmpty()) return null
        val via = stops.dropLast(1).takeLast(9)
        return "https://www.google.com/maps/dir/?api=1&destination=" + enc(target(stops.last())) +
            if (via.isEmpty()) "" else "&waypoints=" + enc(via.joinToString("|", transform = ::target))
    }
}
