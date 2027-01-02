package app.pi.goldens

import app.pi.studio.agent.AboutContent
import app.pi.studio.agent.AboutState
import app.pi.studio.agent.ProfileClaim
import app.pi.studio.agent.AgentModel
import app.pi.studio.agent.AgentModelChoice
import app.pi.studio.agent.AgentModelSheet
import app.pi.studio.agent.AgentStore
import app.pi.studio.agent.CrewChat
import app.pi.studio.agent.InTabs
import app.pi.studio.feed.FeedInterest
import app.pi.studio.feed.FeedItem
import app.pi.studio.feed.FeedState
import app.pi.studio.feed.FeedStore
import app.pi.studio.made.MadeStore
import app.pi.studio.made.MadeThing
import app.pi.studio.team.TeamMember
import app.pi.studio.team.TeamModel
import app.pi.studio.team.TeamNote
import app.pi.studio.team.TeamState
import app.pi.studio.team.TeamStore
import app.pi.ui.navigation.AppTab
import app.pi.ui.navigation.AppTabs

private fun Stage.tab(tab: AppTab, view: () -> Unit) = onMain { AgentStore.resetForTest(context); view(); AppTabs.place = tab }
private fun agentsTab(id: String, title: String, view: () -> Unit, pages: Boolean = false, then: Stage.() -> Unit = {}) = Golden("agents/$id", title, pages, { tab(AppTab.Agents) { view(); poke(AgentStore, "page", HIS_PAGE.copy(about = true)) } }, then) { InTabs() }

private val WORKING = mapOf("tilly" to "finished", "pavo" to "running", "silverbrook" to "running")
private val ROLES = mapOf("silverbrook" to "Astronomy and science", "pavo" to "Family and outings", "tilly" to "House and workshop", "iverlyn" to "Research and briefings", "fableton" to "Finances")
private val TEAM = TeamState(
    CREW.map { (id, name) ->
        TeamMember(id, name, ROLES.getValue(id), "School, camps and activities, childcare, days out and trips, restaurants, dinners for two.",
            "Gentle, careful and well prepared, the one who thinks of the water bottle. One plan and not a list, with one way out if it goes wrong.", "b",
            model = if (id == "iverlyn") "lyra/lyra-pro" else null, pronouns = if (id == "tilly" || id == "fableton") "she" else "he",
            notes = listOf("The lake road is closed on the first Monday of the month.", "Lunch by noon, or the day goes wrong.", "The picnic tables on the east side have shade.").map { TeamNote("", it) })
    },
    models = listOf(TeamModel("studio/orion-large", "Orion Large", "Studio"), TeamModel("lyra/lyra-pro", "Lyra Pro", "Lyra")),
)
private fun teamPage(id: String, title: String, pages: Boolean = false, then: Stage.() -> Unit = {}) = agentsTab(id, title, { assistant(mapOf("tilly" to "running", "pavo" to "finished")) }, pages) {
    onMain { TeamStore.showForTest(TEAM) }; press("agent-team"); runCatching { press("team-menu:team") }; onMain { TeamStore.showForTest(TEAM) }; settle(); then()
}
private fun memberPage(id: String, title: String, pages: Boolean = false, then: Stage.() -> Unit = {}) = teamPage(id, title, pages) { press("team-member:pavo"); then() }

private val CREW_CHAT get() = """{"kind":"agent","now":${now()},"id":"cr-tilly","name":"Tilly","link":"live","mood":"idle","thread":{"id":"cr-tilly","who":"tilly","title":"Quiet dehumidifier","state":"finished","role":"House and workshop","captain":"Cpt. Barnacles"},"messages":[
    {"id":"c1","seq":1,"role":"user","at":${now() - 4 * MINUTE},"blocks":[{"kind":"text","text":"Find a dehumidifier that fits under the stairs, 24 inches at most, and that one doesn’t hear upstairs."}]},
    {"id":"c2","seq":2,"role":"agent","at":${now() - MINUTE},"blocks":[{"kind":"text","text":"Two fit under the stairs. I’d take the 22-pint one: 42 dB, $189. The other is $30 cheaper, and you would hear it upstairs."}]}]}"""

