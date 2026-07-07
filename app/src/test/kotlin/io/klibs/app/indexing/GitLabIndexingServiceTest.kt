package io.klibs.app.indexing

import BaseUnitWithDbLayerTest
import io.klibs.app.util.BackoffProvider
import io.klibs.core.owner.ScmProvider
import io.klibs.core.project.repository.ProjectRepository
import io.klibs.core.readme.service.S3ReadmeCRUDService
import io.klibs.core.scm.repository.ScmRepositoryRepository
import io.klibs.integration.github.GitHubIntegration
import io.klibs.integration.gitlab.GitLabIntegration
import io.klibs.integration.gitlab.model.GitLabLicense
import io.klibs.integration.gitlab.model.GitLabRepository
import io.klibs.integration.gitlab.model.ReadmeFetchResult
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.context.jdbc.Sql
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * End-to-end check that a GitLab-hosted repository flows through the neutral `ScmIntegration` seam:
 * dispatch by `provider`, GitLab model normalization, README build, and persistence with the
 * GITLAB provider preserved.
 */
class GitLabIndexingServiceTest : BaseUnitWithDbLayerTest() {

    @Autowired
    private lateinit var uut: GitHubIndexingService

    @Autowired
    private lateinit var scmRepositoryRepository: ScmRepositoryRepository

    @Autowired
    private lateinit var projectRepository: ProjectRepository

    @MockitoBean
    private lateinit var gitLabIntegration: GitLabIntegration

    @MockitoBean
    private lateinit var gitHubIntegration: GitHubIntegration

    @MockitoBean
    private lateinit var s3ReadmeService: S3ReadmeCRUDService

    @Test
    @Sql(scripts = ["classpath:sql/GitLabIndexingServiceTest/insert-gitlab-repository-for-update.sql"])
    fun `updateRepo indexes a GitLab repository through the neutral seam`() {
        val nativeId = 700200L
        val ownerLogin = "kotlin-group"

        val repositoryBeforeTest = scmRepositoryRepository.findByNativeId(nativeId)
        assertNotNull(repositoryBeforeTest, "GitLab repository should exist before test")
        assertEquals(ScmProvider.GITLAB, repositoryBeforeTest.provider)

        val glRepo = GitLabRepository(
            nativeId = nativeId,
            name = "kmp-lib",
            createdAt = Instant.now().minusSeconds(7200),
            description = "Updated GitLab repository",
            defaultBranch = "main",
            owner = ownerLogin,
            homepage = "https://updated-example.com",
            hasPages = true,
            hasIssues = true,
            hasWiki = true,
            stars = 77,
            openIssues = 3,
            lastActivity = Instant.now(),
        )

        whenever(gitLabIntegration.getRepository(nativeId)).thenReturn(glRepo)
        whenever(gitLabIntegration.getLicense(nativeId)).thenReturn(GitLabLicense("apache-2.0", "Apache License 2.0"))
        whenever(gitLabIntegration.getReadmeWithModifiedSinceCheck(eq(nativeId), any()))
            .thenReturn(ReadmeFetchResult.Content("GitLab readme"))
        whenever(gitLabIntegration.markdownToHtml("GitLab readme", nativeId)).thenReturn("<p>GitLab readme</p>")
        whenever(gitLabIntegration.markdownRender("GitLab readme", nativeId)).thenReturn("GitLab readme (rendered)")
        whenever(gitLabIntegration.getRepositoryTopics(nativeId)).thenReturn(emptyList())

        uut.updateRepo(repositoryBeforeTest)

        val repositoryAfterTest = scmRepositoryRepository.findByNativeId(ScmProvider.GITLAB, nativeId)
        assertNotNull(repositoryAfterTest, "GitLab repository should exist after test")

        val expected = repositoryBeforeTest.copy(
            description = glRepo.description,
            homepage = glRepo.homepage,
            hasGhPages = glRepo.hasPages,
            stars = glRepo.stars,
            openIssues = glRepo.openIssues,
            licenseKey = "apache-2.0",
            licenseName = "Apache License 2.0",
            hasReadme = true,
            updatedAtTs = repositoryAfterTest.updatedAtTs,
            lastActivityTs = repositoryAfterTest.lastActivityTs,
        )
        assertEquals(expected, repositoryAfterTest)
        assertEquals(ScmProvider.GITLAB, repositoryAfterTest.provider, "Provider must remain GITLAB after update")

        val projectAfterTest = projectRepository.findByScmRepoId(repositoryAfterTest.idNotNull)
        assertNotNull(projectAfterTest, "Project should exist after test")
        assertEquals("GitLab readme", projectAfterTest.minimizedReadme)
    }
}
