package app.pi.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for PinnedFoldersStore pure helpers (openspec pinned-picker-favorites). */
class PinnedFoldersStoreTest {
    private data class FakeFolder(val id: String, val name: String)

    @Test fun studioAndLocalKeysStayDistinct() {
        assertTrue(isStudioFolderKey(SCRATCH_WORKSPACE))
        assertTrue(isStudioFolderKey("repo:pi-android"))
        assertTrue(isStudioFolderKey("worktree:pi-android:feat"))
        assertFalse(isStudioFolderKey(localFolderPinKey("pi-android")))
        assertEquals("local:my-app", localFolderPinKey(" my-app "))
    }

    @Test fun toggleAddsToFrontRemovesExistingAndHonorsCap() {
        val step1 = togglePinnedFolderKey(emptyList(), "repo:pi-android")
        assertEquals(listOf("repo:pi-android"), step1)
        val step2 = togglePinnedFolderKey(step1, "repo:VoiceBar")
        assertEquals(listOf("repo:VoiceBar", "repo:pi-android"), step2)
        val step3 = togglePinnedFolderKey(step2, "repo:pi-android")
        assertEquals(listOf("repo:VoiceBar"), step3)
        val capped = togglePinnedFolderKey(listOf("repo:b", "repo:a"), "repo:c", maxPinned = 2)
        assertEquals(listOf("repo:c", "repo:b"), capped)
    }

    @Test fun encodeDecodeRoundTripsAndDeduplicates() {
        val encoded = encodePinnedFolderKeys(listOf("repo:b", "", "repo:a", "repo:b"))
        assertEquals(listOf("repo:b", "repo:a"), decodePinnedFolderKeys(encoded))
        assertTrue(decodePinnedFolderKeys(null).isEmpty())
    }

    @Test fun resolvePreservesPinOrderAndIgnoresOtherNamespaces() {
        val studioFolders = listOf(
            FakeFolder(SCRATCH_WORKSPACE, "Scratch"),
            FakeFolder("repo:pi-android", "pi-android"),
            FakeFolder("repo:VoiceBar", "VoiceBar"),
        )
        val keys = listOf("local:sandbox", "repo:VoiceBar", "repo:missing", "repo:pi-android")
        val resolved = resolvePinnedFolders(keys, studioFolders) { it.id }
        assertEquals(listOf("VoiceBar", "pi-android"), resolved.map { it.name })
    }

    @Test fun knownProjectsIncludeCurrentOnceThenPinsAndRecentProjectsButNotScratch() {
        val known = knownDraftProjects(
            "repo:pi-android",
            listOf("local:ignored", "repo:VoiceBar", "repo:pi-android", "worktree:reader:main"),
            listOf("repo:pi-android", SCRATCH_WORKSPACE, "repo:other", "repo:VoiceBar"),
        )
        assertEquals(listOf("repo:pi-android", "repo:VoiceBar", "worktree:reader:main", "repo:other"), known)
        assertEquals(emptyList<String>(), knownDraftProjects(SCRATCH_WORKSPACE, emptyList(), emptyList()))
    }

    @Test fun addFolderOffersOnlyOtherPermittedProjectsAndFiltersByDisplayName() {
        val available = listOf("repo:current", "repo:Reader", SCRATCH_WORKSPACE, "repo:android", "repo:Reader",
            "worktree:Reader:feature", "local:hidden").map { app.pi.remote.Workspace(it, it, "/test") }
        val known = listOf("repo:current")
        assertEquals(listOf("repo:android", "repo:Reader", "worktree:Reader:feature"),
            additionalDraftFolders(available, known, ""))
        assertEquals(listOf("repo:Reader", "worktree:Reader:feature"),
            additionalDraftFolders(available, known, " reader "))
        assertTrue(additionalDraftFolders(available, known, "missing").isEmpty())
    }
}
