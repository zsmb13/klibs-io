package io.klibs.integration.gitlab.model

import java.time.Instant

/**
 * Neutral snapshot of a GitLab project, mirroring the shape of
 * `io.klibs.integration.github.model.GitHubRepository`.
 *
 * [name] is the URL slug (GitLab project `path`), not the display name, so callers can build
 * `owner/name` links consistently. [hasPages] and [homepage] have no direct GitLab project-API
 * equivalent and are left at their defaults for now (see M3 deferred notes).
 */
data class GitLabRepository(
    val nativeId: Long,

    val name: String,
    val createdAt: Instant,
    val description: String? = null,
    val defaultBranch: String,

    val owner: String,

    val homepage: String? = null,

    val hasPages: Boolean = false,
    val hasIssues: Boolean,
    val hasWiki: Boolean,

    val stars: Int,
    val openIssues: Int? = null,
    val lastActivity: Instant,
)
