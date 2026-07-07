package io.klibs.integration.scm.model

import io.klibs.core.owner.ScmOwnerType

/**
 * Provider-neutral snapshot of an SCM owner, unifying `GitHubUser` and `GitLabUser`. The
 * provider-native owner-type vocabulary is normalized to [ScmOwnerType] by each adapter.
 */
data class ScmUser(
    val id: Long,
    val login: String,
    val type: ScmOwnerType,

    val name: String,
    val company: String?,
    val blog: String?,
    val location: String?,
    val email: String?,
    val bio: String?,
    val twitterUsername: String?,
    val followers: Int,
    val avatarUrl: String?,
)
