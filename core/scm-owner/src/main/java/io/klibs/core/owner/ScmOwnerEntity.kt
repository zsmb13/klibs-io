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

    val avatarUrl: String? = null,

    val updatedAtTs: Instant
) {
    val idNotNull: Int get() = requireNotNull(id)

    /**
     * The API-provided avatar URL when captured; otherwise a best-effort URL derived from the id.
     * GitHub always serves an avatar (incl. identicons) at the id-based URL, so the fallback is
     * reliable there; for GitLab the id-based URL is only a guess for owners with a custom upload.
     */
    fun resolveAvatarUrl(): String {
        avatarUrl?.let { return it }
        return when (provider) {
            ScmProvider.GITHUB -> "https://avatars.githubusercontent.com/u/${this.nativeId}?v=4"
            ScmProvider.GITLAB -> "https://gitlab.com/uploads/-/system/user/avatar/${this.nativeId}/avatar.png"
        }
    }
}