internal fun agents() = listOf(
    agentsTab("chat", "The assistant's chat", { assistant() }),
    agentsTab("chat-working", "The assistant at work", { assistant(mood = "working", writing = "Saturday looks good. ") }),
    agentsTab("chat-crew", "Work handed to the crew", { assistant(WORKING) }),
    agentsTab("chat-with-tilly", "Tilly has the word", { assistant(WORKING, with = "tilly") }),
    agentsTab("crew-chat", "What the assistant and Tilly say to each other", { assistant(WORKING); poke(AgentStore, "api", PracticeMac.api) }) {
        fun heard() = onMain { CrewChat.of(context, "cr-tilly")!!.receive(json(CREW_CHAT)) }
        heard(); touch("crew-row:cr-tilly"); settle(600); heard()
    },
    agentsTab("chat-empty", "The assistant's chat without a message", { assistant(talk = false) }),
    agentsTab("team-menu", "Who is there: the menu of the Team icon", { assistant(WORKING) }) { press("agent-team") },
    agentsTab("assistant-page", "The assistant's page", { assistant() }, pages = true) { press("agent-who") },
    agentsTab("assistant-check-ins", "When the assistant looks by himself", { assistant() }) { press("agent-who"); press("Next check-in") },
    agentsTab("assistant-notes", "What the assistant knows", { assistant() }) { press("agent-who"); press("What he knows") },
    Golden("agents/about-you", "About you", true) { AboutContent(AboutState(model = "Studio/Orion", available = true), false, null, {}) {} },
    Golden("agents/about-review", "Review an import", true) {
        val claim = ProfileClaim("example", "Likes mechanical design", "interest", "inferred", "unknown", "low", "recent")
        AboutContent(AboutState(status = "review", count = 1, claims = listOf(claim)), false, null, {}) {}
    },
    Golden("agents/assistant-model", "What the assistant thinks with", false) { AgentModelSheet(AgentModel(now = AgentModelChoice("studio/orion-large", "Orion Large", "Studio"), choices = listOf(AgentModelChoice("studio/orion-large", "Orion Large", "Studio"), AgentModelChoice("lyra/lyra-pro", "Lyra Pro", "Lyra"))), false, {}, {}) },
    teamPage("team", "Team"),
    teamPage("team-new", "Team: someone new") { press("team-add") },
    teamPage("team-at-once", "Team: at work at once") { press("At work at once") },
    memberPage("member", "Team: one agent", pages = true),
    memberPage("member-menu", "Team: the menu of an agent") { press("team-more") },
    memberPage("member-name", "Team: name and role") { press("team-more"); press("Name and role") },
    memberPage("member-when", "Team: what goes to an agent") { press("What goes to Pavo") },
    memberPage("member-works", "Team: how an agent works") { press("How Pavo works") },
    memberPage("member-model", "Team: what an agent thinks with") { press("Thinks with") },
    memberPage("member-notes", "Team: what an agent remembers") { press("What Pavo remembers") },
    memberPage("member-threads", "Team: conversations of an agent") { press("Conversations") },
    memberPage("member-remove", "Team: take out of the team") { press("team-more"); press("Take out of the team") },
)

