package io.klibs.integration.gitlab.model

/**
 * Outcome of a conditional README fetch, mirroring
 * `io.klibs.integration.github.model.ReadmeFetchResult`.
 */
sealed class ReadmeFetchResult {
    data class Content(val markdown: String) : ReadmeFetchResult()

    data object NotModified : ReadmeFetchResult()

    data object NotFound : ReadmeFetchResult()

    data class Error(val status: Int? = null, val message: String? = null) : ReadmeFetchResult()
}
