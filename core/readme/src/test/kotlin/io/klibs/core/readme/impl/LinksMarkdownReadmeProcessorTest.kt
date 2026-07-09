package io.klibs.core.readme.impl

import io.klibs.core.owner.ScmProvider
import io.klibs.core.readme.service.GithubLfsDetector
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class LinksMarkdownReadmeProcessorTest {

    private val lfsDetector: GithubLfsDetector = mock()
    private val processor = LinksMarkdownReadmeProcessor(lfsDetector)

    @Test
    fun testProcess() {

        val readmeContent = """
            [This link should be updated](docs/quick_start_guide.md)
            [This link should also be updated](./docs/quick_start_guide.md)
            [This link should also be updated](artwork/readme/apps.png)
            ![This link should be updated as lfs](artwork/readme/lfs.png)
            [This link should not be update](https://klibs.io/)
            [This link should also not be update](http://klibs.io/)
            <a href="https://github.com/jsoizo/kotlin-csv/blob/master/LICENSE">
              <img alt="License: Apache License 2.0" src="https://img.shields.io/badge/License-Apache License 2.0-yellow.svg" target="_blank" />
            </a>
            <table>
                  <tr>
                    <td style="text-align:center;"><img src="images/first.png" alt="✓"></td>
                    <td><a href="README.md">It is updatable link</a></td>
                  </tr>
                  <tr>
                    <td style="text-align:center;"><img src="artwork/readme/lfs.png" alt="✓"></td>
                    <td><a href="README.md">It is updatable link as lfs</a></td>
                  </tr>
                  <tr>
                    <td style="text-align:center;"><img src="https://img.shields.io/badge/%20✓-green?style=flat-square&color=276221" alt="✓"></td>
                    <td><a href="https://github.com/the-best-is-best/KFirebase/blob/main/FirebaseMessaging/readme.md">It is not updatable link</a></td>
                  </tr>
            </table>
            """.trimIndent()

        val expectedReadmeContent =
            """
            [This link should be updated](https://github.com/Kotlin/kotlindl/blob/master/docs/quick_start_guide.md)
            [This link should also be updated](https://github.com/Kotlin/kotlindl/blob/master/./docs/quick_start_guide.md)
            [This link should also be updated](https://raw.githubusercontent.com/Kotlin/kotlindl/master/artwork/readme/apps.png)
            ![This link should be updated as lfs](https://media.githubusercontent.com/media/Kotlin/kotlindl/master/artwork/readme/lfs.png)
            [This link should not be update](https://klibs.io/)
            [This link should also not be update](http://klibs.io/)
            <a href="https://github.com/jsoizo/kotlin-csv/blob/master/LICENSE">
              <img alt="License: Apache License 2.0" src="https://img.shields.io/badge/License-Apache License 2.0-yellow.svg" target="_blank" />
            </a>
            <table>
                  <tr>
                    <td style="text-align:center;"><img src="https://raw.githubusercontent.com/Kotlin/kotlindl/master/images/first.png" alt="✓"></td>
                    <td><a href="https://github.com/Kotlin/kotlindl/blob/master/README.md">It is updatable link</a></td>
                  </tr>
                  <tr>
                    <td style="text-align:center;"><img src="https://media.githubusercontent.com/media/Kotlin/kotlindl/master/artwork/readme/lfs.png" alt="✓"></td>
                    <td><a href="https://github.com/Kotlin/kotlindl/blob/master/README.md">It is updatable link as lfs</a></td>
                  </tr>
                  <tr>
                    <td style="text-align:center;"><img src="https://img.shields.io/badge/%20✓-green?style=flat-square&color=276221" alt="✓"></td>
                    <td><a href="https://github.com/the-best-is-best/KFirebase/blob/main/FirebaseMessaging/readme.md">It is not updatable link</a></td>
                  </tr>
            </table>
            """.trimIndent()

        whenever(lfsDetector.isLfsFile(any())).thenAnswer { invocation ->
            val url = invocation.getArgument<String>(0)
            url == "https://raw.githubusercontent.com/Kotlin/kotlindl/master/artwork/readme/lfs.png"
        }

        val processedMarkdownReadme = processor.process(readmeContent, "Kotlin", "kotlindl", "master", ScmProvider.GITHUB)

        Assertions.assertEquals(expectedReadmeContent, processedMarkdownReadme)
    }

    @Test
    fun `gitlab relative links use gitlab blob and raw paths without lfs rewrite`() {
        val readmeContent = """
            [doc link](docs/guide.md)
            ![image](artwork/logo.png)
            """.trimIndent()

        val expectedReadmeContent = """
            [doc link](https://gitlab.com/group/project/-/blob/main/docs/guide.md)
            ![image](https://gitlab.com/group/project/-/raw/main/artwork/logo.png)
            """.trimIndent()

        // Even if the detector reports LFS, GitLab serves it from the raw URL directly.
        whenever(lfsDetector.isLfsFile(any())).thenReturn(true)

        val processed = processor.process(readmeContent, "group", "project", "main", ScmProvider.GITLAB)

        Assertions.assertEquals(expectedReadmeContent, processed)
    }
}
