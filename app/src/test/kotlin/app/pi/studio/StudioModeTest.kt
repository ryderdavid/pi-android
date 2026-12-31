package app.pi.studio

import org.junit.Assert.*
import org.junit.Test

class StudioModeTest {
    @Test fun knowledgeInstallsComeUpInChatWithoutRepairing() {
        assertEquals(StudioFlags(remote = true, chat = true, adoptChat = true),
            migrateStudioFlags(paired = true, remote = false, shell = true, knowledge = true))
        assertEquals(StudioFlags(remote = true, chat = true, adoptChat = true),
            migrateStudioFlags(paired = true, remote = true, shell = true, knowledge = true))
    }

    @Test fun repoInstallsStayInCodeAndLocalStaysLocal() {
        assertEquals(StudioFlags(remote = true, chat = false, adoptChat = false),
            migrateStudioFlags(paired = true, remote = true, shell = true, knowledge = false))
        assertEquals(StudioFlags(remote = false, chat = false, adoptChat = false),
            migrateStudioFlags(paired = true, remote = false, shell = false, knowledge = false))
        assertEquals(StudioFlags(remote = false, chat = false, adoptChat = false),
            migrateStudioFlags(paired = false, remote = false, shell = true, knowledge = true))
    }

    @Test fun onlyRepoAndWorktreeTargetsAreRememberedForCode() {
        assertTrue(isCodeWorkspace("repo:reader"))
        assertTrue(isCodeWorkspace("worktree:reader:add-search"))
        assertFalse(isCodeWorkspace(SCRATCH_WORKSPACE))
    }

    @Test fun namesDoNotExposeWorkspaceProtocol() {
        assertEquals("reader", projectLabel("repo:reader"))
        assertEquals("reader / add-search", projectLabel("worktree:reader:add-search"))
    }

    /** Builds 96 to 98 saved the agent's chat as the start; without it on the Mac the app could not connect. */
    @Test fun aSavedChatOfTheAgentStartsInScratch() {
        assertEquals(SCRATCH_WORKSPACE, startWorkspace("assistant"))
        assertEquals(SCRATCH_WORKSPACE, startWorkspace(""))
        for (kept in listOf(SCRATCH_WORKSPACE, "repo:demo", "worktree:demo:branch")) assertEquals(kept, startWorkspace(kept))
        // With Research, Scratch is no place for Coding any more, unless there is no project to go to yet.
        assertEquals("repo:demo", startWorkspace(SCRATCH_WORKSPACE, research = true, project = "repo:demo"))
        assertEquals("repo:other", startWorkspace("repo:other", research = true, project = "repo:demo"))
        assertEquals(SCRATCH_WORKSPACE, startWorkspace(SCRATCH_WORKSPACE, research = true))
    }
}
