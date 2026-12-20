package app.pi.ui.settings

import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings search finds the Session archive card (openspec sessions-archive-and-chat-pin task 3.2). */
class SettingsSearchArchiveTest {
    private fun findsArchive(query: String): Boolean =
        customSearchHits(query).any { it.routeKey == SESSION_ARCHIVE_SEARCH_KEY }

    @Test fun archiveKeywordsFindTheSessionArchiveCard() {
        for (q in listOf("archive", "auto-archive", "old sessions", "归档", "自动归档", "  Archive  ", "AUTO-ARCHIVE")) {
            assertTrue("\"$q\" should find Session archive", findsArchive(q))
        }
    }

    @Test fun blankQueryFindsNothing() {
        assertTrue(customSearchHits("").isEmpty())
        assertTrue(customSearchHits("   ").isEmpty())
    }

    @Test fun archiveRouteIsNotAPiSettingKey() {
        // The route is app-side drawer state, so it must not shadow a key in pi's settings catalog.
        assertTrue(PiSettingsCatalog.byKey[SESSION_ARCHIVE_SEARCH_KEY] == null)
    }
}
