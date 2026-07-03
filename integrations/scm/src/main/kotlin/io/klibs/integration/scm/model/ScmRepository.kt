package io.klibs.integration.scm.model

import java.time.Instant

/**
 * Provider-neutral snapshot of an SCM repository, unifying `GitHubRepository` and
 * `GitLabRepository`. [name] is the URL slug (owner/name links build consistently).
 */
data class ScmRepository(
    val nativeId: Long,

    val name: String,
    val createdAt: Instant,
    val description: String? = null,
    val defaultBranch: String,

    val owner: String,

    val homepage: String? = null,

    val hasPages: Boolean,
    val hasIssues: Boolean,
    val hasWiki: Boolean,

    val stars: Int,
    val openIssues: Int? = null,
    val lastActivity: Instant,
)
