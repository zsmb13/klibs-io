package io.klibs.core.readme.impl

import io.klibs.core.owner.ScmProvider
import io.klibs.core.readme.ReadmeType
import org.springframework.stereotype.Service

@Service
class GithubThemeMarkdownReadmeProcessor : GithubThemeBaseReadmeProcessor() {

    private val markdownDarkPattern = Regex("""!\[[^]]*]\([^)]+#gh-dark-mode-only\s*\)""") // images in markdown like ![...](...#gh-dark-mode-only)
    private val markdownLightPattern = Regex("""(!\[[^]]*]\([^)]+)#gh-light-mode-only(\s*\))""") // images in markdown like ![...](...#gh-light-mode-only)

    override fun process(
        readmeContent: String,
        readmeOwner: String,
        readmeRepositoryName: String,
        repositoryDefaultBranch: String,
        provider: ScmProvider
    ): String {
        return super
            .process(readmeContent, readmeOwner, readmeRepositoryName, repositoryDefaultBranch, provider)
            .replace(markdownDarkPattern, "")
            .replace(markdownLightPattern, "$1$2")
     }

    override fun isApplicable(type: ReadmeType): Boolean = (type == ReadmeType.MARKDOWN)

}