package app.pi.studio

import app.pi.knowledge.projectLabel
import app.pi.knowledge.sourceSnippet
import org.junit.Assert.*
import org.junit.Test

class CeramicReaderTest {
    @Test fun cleanedSnippetPreservesMeaningAndOriginal() {
        val original = "Published: 2026-12-16\n## Introduction\n\nOne line.\n```kotlin\nval a = 1\n```"
        assertEquals("Introduction One line. val a = 1", sourceSnippet(original))
        assertEquals("Published: only text", sourceSnippet("Published: only text"))
        assertEquals("a".repeat(299) + "…", sourceSnippet("a".repeat(299) + "😀"))
        assertEquals("one…", sourceSnippet("one…"))
    }

    @Test fun namesDoNotExposeWorkspaceProtocol() {
        assertEquals("reader", projectLabel("repo:reader"))
        assertEquals("reader / add-search", projectLabel("worktree:reader:add-search"))
    }
}
