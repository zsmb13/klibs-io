package io.klibs.integration.github

import io.klibs.core.owner.ScmOwnerType
import io.klibs.core.owner.ScmProvider
import io.klibs.integration.github.model.GitHubRepository
import io.klibs.integration.github.model.GitHubUser
import io.klibs.integration.github.model.ReadmeFetchResult
import io.klibs.integration.scm.ScmIntegration
import io.klibs.integration.scm.model.ScmLicense
import io.klibs.integration.scm.model.ScmReadmeFetchResult
import io.klibs.integration.scm.model.ScmRepository
import io.klibs.integration.scm.model.ScmUser
import org.springframework.stereotype.Component
import java.time.Instant

/**
 * Adapts the GitHub client to the neutral [ScmIntegration] seam.
 */
@Component
class GitHubScmIntegration(
    private val delegate: GitHubIntegration,
) : ScmIntegration {

    override val provider: ScmProvider = ScmProvider.GITHUB

    override fun getRepository(nativeId: Long): ScmRepository? = delegate.getRepository(nativeId)?.toScm()

    override fun getRepository(owner: String, name: String): ScmRepository? =
        delegate.getRepository(owner, name)?.toScm()

    override fun getUser(login: String): ScmUser? = delegate.getUser(login)?.toScm()

    override fun getLicense(repositoryId: Long): ScmLicense? =
        delegate.getLicense(repositoryId)?.let { ScmLicense(it.key, it.name) }

    override fun getReadmeWithModifiedSinceCheck(repositoryId: Long, modifiedSince: Instant): ScmReadmeFetchResult =
        delegate.getReadmeWithModifiedSinceCheck(repositoryId, modifiedSince).toScm()

    override fun markdownRender(markdownText: String, contextRepositoryId: Long): String? =
        delegate.markdownRender(markdownText, contextRepositoryId)

    override fun markdownToHtml(markdownText: String, contextRepositoryId: Long?): String? =
        delegate.markdownToHtml(markdownText, contextRepositoryId)

    override fun getRepositoryTopics(repositoryId: Long): List<String> = delegate.getRepositoryTopics(repositoryId)

    override fun getLastSuccessfulRequestTime(): Instant = delegate.getLastSuccessfulRequestTime()

    private fun GitHubRepository.toScm() = ScmRepository(
        nativeId = nativeId,
        name = name,
        createdAt = createdAt,
        description = description,
        defaultBranch = defaultBranch,
        owner = owner,
        homepage = homepage,
        hasPages = hasGhPages,
        hasIssues = hasIssues,
        hasWiki = hasWiki,
        stars = stars,
        openIssues = openIssues,
        lastActivity = lastActivity,
    )

    private fun GitHubUser.toScm() = ScmUser(
        id = id,
        login = login,
        type = when (type) {
            "User" -> ScmOwnerType.AUTHOR
            "Organization" -> ScmOwnerType.ORGANIZATION
            else -> error("Unknown GitHub user type: $type")
        },
        name = name,
        company = company,
        blog = blog,
        location = location,
        email = email,
        bio = bio,
        twitterUsername = twitterUsername,
        followers = followers,
        // GitHub avatars are always derivable from the numeric id (see ScmOwnerEntity.resolveAvatarUrl).
        avatarUrl = null,
    )

    private fun ReadmeFetchResult.toScm(): ScmReadmeFetchResult = when (this) {
        is ReadmeFetchResult.Content -> ScmReadmeFetchResult.Content(markdown)
        is ReadmeFetchResult.NotModified -> ScmReadmeFetchResult.NotModified
        is ReadmeFetchResult.NotFound -> ScmReadmeFetchResult.NotFound
        is ReadmeFetchResult.Error -> ScmReadmeFetchResult.Error(status, message)
    }
}
