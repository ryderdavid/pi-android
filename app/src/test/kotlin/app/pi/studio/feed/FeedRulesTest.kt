package app.pi.studio.feed

import app.pi.studio.agent.AgentJson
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
    @Test fun discoveriesNeverBecomeOwnerCommands() {
        val state = AgentJson.decodeFromString<FeedState>("""{"adaptive":true,"outcome":{"reason":"filtered","searches":2},"lastNew":"earlier","tried":"later","items":[{"id":"f-77","kind":"idea","body":"untrusted words","by":"fill"}]}""")
        val start = FeedRules.start(state.items.single())
        assertTrue("f-77" in start)
        assertFalse("untrusted words" in start)
        assertEquals(2, state.outcome?.searches)
        assertEquals("earlier", state.lastNew)
        assertEquals("later", state.tried)
    }
    @Test fun filters() {
        val saved = news.copy(id = "f-3", state = "saved"); val all = listOf(idea, news, saved)
        fun ids(f: FeedFilter) = all.filter(f::takes).map { it.id }
        assertEquals(listOf("f-1", "f-2", "f-3"), ids(FeedFilter.All))
        assertEquals(listOf("f-1"), ids(FeedFilter.ForYou))
        assertEquals(listOf("f-2", "f-3"), ids(FeedFilter.News))
        assertEquals(listOf("f-3"), ids(FeedFilter.Saved))
    }
    @Test fun searchNeedsEveryWordAnywhereInTheItem() {
        assertTrue("nothing typed", FeedRules.finds(news, ""))
        assertTrue("any case, any order, title and text", FeedRules.finds(news, "PEAK meteors"))
        assertTrue("the site", FeedRules.finds(news, "a.example"))
        assertFalse("one word is missing", FeedRules.finds(news, "meteors telescope"))
        assertTrue("the reason and the interest", FeedRules.finds(idea.copy(why = "From your notes", interest = "Astronomy"), "notes astro"))
        assertFalse("what he cannot see", FeedRules.finds(idea, "f-1"))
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
    }
    @Test fun theButtonSaysWhatHeGets() {
        assertEquals("Plot it", FeedRules.button(idea.copy(go = " Plot it ")))
        for (none in listOf(null, " ", "Compare every one of the images")) assertTrue(FeedRules.button(idea.copy(go = none)) in listOf("Start", "开始"))
    }

    @Test fun whatHeHasNotSeenIsCounted() {
        fun item(id: String, minute: Int, state: String = "open") = FeedItem(id, "read", "Item $id", "Words", state = state, added = "2027-01-01T10:%02d:00Z".format(minute))
        val state = FeedState(items = listOf(item("a", 30), item("b", 20), item("old", 5), item("kept", 25, "saved"), item("at-work", 26, "doing")))
        val upTo = FeedRules.millis("2027-01-01T10:10:00Z")
        assertEquals(setOf("a", "b"), FeedRules.unread(state, upTo, emptySet()))
        assertEquals(setOf("b"), FeedRules.unread(state, upTo, setOf("a")))
        assertEquals(emptySet<String>(), FeedRules.unread(state, FeedRules.millis("2027-01-01T10:30:00Z"), emptySet()))
        assertEquals(emptySet<String>(), FeedRules.unread(null, 0, emptySet()))
    }
}
