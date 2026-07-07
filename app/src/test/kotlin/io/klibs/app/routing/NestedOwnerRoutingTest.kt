package io.klibs.app.routing

import io.klibs.app.Application
import io.klibs.integration.ai.AiService
import io.klibs.integration.github.GitHubIntegration
import io.klibs.integration.gitlab.GitLabIntegration
import io.awspring.cloud.s3.S3Template
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.ai.model.openai.autoconfigure.OpenAiAudioSpeechAutoConfiguration
import org.springframework.ai.model.openai.autoconfigure.OpenAiAudioTranscriptionAutoConfiguration
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration
import org.springframework.ai.model.openai.autoconfigure.OpenAiEmbeddingAutoConfiguration
import org.springframework.ai.model.openai.autoconfigure.OpenAiImageAutoConfiguration
import org.springframework.ai.model.openai.autoconfigure.OpenAiModerationAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.context.jdbc.Sql
import org.springframework.test.context.jdbc.Sql.ExecutionPhase
import org.testcontainers.containers.PostgreSQLContainer
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Real-HTTP (RANDOM_PORT) check that a multi-segment SCM owner survives the full request chain —
 * Tomcat encoded-solidus handling, Spring Security's firewall, and @PathVariable decoding — which
 * MockMvc cannot exercise. A GitLab nested-group owner is addressed with a %2F-encoded slash.
 */
@ActiveProfiles("test")
@SpringBootTest(classes = [Application::class], webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnableAutoConfiguration(
    exclude = [
        OpenAiChatAutoConfiguration::class,
        OpenAiAudioTranscriptionAutoConfiguration::class,
        OpenAiAudioSpeechAutoConfiguration::class,
        OpenAiEmbeddingAutoConfiguration::class,
        OpenAiImageAutoConfiguration::class,
        OpenAiModerationAutoConfiguration::class,
    ]
)
@TestPropertySource(properties = ["spring.sql.init.mode=NEVER"])
@Sql(value = ["classpath:sql/truncate.sql"], executionPhase = ExecutionPhase.AFTER_TEST_METHOD)
class NestedOwnerRoutingTest {

    @LocalServerPort
    private var port: Int = 0

    @MockitoBean
    private lateinit var aiService: AiService

    @MockitoBean
    private lateinit var s3Template: S3Template

    @MockitoBean
    private lateinit var gitHubIntegration: GitHubIntegration

    @MockitoBean
    private lateinit var gitLabIntegration: GitLabIntegration

    @Test
    @Sql(value = ["classpath:sql/NestedOwnerRoutingTest/insert-nested-gitlab-owner.sql"])
    fun `owner endpoint serves a nested-group owner addressed with an encoded slash`() {
        // %2F keeps the multi-segment namespace within a single path segment.
        val uri = URI.create("http://localhost:$port/owner/opensavvy%2Fgroundwork/details")

        val response = HttpClient.newHttpClient()
            .send(HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString())

        assertEquals(200, response.statusCode(), "encoded-slash owner path should route to the controller")
        assertTrue(response.body().contains("\"login\":\"opensavvy/groundwork\""), "body: ${response.body()}")
    }

    companion object {
        private val postgresContainer: PostgreSQLContainer<Nothing> by lazy {
            PostgreSQLContainer<Nothing>("postgres:17.0").apply {
                withDatabaseName("testdb")
                withUsername("testuser")
                withPassword("testpass")
                start()
            }
        }

        @JvmStatic
        @DynamicPropertySource
        fun props(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url") { postgresContainer.jdbcUrl }
            registry.add("spring.datasource.username") { postgresContainer.username }
            registry.add("spring.datasource.password") { postgresContainer.password }
            registry.add("klibs.readme.s3.bucket-name") { "test-bucket" }
            registry.add("klibs.readme.s3.prefix") { "readme" }
            registry.add("klibs.integration.github.cache.request-cache-path") { "build/tmp/gh-req-cache" }
        }
    }
}
