package io.klibs.app.util

import io.klibs.core.owner.ScmProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ScmUrlsTest {

    @Test
    fun `parses github link into provider owner and repo`() {
        val parsed = parseScmLink("https://github.com/Kotlin/kotlinx.coroutines")
        assertEquals(ScmRepoLink(ScmProvider.GITHUB, "Kotlin", "kotlinx.coroutines"), parsed)
    }

    @Test
    fun `parses gitlab link into provider owner and repo`() {
        val parsed = parseScmLink("https://gitlab.com/someGroup/someProject")
        assertEquals(ScmRepoLink(ScmProvider.GITLAB, "someGroup", "someProject"), parsed)
    }

    @Test
    fun `parses gitlab nested group into full namespace owner and project`() {
        assertEquals(
            ScmRepoLink(ScmProvider.GITLAB, "opensavvy/groundwork", "spine"),
            parseScmLink("https://gitlab.com/opensavvy/groundwork/spine")
        )
        assertEquals(
            ScmRepoLink(ScmProvider.GITLAB, "a/b/c", "d"),
            parseScmLink("https://gitlab.com/a/b/c/d")
        )
    }

    @Test
    fun `strips gitlab sub-resource path for nested groups`() {
        assertEquals(
            ScmRepoLink(ScmProvider.GITLAB, "opensavvy/groundwork", "spine"),
            parseScmLink("https://gitlab.com/opensavvy/groundwork/spine/-/tree/main")
        )
    }

    @Test
    fun `github stays single level even with a deeper path`() {
        assertEquals(
            ScmRepoLink(ScmProvider.GITHUB, "owner", "repo"),
            parseScmLink("https://github.com/owner/repo/tree/main/subdir")
        )
    }

    @Test
    fun `strips git suffix and trailing slash`() {
        assertEquals(
            ScmRepoLink(ScmProvider.GITHUB, "owner", "repo"),
            parseScmLink("https://github.com/owner/repo.git")
        )
        assertEquals(
            ScmRepoLink(ScmProvider.GITLAB, "owner", "repo"),
            parseScmLink("http://www.gitlab.com/owner/repo/")
        )
    }

    @Test
    fun `returns null for unsupported host`() {
        assertNull(parseScmLink("https://bitbucket.org/owner/repo"))
        assertNull(parseScmLink("not a url"))
    }

    @Test
    fun `normalizes to provider-specific canonical repository url`() {
        assertEquals(
            "https://github.com/Kotlin/dokka",
            normalizeScmLink("https://github.com/Kotlin/dokka/tree/master")
        )
        assertEquals(
            "https://gitlab.com/group/project",
            normalizeScmLink("https://gitlab.com/group/project/-/tree/main")
        )
    }

    @Test
    fun `returns input unchanged when it cannot be parsed`() {
        assertEquals("https://example.com/x", normalizeScmLink("https://example.com/x"))
    }
}
