package app.pi.studio.feed

import app.pi.studio.agent.AgentJson
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRulesTest {
    private val idea = FeedItem("f-1", "idea", "Plot the light", "I can do this.", added = "2026-12-28T10:00:00Z")
    private val news = FeedItem("f-2", "read", "Meteors on Sunday", "They peak.", url = "https://www.a.example:443/x", added = "2026-12-28T12:00:00Z")

    @Test fun readsWhatTheMacAnswers() {
        val s = AgentJson.decodeFromString<FeedState>("""{"items":[{"id":"f-1","kind":"update","title":"T","body":"B","state":"open","added":"2026-12-28T10:00:00.000Z","key":"signoff:abc","later":1}],"confirmed":true,"interests":[{"id":"i","name":"Night sky","query":"x","from":"y","on":true}],"error":null}""")
        assertEquals("abc", s.items.single().session)
        assertTrue(s.confirmed && s.on && s.interests.single().on)
    }
    @Test fun filters() {
        val saved = news.copy(id = "f-3", state = "saved"); val all = listOf(idea, news, saved)
        fun ids(f: FeedFilter) = all.filter(f::takes).map { it.id }
        assertEquals(listOf("f-1", "f-2", "f-3"), ids(FeedFilter.All))
        assertEquals(listOf("f-1"), ids(FeedFilter.ForYou))
        assertEquals(listOf("f-2", "f-3"), ids(FeedFilter.News))
        assertEquals(listOf("f-3"), ids(FeedFilter.Saved))
    }
    @Test fun theDotIsForWhatCameLater() {
        val s = FeedState(items = listOf(news, idea))
        assertTrue(FeedRules.fresh(s, idea.at)); assertFalse(FeedRules.fresh(s, news.at)); assertFalse(FeedRules.fresh(null, 0))
        assertFalse(FeedRules.fresh(FeedState(items = listOf(news.copy(state = "saved"))), 0))
    }
    @Test fun onlyWebAddresses() {
        assertEquals("a.example", news.site)
        for (bad in listOf("javascript:alert(1)", "intent://x", "file:///x")) { assertNull(news.copy(url = bad).link); assertNull(news.copy(picture = bad).image) }
        assertNull(news.copy(picture = "http://a.example/p.jpg").image)
    }
    @Test fun discussKeepsTheDraft() {
        val text = FeedRules.discuss(news, "Half a thought ")
        assertTrue(text.startsWith("Half a thought\n\n") && "Meteors on Sunday" in text && news.url!! in text)
        assertTrue("f-1" in FeedRules.start(idea))
    }
    @Test fun leavesAtOnceAndTimes() {
        val s = FeedState(items = listOf(news, idea))
        assertEquals(listOf("f-2"), FeedRules.with(s, "f-1", "dismissed").items.map { it.id })
        assertTrue(FeedRules.with(s, "f-1", "doing").items.last().doing)
        val zone = ZoneId.of("America/Phoenix"); val day = LocalDate.of(2026, 12, 28)
        assertEquals("13:00", FeedRules.clock("2026-12-28T20:00:00Z", zone, day))
        assertTrue(FeedRules.clock("2026-12-29T14:00:00Z", zone, day)!!.contains("7:00"))
        assertNull(FeedRules.clock(null))
    }
}
