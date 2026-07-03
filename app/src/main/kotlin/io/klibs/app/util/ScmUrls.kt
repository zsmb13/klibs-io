package io.klibs.app.util

import io.klibs.core.owner.ScmProvider

/**
 * A repository link parsed out of a POM: which provider hosts it, plus owner and repo name.
 */
data class ScmRepoLink(
    val provider: ScmProvider,
    val owner: String,
    val repo: String,
)

private val SCM_HOSTS: Map<String, ScmProvider> = mapOf(
    "github.com" to ScmProvider.GITHUB,
    "gitlab.com" to ScmProvider.GITLAB,
)

private val SCM_REPO_LINK_REGEX =
    Regex("(http://|https://)(www\\.)?(github\\.com|gitlab\\.com)/([^/]+)/([^/]+?)(\\.git)?(/|\$)")

/**
 * Parses a repository link for any supported SCM provider (currently GitHub and GitLab).
 *
 * Note: only single-level `owner/repo` paths are recognised; GitLab nested groups
 * (`group/subgroup/project`) are out of scope for now.
 */
fun parseScmLink(link: String): ScmRepoLink? {
    val groupValues = SCM_REPO_LINK_REGEX.find(link)?.groupValues ?: return null

    val provider = SCM_HOSTS[groupValues[3]] ?: return null
    val owner = groupValues[4].takeIf { it.isNotBlank() } ?: return null
    val repo = groupValues[5].takeIf { it.isNotBlank() } ?: return null
    return ScmRepoLink(provider, owner, repo)
}

fun normalizeScmLink(link: String): String {
    val parsed = parseScmLink(link) ?: return link
    return parsed.provider.repositoryUrl(parsed.owner, parsed.repo)
}