private fun thing(type: String, name: String, title: String, by: String, hours: Long, pinned: Boolean = false, archived: Boolean = false) = MadeThing("$type:$name", type, title, title, by, now() - (hours + 1) * HOUR, now() - hours * HOUR, "1", pinned, archived)
internal fun galleryThings() = listOf(
    thing("space", "cabin", "Cabin weekend, what to pack", "assistant", 1, pinned = true), thing("card", "week", "Your week", "assistant", 3), thing("report", "dehumidifier", "Quiet dehumidifiers under the stairs", "tilly", 5),
    thing("space", "sky", "What to see tonight", "silverbrook", 30), thing("report", "lake", "Saturday at the lake", "pavo", 50), thing("card", "bills", "Subscriptions that renew in January", "fableton", 80), thing("card", "old", "Last summer's plan", "pavo", 900, archived = true),
)
private fun gallery(id: String, title: String, pages: Boolean = false, all: () -> List<MadeThing> = ::galleryThings, then: Stage.() -> Unit = {}) =
    Golden("artifacts/$id", title, pages, { tab(AppTab.Artifacts) { assistant() } }, { settle(600); onMain { MadeStore.showForTest(all()) }; settle(); then() }) { InTabs() }

internal fun artifacts() = listOf(
    gallery("gallery", "Artifacts", pages = true),
    gallery("gallery-empty", "Artifacts: nothing yet", all = { emptyList() }),
    gallery("gallery-search", "Artifacts: search") { type("cabin") },
    gallery("gallery-sort", "Artifacts: order") { press("Sort and group") },
)

private val INTERESTS = listOf(FeedInterest("i1", "Deep-sky astrophotography", "From your notes on imaging gear", true), FeedInterest("i2", "Mountain weather", "From your trips", true), FeedInterest("i3", "Android development", "From your projects", true), FeedInterest("i4", "Woodworking", "A guess", false))
private fun stream() = FeedState(
    confirmed = true, brief = "What I’m interested in or working on. Clear and direct, quick to skim, no clickbait.", interests = INTERESTS, filled = ago(5 * MINUTE),
    items = listOf(
        FeedItem("n1", "read", "Compose gets blur and backdrop tools", "The last alpha of the year adds them, along with 2D particles.", "You draw glass controls.", "https://compose.example/issues/1", added = ago(5 * MINUTE)),
        FeedItem("w1", "idea", "Your telescope has passed about 15% less light since August", "Stars got dimmer in every filter at once, which would fit dust. I can plot it by filter and night. I stop before suggesting any cleaning.", "Found while comparing your images.", added = ago(42 * MINUTE), go = "Plot it"),
        FeedItem("n2", "read", "Quadrantid meteors peak Sunday evening", "The peak is at 8:25 PM on January 3.", null, "https://sky.example/x", state = "saved", added = ago(2 * HOUR)),
        FeedItem("u1", "update", "A release waits for you", "Still to try: the feed opens, the dot goes away.", "The checklist is in the chat that released it.", key = "signoff:abc", added = ago(3 * HOUR)),
        FeedItem("w2", "idea", "Saturday is dry and mild at the lake", "I can plan the drive and lunch. I ask before I book anything.", added = ago(5 * HOUR), state = "doing"),
        FeedItem("w3", "idea", "Your backups have not been tried since spring", "I can restore one file into an empty folder and compare it.", "From your notes on storage.", added = ago(26 * HOUR)),
    ),
)
private fun feedPage(id: String, title: String, state: () -> FeedState?, pages: Boolean = false, then: Stage.() -> Unit = {}) =
    // The page asks the Mac first, which is not there.
    Golden("feed/$id", title, pages, { tab(AppTab.Feed) { assistant() } }, { settle(600); onMain { FeedStore.showForTest(state()) }; settle(); then() }) { InTabs() }

internal fun feed() = listOf(
    feedPage("stream", "Feed", ::stream, pages = true),
    feedPage("saved", "Feed: saved", ::stream) { press("feed-filter"); press("feed-filter-Saved") },
    feedPage("empty", "Feed: nothing new", { stream().copy(items = emptyList()) }),
    feedPage("trouble", "Feed: the last update did not work", { stream().copy(error = "The search did not answer") }),
    feedPage("first-day", "Feed: the first day", { FeedState(interests = INTERESTS) }, pages = true),
    feedPage("follows", "Feed: what it follows", { stream().copy(adaptive = true) }, pages = true) { press("What it follows") },
    feedPage("undo", "Feed: taken out, with undo", ::stream) { press("Not for me") },
)
