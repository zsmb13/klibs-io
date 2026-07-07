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

private val SCM_LINK_REGEX =
    Regex("(?:http://|https://)(?:www\\.)?(github\\.com|gitlab\\.com)/(.+)", RegexOption.IGNORE_CASE)

/**
 * Parses a repository link for any supported SCM provider (currently GitHub and GitLab).
 *
 * GitHub repos are always a single `owner/repo` pair. GitLab supports nested groups, so
 * everything before the final path segment is treated as the (possibly multi-segment) namespace:
 * `gitlab.com/group/subgroup/project` → owner `group/subgroup`, repo `project`.
 */
fun parseScmLink(link: String): ScmRepoLink? {
    val match = SCM_LINK_REGEX.find(link.trim()) ?: return null
    val provider = SCM_HOSTS[match.groupValues[1].lowercase()] ?: return null

    var path = match.groupValues[2].substringBefore('?').substringBefore('#')
    // GitLab separates the project path from sub-resources (issues, tree, ...) with "/-/".
    if (provider == ScmProvider.GITLAB) path = path.substringBefore("/-/")
    path = path.trim('/').removeSuffix(".git").trim('/')

    val segments = path.split('/').filter { it.isNotBlank() }
    if (segments.size < 2) return null

    return when (provider) {
        ScmProvider.GITHUB -> ScmRepoLink(provider, segments[0], segments[1])
        ScmProvider.GITLAB -> ScmRepoLink(provider, segments.dropLast(1).joinToString("/"), segments.last())
    }
}

fun normalizeScmLink(link: String): String {
    val parsed = parseScmLink(link) ?: return link
    return parsed.provider.repositoryUrl(parsed.owner, parsed.repo)
}
