package app.pi.ui.a2ui

import app.pi.ui.map.MapPlace
import app.pi.ui.map.PiMapMath
import app.pi.ui.map.PiMapStyle
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EverydayLogicTest {
    private fun obj(s: String) = Json.parseToJsonElement(s) as JsonObject
    private fun place(n: Int, lat: Double?, lng: Double?) = MapPlace("p$n", n, "Place $n", lat, lng)

    @Test fun `every place is inside the picture and its margin`() {
        val all = listOf(place(1, 33.4487, -112.0666), place(2, 33.6675, -111.9783), place(3, 33.4195, -112.0722), place(4, 33.5360, -111.9226), place(5, null, null))
        for ((w, h) in listOf(362f to 176f, 392f to 260f, 700f to 500f)) {
            val camera = PiMapMath.fit(all, w, h, 28f)!!
            for (p in all.filter { it.pinned }) {
                val (x, y) = PiMapMath.project(p.lat!!, p.lng!!, camera, w, h)
                assertTrue("$w x $h: $x, $y", x in 27.5f..(w - 27.5f) && y in 27.5f..(h - 27.5f))
            }
        }
        assertNull(PiMapMath.fit(listOf(place(1, null, null)), 362f, 176f, 28f))
        // One place is shown with its surroundings, not at the closest zoom there is.
        val one = PiMapMath.fit(listOf(place(1, 33.4, -112.0)), 362f, 176f, 28f)!!
        assertEquals(14.0, one.zoom, 0.0); assertEquals(33.4, one.lat, 1e-6)
    }

    @Test fun `places that would cover each other share a marker, and none is lost`() {
        val town = listOf(place(1, 33.4487, -112.0666), place(2, 33.4667, -112.0721), place(3, 33.4716, -112.0722), place(4, 33.6675, -111.9783), place(5, 33.4611, -112.0765))
        val camera = PiMapMath.fit(town, 362f, 176f, 28f)!!
        val pins = PiMapMath.pins(town, camera, 362f, 176f)
        assertEquals(listOf(1, 2, 3, 4, 5), pins.flatMap { it.numbers }.sorted())
        assertEquals(listOf("1 +3", "4"), pins.map { it.label })
        assertEquals("1–3", app.pi.ui.map.MapPin(0f, 0f, listOf(1, 2, 3)).label)
        assertEquals("2, 4", app.pi.ui.map.MapPin(0f, 0f, listOf(2, 4)).label)
        for (a in pins) for (b in pins) if (a !== b) assertFalse(kotlin.math.abs(a.x - b.x) < 26 && kotlin.math.abs(a.y - b.y) < 26)
        assertEquals(1, PiMapMath.pins(List(9) { place(it + 1, 33.4, -112.0) }, camera, 362f, 176f).size)
    }

    @Test fun `positions that cannot be real are not pinned, and the place stays`() {
        val p = EverydayLogic.places(listOf(obj("""{"name":"A","lat":"33.4","lng":-112}"""), obj("""{"name":"B","lat":0,"lng":0}"""), obj("""{"name":"C","lat":133,"lng":5}"""), obj("""{"name":" "}"""), obj("""{"name":"D","caution":true,"tags":["Free",3]}""")))
        assertEquals(listOf(1, 2, 3, 4), p.map { it.number })
        assertEquals(listOf(true, false, false, false), p.map { it.pinned })
        assertEquals(listOf("Free", "3"), p.last().tags); assertTrue(p.last().caution)
    }

    @Test fun `routes name the place, and visit the stops in order`() {
        val a = place(1, 33.4, -112.0).copy(address = "600 E Washington St, Phoenix"); val b = place(2, 33.5, -112.1)
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=Place+1%2C+600+E+Washington+St%2C+Phoenix", PiMapMath.routeUrl(listOf(a)))
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=33.5%2C-112.1&waypoints=Place+1%2C+600+E+Washington+St%2C+Phoenix", PiMapMath.routeUrl(listOf(a, b)))
        assertNull(PiMapMath.routeUrl(emptyList()))
    }

    @Test fun `the map style is valid and names one source`() {
        val c = PiMapStyle.Colors("#111111", "#222222", "#333333", "#444444", "#555555", "#666666", "#777777", "#888888")
        val style = obj(PiMapStyle.json(c, "name:en"))
        assertEquals(setOf("map"), style["sources"]!!.jsonObject.keys)
        val layers = style["layers"]!!.jsonArray.map { it.jsonObject }
        assertEquals(layers.size, layers.map { it["id"]!!.jsonPrimitive.content }.toSet().size)
        for (l in layers.drop(1)) assertEquals("map", l["source"]!!.jsonPrimitive.content)
        assertTrue("OpenStreetMap" in PiMapStyle.CREDIT && "OpenMapTiles" in PiMapStyle.CREDIT)
    }

    @Test fun clocks() {
        assertEquals(listOf(990, 540, 990, 0, 720, 1440, null, null, null), listOf("16:30", "9", "4:30 PM", "12 am", "12 p.m.", "24:00", "25:00", "noon", null).map(EverydayLogic::minutes))
        assertEquals(listOf("4:30 PM", "12 AM", "12 PM", "9 AM"), listOf(990, 0, 720, 540).map { EverydayLogic.clock(it, false) })
        assertEquals("16:30", EverydayLogic.clock(990, true))
    }

    @Test fun `days are counted from the phone's date`() {
        val due = EverydayLogic.dateTime("2026-12-24T17:00")!!
        assertEquals(10, EverydayLogic.daysLeft(due, LocalDateTime.of(2026, 12, 14, 23, 0)))
        assertEquals(0, EverydayLogic.daysLeft(due, LocalDateTime.of(2026, 12, 24, 16, 59)))
        assertNull(EverydayLogic.daysLeft(due, LocalDateTime.of(2026, 12, 24, 17, 1)))
        // Without a time the whole day counts.
        assertEquals(0, EverydayLogic.daysLeft(EverydayLogic.dateTime("2026-12-24")!!, LocalDateTime.of(2026, 12, 24, 22, 0)))
        assertNull(EverydayLogic.dateTime("next week"))
        val trip = (11..15).map { LocalDate.of(2026, 11, it) }
        assertEquals(listOf(0, 3, 4), listOf(1, 14, 30).map { EverydayLogic.openOn(trip, LocalDate.of(2026, 11, it)) })
    }

    @Test fun `a visit that does not fit the opening hours is noticed`() {
        val s = EverydayLogic.stops(listOf(
            obj("""{"name":"Fits","open":"9:00","close":"14:00","from":"11:00","to":"13:00"}"""),
            obj("""{"name":"Late","open":"9:00","close":"14:00","from":"13:00","to":"14:30"}"""),
            obj("""{"name":"Early","open":"10:00","close":"17:00","from":"9:30"}"""),
            obj("""{"name":"Unknown","from":"16:00"}"""),
        ))
        assertEquals(listOf(false, true, true, false), s.map { it.clash })
        assertEquals(480..1020, EverydayLogic.span(s))
        assertTrue(EverydayLogic.span(emptyList()).let { it.last > it.first })
    }

    @Test fun `money is added in cents`() {
        val before = Locale.getDefault(); Locale.setDefault(Locale.US)
        try {
            assertEquals("$0.30", EverydayLogic.money(EverydayLogic.total(listOf(0.1, 0.2)), "$"))
            assertEquals("$1,105.20", EverydayLogic.money(EverydayLogic.total(listOf(1065.0, 5.2, 35.0)), "$"))
            assertEquals("−$5.00", EverydayLogic.money(-5.0, "$"))
            assertEquals(listOf("$95", "$95.50", "$1,000", "12 EUR"), listOf(EverydayLogic.price(95.0, "$"), EverydayLogic.price(95.5, "$"), EverydayLogic.price(1000.0, "$"), EverydayLogic.price(12.0, "EUR")))
        } finally { Locale.setDefault(before) }
        assertTrue(EverydayLogic.along(90.0, 90.0, 105.0) < EverydayLogic.along(95.0, 90.0, 105.0)); assertEquals(0.5f, EverydayLogic.along(5.0, 5.0, 5.0))
    }

    @Test fun `mail - only what says what to do, one name once, and links only to the web`() {
        val mails = EverydayLogic.mails(listOf(
            obj("""{"id":"a","ask":" Pick a day ","from":"Dana","due":"2026-12-26","quote":"“Tuesday or Thursday?”","url":"https://mail.example.test/a"}"""),
            obj("""{"id":"b","from":"Nobody"}"""), obj("""{"id":"a","ask":"Twice"}"""), obj("""{"ask":"Open it","url":"http://x"}"""),
        ))
        assertEquals(listOf("a" to "Pick a day", "3" to "Open it"), mails.map { it.id to it.ask })
        assertEquals("Tuesday or Thursday?", mails[0].quote)
        assertNull(mails[1].url)
        assertEquals(EverydayLogic.MAX_MAILS, EverydayLogic.mails(List(20) { obj("""{"ask":"Do $it"}""") }).size)
    }

    @Test fun `mail - the steps are the agent's, as he wrote them, and the app adds none`() {
        val mail = EverydayLogic.mails(listOf(obj("""{"ask":"Renews for $50","options":[{"label":"Cancel it"},"Let it renew",{"label":"Ask for less","text":" Hi "},{"label":"Open the account","url":"https://a.example.test"},{"label":"Bad link","url":"http://x"},{"label":"Cancel it","text":"twice"},{"text":"no label"},{"label":" "},7]}"""))).single()
        assertEquals(listOf("Cancel it", "Let it renew", "Ask for less", "Open the account", "Bad link"), mail.options.map { it.label })
        assertEquals(listOf(null, null, "Hi", null, null), mail.options.map { it.text })
        assertEquals("only the web", listOf("https://a.example.test"), mail.options.mapNotNull { it.url })
        assertTrue(EverydayLogic.mails(listOf(obj("""{"ask":"Read it"}"""))).single().options.isEmpty())
    }

    @Test fun `mail - the next undecided one is open unless he picked or closed`() {
        val mails = EverydayLogic.mails(List(3) { obj("""{"id":"m$it","ask":"Do $it"}""") })
        assertEquals("m0", EverydayLogic.openMail(mails, emptySet(), null))
        assertEquals("m2", EverydayLogic.openMail(mails, setOf("m0", "m1"), null))
        assertEquals("m2", EverydayLogic.openMail(mails, emptySet(), "m2"))
        assertNull("closed", EverydayLogic.openMail(mails, emptySet(), ""))
        assertNull("decided meanwhile", EverydayLogic.openMail(mails, setOf("m1"), "m1"))
        assertNull(EverydayLogic.openMail(mails, setOf("m0", "m1", "m2"), null))
    }

    @Test fun `mail - a date in words`() {
        val today = LocalDate.of(2026, 12, 30)
        assertEquals(listOf(EverydayLogic.Due.Passed, EverydayLogic.Due.Today, EverydayLogic.Due.Tomorrow, EverydayLogic.Due.Week, EverydayLogic.Due.Later, EverydayLogic.Due.None),
            listOf("2026-12-29", "2026-12-30", "2026-12-31", "2027-01-05", "2027-01-06", null).map { EverydayLogic.due(EverydayLogic.date(it), today) })
    }
}
