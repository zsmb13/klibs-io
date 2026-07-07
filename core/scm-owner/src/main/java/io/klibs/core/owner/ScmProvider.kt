package io.klibs.core.owner

enum class ScmProvider(
    val serializableName: String
) {
    GITHUB("github"),
    GITLAB("gitlab");

    val baseUrl: String
        get() = when (this) {
            GITHUB -> "https://github.com"
            GITLAB -> "https://gitlab.com"
        }

    fun repositoryUrl(owner: String, repo: String): String = "$baseUrl/$owner/$repo"

    fun issuesUrl(owner: String, repo: String): String = when (this) {
        GITHUB -> "$baseUrl/$owner/$repo/issues"
        GITLAB -> "$baseUrl/$owner/$repo/-/work_items"
    }

    fun wikiUrl(owner: String, repo: String): String = when (this) {
        GITHUB -> "$baseUrl/$owner/$repo/wiki"
        GITLAB -> "$baseUrl/$owner/$repo/-/wikis/home"
    }

    fun pagesUrl(owner: String, repo: String): String = when (this) {
        GITHUB -> "https://$owner.github.io/$repo"
        GITLAB -> "https://$owner.gitlab.io/$repo"
    }

    /** Branch-level base for human-facing file (blob) links; append `/$path`. */
    fun blobBaseUrl(owner: String, repo: String, branch: String): String = when (this) {
        GITHUB -> "$baseUrl/$owner/$repo/blob/$branch"
        GITLAB -> "$baseUrl/$owner/$repo/-/blob/$branch"
    }

    /** Branch-level base for raw file content; append `/$path`. */
    fun rawContentBaseUrl(owner: String, repo: String, branch: String): String = when (this) {
        GITHUB -> "https://raw.githubusercontent.com/$owner/$repo/$branch"
        GITLAB -> "$baseUrl/$owner/$repo/-/raw/$branch"
    }

    companion object {
        fun findBySerializableName(input: String): ScmProvider {
            return when (input) {
                GITHUB.serializableName -> GITHUB
                GITLAB.serializableName -> GITLAB
                else -> throw IllegalArgumentException("Unknown scm provider: $input")
            }
        }
    }
}
