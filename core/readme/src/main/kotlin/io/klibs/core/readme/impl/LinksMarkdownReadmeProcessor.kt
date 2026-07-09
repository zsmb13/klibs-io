package io.klibs.core.readme.impl

import io.klibs.core.owner.ScmProvider
import io.klibs.core.readme.ReadmeType
import io.klibs.core.readme.service.GithubLfsDetector
import org.springframework.stereotype.Service

@Service
class LinksMarkdownReadmeProcessor(
    lfsDetector: GithubLfsDetector,
) : LinksBaseReadmeProcessor(
    lfsDetector = lfsDetector,
) {

    private val markdownInternalLinkPattern = Regex("""(!?\[.*?]\()(?!https?://|#)([^)]+)\)""")

    override fun process(
        readmeContent: String,
        readmeOwner: String,
        readmeRepositoryName: String,
        repositoryDefaultBranch: String,
        provider: ScmProvider
    ): String {
        val repositoryBaseUrl = provider.blobBaseUrl(readmeOwner, readmeRepositoryName, repositoryDefaultBranch)
        val repositoryRawUrl = provider.rawContentBaseUrl(readmeOwner, readmeRepositoryName, repositoryDefaultBranch)
        return super.process(
            replaceRelativeMarkdownLinks(readmeContent, repositoryRawUrl, repositoryBaseUrl, provider),
            readmeOwner,
            readmeRepositoryName,
            repositoryDefaultBranch,
            provider
        )
    }

    override fun isApplicable(type: ReadmeType): Boolean {
        return type == ReadmeType.MARKDOWN
    }

    private fun replaceRelativeMarkdownLinks(
        readmeContent: String,
        repoUrlForRawContent: String,
        repoUrl: String,
        provider: ScmProvider
    ): String {
        return markdownInternalLinkPattern.replace(readmeContent) { matchResult ->
            val prefix = matchResult.groupValues[1] // e.g., "![Quick start](" or "[Quick start]("
            val relativePath = matchResult.groupValues[2] // e.g., "docs/readme.md"

            if (relativePath.isImageFile()) {
                "$prefix${resolveLfsUrl(provider, "$repoUrlForRawContent/$relativePath")})"
            } else {
                "$prefix$repoUrl/$relativePath)"
            }
        }
    }
}

private fun String.isImageFile(): Boolean {
    val imageRegex = Regex("\\.(jpg|jpeg|png|gif|bmp|tiff|webp|svg|heic|ico)$", RegexOption.IGNORE_CASE)
    return imageRegex.containsMatchIn(this.lowercase())
}
