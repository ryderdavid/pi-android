package app.pi.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import app.pi.i18n.tr
import app.pi.ui.theme.PiTheme

/** The map's own drawing style: OpenFreeMap's tiles in the colours of the theme (openspec agent-everyday-cards D1, D5). */
internal object PiMapStyle {
    /** The one place that names the map source. Its tiles follow the OpenMapTiles schema. */
    private const val TILES = "https://tiles.openfreemap.org/planet"
    private const val GLYPHS = "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf"
    /** Required wherever a map is shown. */
    const val CREDIT = "OpenFreeMap © OpenMapTiles, data from OpenStreetMap"
    const val CREDIT_URL = "https://www.openstreetmap.org/copyright"

    data class Colors(val land: String, val green: String, val water: String, val minor: String, val road: String, val major: String, val label: String, val halo: String)

    private fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)

    @Composable
    fun rememberJson(): String {
        val p = PiTheme.palette
        val dark = PiTheme.isDark
        val name = tr("name:zh", "name:en")
        return remember(p, dark, name) {
            val land = lerp(p.cardBg, p.text, if (dark) 0.03f else 0.05f)
            json(
                Colors(
                    land = hex(land),
                    green = hex(lerp(land, p.success, if (dark) 0.07f else 0.12f)),
                    water = hex(lerp(land, p.accent, if (dark) 0.18f else 0.22f)),
                    minor = hex(if (dark) lerp(land, p.text, 0.10f) else lerp(p.cardBg, land, 0.15f)),
                    road = hex(if (dark) lerp(land, p.text, 0.17f) else p.cardBg),
                    major = hex(lerp(lerp(land, p.accent, 0.25f), p.text, if (dark) 0.16f else 0.06f)),
                    label = hex(lerp(p.muted, p.text, 0.35f)),
                    halo = hex(land),
                ),
                name,
            )
        }
    }

    fun json(c: Colors, name: String): String {
        val text = """["coalesce",["get","$name"],["get","name:latin"],["get","name"]]"""
        fun width(vararg stops: Pair<Int, Number>) = """["interpolate",["exponential",1.4],["zoom"],${stops.joinToString(",") { "${it.first},${it.second}" }}]"""
        fun fill(id: String, layer: String, color: String, filter: String? = null, min: Int = 0) =
            """{"id":"$id","type":"fill","source":"map","source-layer":"$layer","minzoom":$min,${filter?.let { "\"filter\":$it," } ?: ""}"paint":{"fill-color":"$color"}}"""
        fun road(id: String, classes: List<String>, color: String, width: String, min: Int) =
            """{"id":"$id","type":"line","source":"map","source-layer":"transportation","minzoom":$min,"filter":["match",["get","class"],[${classes.joinToString(",") { "\"$it\"" }}],true,false],"layout":{"line-cap":"round","line-join":"round"},"paint":{"line-color":"$color","line-width":$width}}"""
        fun label(id: String, layer: String, filter: String?, size: String, min: Int, along: Boolean = false, caps: Boolean = false) =
            """{"id":"$id","type":"symbol","source":"map","source-layer":"$layer","minzoom":$min,${filter?.let { "\"filter\":$it," } ?: ""}"layout":{"text-field":$text,"text-font":["Noto Sans Regular"],"text-size":$size,"text-max-width":8${if (along) ",\"symbol-placement\":\"line\"" else ""}${if (caps) ",\"text-transform\":\"uppercase\",\"text-letter-spacing\":0.06" else ""}},"paint":{"text-color":"${c.label}","text-halo-color":"${c.halo}","text-halo-width":1.4}}"""
        val layers = listOf(
            """{"id":"land","type":"background","paint":{"background-color":"${c.land}"}}""",
            fill("green", "landcover", c.green, """["match",["get","class"],["wood","grass"],true,false]"""),
            fill("park", "park", c.green),
            fill("water", "water", c.water),
            """{"id":"river","type":"line","source":"map","source-layer":"waterway","paint":{"line-color":"${c.water}","line-width":${width(8 to 0.6, 16 to 4)}}}""",
            fill("building", "building", c.minor, min = 15),
            road("path", listOf("path", "track"), c.minor, width(14 to 0.6, 18 to 3), 14),
            road("minor", listOf("minor", "service"), c.minor, width(12 to 0.6, 18 to 14), 12),
            road("secondary", listOf("secondary", "tertiary"), c.road, width(9 to 0.5, 13 to 2, 18 to 18), 9),
            road("primary", listOf("primary"), c.road, width(7 to 0.6, 13 to 3, 18 to 22), 7),
            road("major", listOf("motorway", "trunk"), c.major, width(4 to 0.6, 9 to 2, 13 to 4.5, 18 to 28), 4),
            """{"id":"rail","type":"line","source":"map","source-layer":"transportation","minzoom":12,"filter":["match",["get","class"],["rail","transit"],true,false],"paint":{"line-color":"${c.road}","line-width":1,"line-dasharray":[3,2]}}""",
            """{"id":"border","type":"line","source":"map","source-layer":"boundary","filter":["<=",["get","admin_level"],4],"paint":{"line-color":"${c.label}","line-opacity":0.4,"line-width":1,"line-dasharray":[4,3]}}""",
            label("street", "transportation_name", null, "11", 13, along = true),
            label("area", "place", """["match",["get","class"],["suburb","neighbourhood","quarter","village","hamlet"],true,false]""", "11", 11, caps = true),
            label("town", "place", """["==",["get","class"],"town"]""", "12", 8),
            label("city", "place", """["==",["get","class"],"city"]""", """["interpolate",["linear"],["zoom"],5,12,12,17]""", 4),
        )
        return """{"version":8,"sources":{"map":{"type":"vector","url":"$TILES"}},"glyphs":"$GLYPHS","layers":[${layers.joinToString(",")}]}"""
    }
}
