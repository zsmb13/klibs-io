package io.klibs.integration.gitlab

import io.klibs.integration.gitlab.model.GitLabLicense
import io.klibs.integration.gitlab.model.GitLabRepository
import io.klibs.integration.gitlab.model.GitLabUser
import io.klibs.integration.gitlab.model.ReadmeFetchResult
import java.time.Instant

/**
 * GitLab (gitlab.com) client covering the core metadata needed to index a project. Mirrors the
 * core subset of `io.klibs.integration.github.GitHubIntegration`.
 *
 * OSS-health methods (recent issues / merge requests / commit stats) are intentionally NOT part
 * of this interface yet — see the GitLab-support plan (M3 is core metadata only). The neutral
 * `ScmIntegration` seam that unifies this with the GitHub client is introduced in M4.
 */
interface GitLabIntegration {

    fun getRepository(nativeId: Long): GitLabRepository?

    fun getRepository(owner: String, name: String): GitLabRepository?

    fun getUser(login: String): GitLabUser?

    fun getLicense(repositoryId: Long): GitLabLicense?

    /**
     * Fetches the project README in raw Markdown if it changed after [modifiedSince]:
     * - Content: README exists (and, when [modifiedSince] is after the epoch, was modified since it)
     * - NotModified: README exists but no commit touched it after [modifiedSince]
     * - NotFound: the project has no README
     * - Error: unexpected HTTP status while calling the GitLab API
     */
    fun getReadmeWithModifiedSinceCheck(
        repositoryId: Long,
        modifiedSince: Instant = Instant.EPOCH
    ): ReadmeFetchResult

    /** Renders Markdown to HTML via GitLab's `/markdown` API (GFM). */
    fun markdownRender(markdownText: String, contextRepositoryId: Long): String?

    /** Renders Markdown to HTML via GitLab's `/markdown` API (GFM). */
    fun markdownToHtml(markdownText: String, contextRepositoryId: Long?): String?

    fun getRepositoryTopics(repositoryId: Long): List<String>

    fun getLastSuccessfulRequestTime(): Instant
}
