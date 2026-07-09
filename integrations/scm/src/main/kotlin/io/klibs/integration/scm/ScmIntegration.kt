package io.klibs.integration.scm

import io.klibs.core.owner.ScmProvider
import io.klibs.integration.scm.model.ScmLicense
import io.klibs.integration.scm.model.ScmReadmeFetchResult
import io.klibs.integration.scm.model.ScmRepository
import io.klibs.integration.scm.model.ScmUser
import java.time.Instant

/**
 * Provider-neutral SCM client covering the core metadata needed to index a project. Adapters wrap
 * the concrete provider clients (`GitHubIntegration`, `GitLabIntegration`) and normalize their
 * models to the neutral `Scm*` shapes. Resolve the right instance by [provider] via [ScmIntegrations].
 *
 * OSS-health methods (recent issues / PRs / commit stats) are intentionally NOT part of this seam —
 * they remain GitHub-only on `GitHubIntegration` until GitLab health scoring is implemented.
 */
interface ScmIntegration {

    val provider: ScmProvider

    fun getRepository(nativeId: Long): ScmRepository?

    fun getRepository(owner: String, name: String): ScmRepository?

    fun getUser(login: String): ScmUser?

    fun getLicense(repositoryId: Long): ScmLicense?

    fun getReadmeWithModifiedSinceCheck(
        repositoryId: Long,
        modifiedSince: Instant = Instant.EPOCH
    ): ScmReadmeFetchResult

    fun markdownRender(markdownText: String, contextRepositoryId: Long): String?

    fun markdownToHtml(markdownText: String, contextRepositoryId: Long?): String?

    fun getRepositoryTopics(repositoryId: Long): List<String>

    fun getLastSuccessfulRequestTime(): Instant
}
