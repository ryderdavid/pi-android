package app.pi.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionTitlesTest {
    @Test fun `a name wins over the first prompt`() {
        assertEquals("Fix the login 500", SessionTitles.header("Fix the login 500", "the login page returns 500"))
    }

    @Test fun `without a name the first prompt shows on one line`() {
        assertEquals("is this true or an error in reporting", SessionTitles.header(null, "  is this true\n\nor an error   in reporting "))
        assertEquals("first prompt", SessionTitles.header("   ", "first prompt"))
    }

    @Test fun `no name and no prompt leaves the generic label to the caller`() {
        assertNull(SessionTitles.header(null, null))
        assertNull(SessionTitles.header("", "  \n "))
    }

    @Test fun `a first name is not announced`() {
        assertNull(SessionTitles.renamedTo(null, "Fix the login 500"))
        assertNull(SessionTitles.renamedTo("", "Fix the login 500"))
    }

    @Test fun `a change of name is announced once with the new name`() {
        assertEquals("Add a dark mode toggle", SessionTitles.renamedTo("Fix the login 500", "Add a dark mode toggle"))
    }

    @Test fun `the same name or a cleared name is not announced`() {
        assertNull(SessionTitles.renamedTo("Auth work", "Auth work"))
        assertNull(SessionTitles.renamedTo("Auth work", " Auth work "))
        assertNull(SessionTitles.renamedTo("Auth work", null))
    }
}
