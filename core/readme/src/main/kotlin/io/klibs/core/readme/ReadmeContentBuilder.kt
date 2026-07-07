package io.klibs.core.readme

import io.klibs.core.owner.ScmProvider
import io.klibs.integration.scm.ScmIntegrations
import org.springframework.stereotype.Service

data class GitHubIndexingReadmeContent(
    val raw: String,
    val markdown: String,
    val html: String,
    val minimized: String,
)

@Service
class ReadmeContentBuilder(
    private val scmIntegrations: ScmIntegrations,
    private val readmeProcessors: List<ReadmeProcessor>,
) {
    fun buildFromMarkdown(
        readmeMd: String,
        nativeId: Long,
        ownerLogin: String,
        repoName: String,
        defaultBranch: String,
        provider: ScmProvider = ScmProvider.GITHUB,
    ): GitHubIndexingReadmeContent {
        val scm = scmIntegrations.get(provider)

        val readmeHtml = scm.markdownToHtml(readmeMd, nativeId)
            ?: error("No HTML content, even though its got Markdown readme? repositoryId=$nativeId")

        val processedReadmeHtml = processReadme(readmeHtml, ownerLogin, repoName, defaultBranch, ReadmeType.HTML, provider)
        val processedMarkdownReadme = scm.markdownRender(readmeMd, nativeId)
            ?.let { processReadme(it, ownerLogin, repoName, defaultBranch, ReadmeType.MARKDOWN, provider) }
            ?: error("No Markdown content, even though its got Markdown readme? repositoryId=$nativeId")

        val minimizedReadme =
            processReadme(readmeMd, ownerLogin, repoName, defaultBranch, ReadmeType.MINIMIZED_MARKDOWN, provider)

        return GitHubIndexingReadmeContent(
            raw = readmeMd,
            markdown = processedMarkdownReadme,
            html = processedReadmeHtml,
            minimized = minimizedReadme,
        )
    }

    private fun processReadme(
        readmeContent: String,
        ownerLogin: String,
        repoName: String,
        defaultBranch: String,
        type: ReadmeType,
        provider: ScmProvider,
    ) = readmeProcessors.filter { processor -> processor.isApplicable(type) }
        .fold(readmeContent) { processedReadme, processor ->
            processor.process(
                processedReadme,
                readmeOwner = ownerLogin,
                repoName,
                defaultBranch,
                provider,
            )
        }
}
