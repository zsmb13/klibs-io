package io.klibs.integration.gitlab.model

/**
 * Neutral snapshot of a GitLab owner, mirroring `io.klibs.integration.github.model.GitHubUser`.
 *
 * [type] carries GitLab-native semantics: `"user"` for a personal namespace, `"group"` for a
 * group namespace. Groups do not expose follower/location/email data, so those fields are null
 * or zero for them.
 */
data class GitLabUser(
    val id: Long,
    val login: String,
    val type: String,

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
