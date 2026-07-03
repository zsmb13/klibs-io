package io.klibs.integration.scm.model

/**
 * Provider-neutral result of a README fetch with a modified-since check:
 * - Content: README exists and was modified since the provided timestamp
 * - NotModified: README exists but was not modified since the provided timestamp
 * - NotFound: the repository has no README
 * - Error: unexpected status or error while calling the provider API
 */
sealed class ScmReadmeFetchResult {
    data class Content(val markdown: String) : ScmReadmeFetchResult()

    data object NotModified : ScmReadmeFetchResult()

    data object NotFound : ScmReadmeFetchResult()

    data class Error(val status: Int? = null, val message: String? = null) : ScmReadmeFetchResult()
}
