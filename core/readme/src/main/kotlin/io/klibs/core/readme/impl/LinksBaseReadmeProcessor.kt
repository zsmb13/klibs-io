package io.klibs.core.readme.impl

import io.klibs.core.owner.ScmProvider
import io.klibs.core.readme.ReadmeProcessor
import io.klibs.core.readme.service.GithubLfsDetector
import java.net.URI
import java.net.URISyntaxException

abstract class LinksBaseReadmeProcessor(
    protected val lfsDetector: GithubLfsDetector
) : ReadmeProcessor {
    // GitHub LFS content is served from a dedicated host; only GitHub raw URLs are rewritten.
    protected val GITHUB_RAW_CONTENT_BASE_URL = "https://raw.githubusercontent.com"
    protected val GITHUB_LFS_CONTENT_BASE_URL = "https://media.githubusercontent.com/media"
    private val rawContentRegex = Regex("src=\"(?!https?://|#)([^\"]*)\"")
    private val hrefRelativeLinkRegex = Regex("href=\"(?!https?://|#)([^\"]*)\"")

    override fun process(
        readmeContent: String,
        readmeOwner: String,
        readmeRepositoryName: String,
        repositoryDefaultBranch: String,
        provider: ScmProvider
    ): String {
        val blobBase = provider.blobBaseUrl(readmeOwner, readmeRepositoryName, repositoryDefaultBranch)
        val rawBase = provider.rawContentBaseUrl(readmeOwner, readmeRepositoryName, repositoryDefaultBranch)
        return replaceRelativeLinks(
            readmeContent,
            hrefUrlBuilder = { link -> "$blobBase/$link" },
            srcUrlBuilder = { link -> resolveLfsUrl(provider, "$rawBase/$link") },
        )
    }

    protected fun replaceRelativeLinks(
        readmeContent: String,
        hrefUrlBuilder: (String) -> String,
        srcUrlBuilder: (String) -> String,
    ): String {
        return readmeContent
            .replaceFirstGroupValue(hrefRelativeLinkRegex) { link -> "href=\"${hrefUrlBuilder(link)}\"" }
            .replaceFirstGroupValue(rawContentRegex) { link -> "src=\"${srcUrlBuilder(link)}\"" }
    }

    private fun String.replaceFirstGroupValue(regex: Regex, replace: (match: String) -> String): String {
        return replace(regex) { matchResult ->
            val link = matchResult.groups[1]?.value ?: return@replace matchResult.value
            if (parseLink(link)?.isAbsolute == true) {
                matchResult.value
            } else {
                replace(link)
            }
        }
    }

    protected fun resolveLfsUrl(provider: ScmProvider, rawUrl: String): String {
        // GitLab serves LFS content transparently from the raw URL; only GitHub needs a rewrite.
        if (provider != ScmProvider.GITHUB) return rawUrl
        return if (lfsDetector.isLfsFile(rawUrl)) {
            rawUrl.replace(GITHUB_RAW_CONTENT_BASE_URL, GITHUB_LFS_CONTENT_BASE_URL)
        } else {
            rawUrl
        }
    }

    private fun parseLink(link: String): URI? {
        return try {
            URI(link)
        } catch (e: URISyntaxException) {
            null
        }
    }
}
