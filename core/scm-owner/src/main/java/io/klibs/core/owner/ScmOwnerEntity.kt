package io.klibs.core.owner

import java.time.Instant

data class ScmOwnerEntity(
    val id: Int? = null,
    val provider: ScmProvider = ScmProvider.GITHUB,
    val nativeId: Long,
    val type: ScmOwnerType,

    val login: String,
    val name: String,
    val description: String?,

    val location: String?,
    val followers: Int,
    val company: String?,

    val homepage: String?,
    val twitterHandle: String?,
    val email: String?,

    val updatedAtTs: Instant
) {
    val idNotNull: Int get() = requireNotNull(id)

    fun getAvatarUrl(): String {
        return when (provider) {
            ScmProvider.GITHUB -> "https://avatars.githubusercontent.com/u/${this.nativeId}?v=4"
            // TODO(M3/M4): GitLab avatars are not derivable from the numeric id; store the
            //  API-provided avatar_url on the owner and return it here.
            ScmProvider.GITLAB -> "https://gitlab.com/uploads/-/system/user/avatar/${this.nativeId}/avatar.png"
        }
    }
}
