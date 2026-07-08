package io.klibs.core.project

import io.klibs.core.owner.ScmOwnerType
import io.klibs.core.owner.ScmProvider
import org.junit.jupiter.api.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProjectDetailsLinkTest {

    private fun createDetails(
        ownerLogin: String = "someOwner",
        repoName: String = "someRepo",
        name: String = "someProject",
        hasGhPages: Boolean = false,
        hasIssues: Boolean = false,
        hasWiki: Boolean = false,
        hasReadme: Boolean = false,
        linkHomepage: String? = null,
        provider: ScmProvider = ScmProvider.GITHUB,
    ): ProjectDetails {
        val now = Instant.now()
        return ProjectDetails(
            id = 1,
            provider = provider,
            ownerType = ScmOwnerType.ORGANIZATION,
            ownerLogin = ownerLogin,
            repoName = repoName,
            name = name,
            description = null,
            platforms = emptyList(),
            latestReleaseVersion = "1.0.0",
            latestReleasePublishedAt = now,
            linkHomepage = linkHomepage,
            hasGhPages = hasGhPages,
            hasIssues = hasIssues,
            hasWiki = hasWiki,
            hasReadme = hasReadme,
            stars = 0,
            createdAt = now,
            openIssues = null,
            licenseName = null,
            lastActivityAt = now,
            updatedAt = now,
            dependentCount = 0,
            tags = emptyList(),
            markers = emptyList(),
            ossHealthScore = null,
        )
    }

    @Test
    fun `regular project github link points to owner and repo`() {
        val details = createDetails(ownerLogin = "Kotlin", repoName = "kotlinx.coroutines")
        assertEquals("https://github.com/Kotlin/kotlinx.coroutines", details.getGitHubRepositoryLink())
    }

    @Test
    fun `regular project github pages link returned when hasGhPages is true`() {
        val details = createDetails(ownerLogin = "Kotlin", repoName = "dokka", hasGhPages = true)
        assertEquals("https://Kotlin.github.io/dokka", details.getGitHubPagesLink())
    }

    @Test
    fun `regular project github pages link is null when hasGhPages is false`() {
        val details = createDetails(ownerLogin = "Kotlin", repoName = "dokka", hasGhPages = false)
        assertNull(details.getGitHubPagesLink())
    }

    @Test
    fun `regular project homepage returns linkHomepage`() {
        val details = createDetails(linkHomepage = "https://example.com")
        assertEquals("https://example.com", details.getHomepageLink())
    }

    @Test
    fun `regular project homepage returns null when linkHomepage is null`() {
        val details = createDetails(linkHomepage = null)
        assertNull(details.getHomepageLink())
    }

    @Test
    fun `github project issues and wiki links use github paths`() {
        val details = createDetails(ownerLogin = "Kotlin", repoName = "dokka", hasIssues = true, hasWiki = true)
        assertEquals("https://github.com/Kotlin/dokka/issues", details.getIssuesLink())
        assertEquals("https://github.com/Kotlin/dokka/wiki", details.getWikiLink())
    }

    // --- GitLab ---

    @Test
    fun `gitlab project links use gitlab hosts and paths`() {
        val details = createDetails(
            ownerLogin = "group",
            repoName = "project",
            hasGhPages = true,
            hasIssues = true,
            hasWiki = true,
            provider = ScmProvider.GITLAB,
        )
        assertEquals("https://gitlab.com/group/project", details.getGitHubRepositoryLink())
        assertEquals("https://group.gitlab.io/project", details.getGitHubPagesLink())
        assertEquals("https://gitlab.com/group/project/-/work_items", details.getIssuesLink())
        assertEquals("https://gitlab.com/group/project/-/wikis/home", details.getWikiLink())
    }

    // --- AndroidX ---

    @Test
    fun `androidx project github link points to subfolder in monorepo`() {
        val details = createDetails(ownerLogin = "androidx", repoName = "androidx", name = "annotation")
        assertEquals(
            "https://github.com/androidx/androidx/tree/androidx-main/annotation",
            details.getGitHubRepositoryLink()
        )
    }

    @Test
    fun `androidx room project github link points to room3 subfolder in monorepo`() {
        val details = createDetails(ownerLogin = "androidx", repoName = "androidx", name = "room")
        assertEquals(
            "https://github.com/androidx/androidx/tree/androidx-main/room3",
            details.getGitHubRepositoryLink()
        )
    }

    @Test
    fun `androidx project github pages link is always null`() {
        val details = createDetails(ownerLogin = "androidx", repoName = "androidx", name = "annotation", hasGhPages = true)
        assertNull(details.getGitHubPagesLink())
    }

    @Test
    fun `androidx project with readme has developer android homepage`() {
        val details = createDetails(ownerLogin = "androidx", repoName = "androidx", name = "annotation", hasReadme = true)
        assertEquals(
            "https://developer.android.com/jetpack/androidx/releases/annotation",
            details.getHomepageLink()
        )
    }
}
