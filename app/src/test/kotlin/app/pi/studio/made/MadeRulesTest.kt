package app.pi.studio.made

import app.pi.studio.agent.AgentJson
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** openspec made-things-gallery: what the gallery shows, without drawing. */
class MadeRulesTest {
    @Before fun english() = Locale.setDefault(Locale.US)
    private val zone = ZoneId.of("America/Phoenix")
    private fun at(s: String) = java.time.OffsetDateTime.parse(s + "T12:00:00-07:00").toInstant().toEpochMilli()
    /** A Monday. */
    private val now = Instant.ofEpochMilli(at("2026-12-28"))
    private fun thing(name: String, type: String, day: String, by: String = "Alex", made: String = day, pinned: Boolean = false, archived: Boolean = false) =
        MadeThing("$type:$name", type, name, "The $name", by, at(made), at(day), "1", pinned, archived)
    private val all = listOf(
        thing("Plans", "report", "2026-12-28", "Maple"), thing("apples", "space", "2026-12-21", made = "2026-11-02", pinned = true), thing("Trip", "card", "2026-12-20"), thing("Walk", "report", "2026-12-27", "Maple"), thing("Rain", "card", "2026-12-22"),
        thing("Boat", "space", "2026-11-30"), thing("Moon", "card", "2025-12-23"), thing("Old", "space", "2026-12-23", archived = true),
    )
    private fun show(look: MadeLook = MadeLook(), found: Boolean = false, of: List<MadeThing> = all) = MadeRules.sections(of, look, found, now, zone).map { s -> s.title to s.items.map { it.name } }

    @Test fun `pinned first, then by date`() = assertEquals(
        listOf("Pinned" to listOf("apples"), "Today" to listOf("Plans"), "Yesterday" to listOf("Walk"), "Past 7 days" to listOf("Rain"), "Earlier in December" to listOf("Trip"), "November" to listOf("Boat"), "December 2025" to listOf("Moon")), show())

    @Test fun `names are found on the phone, by every word`() {
        assertEquals(setOf("report:Walk"), MadeRules.named(all, "walk"))
        assertEquals("the title too, in any order", setOf("space:Boat"), MadeRules.named(all, " boat  THE "))
        assertEquals(emptySet<String>(), MadeRules.named(all, "walk boat"))
    }

    @Test fun `a filter gives one list and says how many`() {
        assertEquals(listOf("2 spaces, last changed first" to listOf("apples", "Boat")), show(MadeLook(type = "space")))
        assertEquals(listOf("2 spaces in the past 30 days, last changed first" to listOf("apples", "Boat")), show(MadeLook(type = "space", since = MadeSince.Month)))
        assertEquals(listOf("2 things by Maple, last changed first" to listOf("Plans", "Walk")), show(MadeLook(by = "Maple")))
        assertEquals(listOf("1 archived, last changed first" to listOf("Old")), show(MadeLook(archived = true)))
        assertEquals(listOf("3 things in the past 7 days, last changed first" to listOf("Plans", "Walk", "Rain")), show(MadeLook(since = MadeSince.Week)))
        assertTrue(show(MadeLook(type = "report", by = "Alex")).isEmpty())
        assertEquals(listOf("2 results" to listOf("Plans", "Boat")), show(found = true, of = listOf(all[0], all.first { it.name == "Boat" })))
    }

    @Test fun `sorting and grouping`() {
        assertEquals(listOf("Pinned" to listOf("apples"), "By name" to listOf("Boat", "Moon", "Plans", "Rain", "Trip", "Walk")), show(MadeLook(sort = MadeSort.Name)))
        // Made in November, although it changed this week.
        assertEquals(listOf("Boat"), show(MadeLook(type = "space", since = MadeSince.Month, sort = MadeSort.Made)).single().second)
        assertEquals(listOf("Pinned", "Spaces", "Reports", "Cards"), show(MadeLook(group = MadeGroup.Type)).map { it.first })
        assertEquals(listOf("Pinned", "Alex", "Maple"), show(MadeLook(group = MadeGroup.Who)).map { it.first })
        assertEquals(listOf("Pinned", "Last changed first"), show(MadeLook(group = MadeGroup.None)).map { it.first })
    }

    @Test fun `only filters that find something are offered`() {
        assertEquals(listOf("space", "card"), MadeRules.types(all.filter { it.type != "report" })); assertEquals(listOf("Alex", "Maple"), MadeRules.people(all))
        assertEquals(listOf("report"), MadeRules.types(listOf(all[0], all.last())))
    }

    @Test fun `days in words`() {
        for ((day, words) in listOf("2026-12-28" to "today", "2026-12-27" to "yesterday", "2026-12-25" to "Friday", "2026-12-03" to "December 3")) assertEquals(words, MadeRules.changed(at(day), now, zone))
    }

    @Test fun `what the Mac sends is read, and a card can only load`() {
        val t = AgentJson.decodeFromString<MadeThing>("""{"key":"space:list-0a1b","type":"space","name":"List","title":"My list","by":"Alex","made":1,"changed":2,"rev":"4","pinned":true,"new":1}""")
        assertEquals("list-0a1b", t.space); assertTrue(t.pinned); assertEquals(null, t.copy(type = "card").space)
val asked = mutableListOf<String>(); val link = onlyLoads { name, _ -> asked += name; JsonPrimitive(1) }
        fun call(command: String, name: String) = runBlocking { runCatching { link.call(command, JsonObject(mapOf("name" to JsonPrimitive(name), "args" to JsonObject(emptyMap()))), null) } }
        for (name in listOf("spaceSave", "routineSet", "routineSave", "outboxMark", "feedSet")) assertTrue(name, call("a2ui.call", name).isFailure)
        assertTrue(call("a2ui.action", "routineLoad").isFailure); assertTrue(call("a2ui.call", "routineLoad").isSuccess); assertEquals(listOf("routineLoad"), asked)
    }
}
