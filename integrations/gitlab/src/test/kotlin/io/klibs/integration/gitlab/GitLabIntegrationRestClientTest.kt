package io.klibs.integration.gitlab

import io.klibs.integration.gitlab.model.ReadmeFetchResult
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

class GitLabIntegrationRestClientTest {

    private val meterRegistry = SimpleMeterRegistry()

    private fun client(handler: (Request) -> Response): GitLabIntegration =
        GitLabIntegrationRestClient(
            meterRegistry = meterRegistry,
            okHttpClient = OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain -> handler(chain.request()) })
                .build(),
            properties = GitLabIntegrationProperties(apiBaseUrl = "https://gitlab.test/api/v4"),
        )

    private fun ok(req: Request, body: String) = resp(req, 200, body)

    private fun resp(req: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("m")
            .body(body.toResponseBody("application/json".toMediaTypeOrNull()))
            .build()

    private val projectJson = """
        {
          "id": 123,
          "path": "myrepo",
          "name": "My Repo",
          "description": "A lib",
          "default_branch": "main",
          "created_at": "2020-01-02T03:04:05Z",
          "star_count": 42,
          "open_issues_count": 3,
          "last_activity_at": "2021-06-07T08:09:10Z",
          "topics": ["kotlin", "kmp"],
          "readme_url": "https://gitlab.test/grp/myrepo/-/blob/main/README.md",
          "issues_access_level": "enabled",
          "wiki_access_level": "disabled",
          "namespace": {"id": 9, "path": "grp", "kind": "group"}
        }
    """.trimIndent()

    @Test
    fun `getRepository by id maps project fields`() {
        val integration = client { req ->
            assertEquals("/api/v4/projects/123", req.url.encodedPath)
            ok(req, projectJson)
        }

        val repo = requireNotNull(integration.getRepository(123L))
        assertEquals(123L, repo.nativeId)
        assertEquals("myrepo", repo.name)
        assertEquals("grp", repo.owner)
        assertEquals("main", repo.defaultBranch)
        assertEquals("A lib", repo.description)
        assertEquals(42, repo.stars)
        assertEquals(3, repo.openIssues)
        assertTrue(repo.hasIssues)
        assertEquals(false, repo.hasWiki)
        assertEquals(Instant.parse("2020-01-02T03:04:05Z"), repo.createdAt)
        assertEquals(Instant.parse("2021-06-07T08:09:10Z"), repo.lastActivity)
    }

    @Test
    fun `getRepository by id returns null on 404`() {
        val integration = client { req -> resp(req, 404, "{}") }
        assertNull(integration.getRepository(999L))
    }

    @Test
    fun `getRepository by owner and name url-encodes the path`() {
        val integration = client { req ->
            assertEquals("/api/v4/projects/grp%2Fmyrepo", req.url.encodedPath)
            ok(req, projectJson)
        }
        assertEquals("myrepo", integration.getRepository("grp", "myrepo")?.name)
    }

    @Test
    fun `getUser resolves a personal namespace to a user`() {
        val integration = client { req ->
            when {
                req.url.encodedPath == "/api/v4/users" -> ok(req, """[{"id": 7, "username": "alice"}]""")
                req.url.encodedPath == "/api/v4/users/7" -> ok(
                    req,
                    """{"id":7,"username":"alice","name":"Alice","bio":"hi","location":"NYC",
                       "public_email":"a@x.com","organization":"Acme","website_url":"https://a.dev",
                       "twitter":"alicetw","followers":5,"avatar_url":"https://gitlab.com/uploads/alice.png"}""".trimIndent()
                )
                else -> resp(req, 404, "{}")
            }
        }

        val user = requireNotNull(integration.getUser("alice"))
        assertEquals("user", user.type)
        assertEquals("alice", user.login)
        assertEquals("Alice", user.name)
        assertEquals("Acme", user.company)
        assertEquals("https://a.dev", user.blog)
        assertEquals("a@x.com", user.email)
        assertEquals("alicetw", user.twitterUsername)
        assertEquals(5, user.followers)
        assertEquals("https://gitlab.com/uploads/alice.png", user.avatarUrl)
    }

    @Test
    fun `getUser falls back to a group namespace`() {
        val integration = client { req ->
            when {
                req.url.encodedPath == "/api/v4/users" -> ok(req, "[]")
                req.url.encodedPath == "/api/v4/groups/grp" ->
                    ok(req, """{"id":50,"path":"grp","name":"The Group","description":"grp desc","avatar_url":"https://gitlab.com/uploads/grp.png"}""")
                else -> resp(req, 404, "{}")
            }
        }

        val owner = requireNotNull(integration.getUser("grp"))
        assertEquals("group", owner.type)
        assertEquals("grp", owner.login)
        assertEquals("The Group", owner.name)
        assertEquals("grp desc", owner.bio)
        assertEquals(0, owner.followers)
        assertEquals("https://gitlab.com/uploads/grp.png", owner.avatarUrl)
    }

    @Test
    fun `getLicense reads the project license`() {
        val integration = client { req ->
            assertEquals("license=true", req.url.query)
            ok(req, projectJson.dropLast(1) + ""","license":{"key":"mit","name":"MIT License"}}""")
        }
        val license = requireNotNull(integration.getLicense(123L))
        assertEquals("mit", license.key)
        assertEquals("MIT License", license.name)
    }

    @Test
    fun `getReadme returns content on 200`() {
        val integration = client { req ->
            when {
                req.url.encodedPath == "/api/v4/projects/123" -> ok(req, projectJson)
                req.url.encodedPath == "/api/v4/projects/123/repository/files/README.md/raw" ->
                    resp(req, 200, "# Hello")
                else -> resp(req, 404, "{}")
            }
        }
        val result = integration.getReadmeWithModifiedSinceCheck(123L)
        assertTrue(result is ReadmeFetchResult.Content)
        assertEquals("# Hello", (result as ReadmeFetchResult.Content).markdown)
    }

    @Test
    fun `getReadme returns NotFound when project has no readme url`() {
        val noReadme = projectJson.replace(
            "\"readme_url\": \"https://gitlab.test/grp/myrepo/-/blob/main/README.md\",", ""
        )
        val integration = client { req -> ok(req, noReadme) }
        assertTrue(integration.getReadmeWithModifiedSinceCheck(123L) is ReadmeFetchResult.NotFound)
    }

    @Test
    fun `getReadme returns Error when the project fetch fails`() {
        val integration = client { req -> resp(req, 503, "{}") }
        assertTrue(integration.getReadmeWithModifiedSinceCheck(123L) is ReadmeFetchResult.Error)
    }

    @Test
    fun `getReadme extracts the path correctly when the default branch name contains a slash`() {
        val slashedBranch = projectJson
            .replace("\"default_branch\": \"main\"", "\"default_branch\": \"release/2.0\"")
            .replace("/-/blob/main/README.md", "/-/blob/release/2.0/README.md")
        val integration = client { req ->
            when {
                req.url.encodedPath == "/api/v4/projects/123" -> ok(req, slashedBranch)
                req.url.encodedPath == "/api/v4/projects/123/repository/files/README.md/raw" ->
                    resp(req, 200, "# Hello")
                else -> resp(req, 404, "{}")
            }
        }
        val result = integration.getReadmeWithModifiedSinceCheck(123L)
        assertEquals("# Hello", (result as ReadmeFetchResult.Content).markdown)
    }

    @Test
    fun `getReadme returns NotModified when no commit touched it since`() {
        val integration = client { req ->
            when {
                req.url.encodedPath == "/api/v4/projects/123" -> ok(req, projectJson)
                req.url.encodedPath == "/api/v4/projects/123/repository/commits" -> ok(req, "[]")
                else -> resp(req, 200, "# should not be fetched")
            }
        }
        val result = integration.getReadmeWithModifiedSinceCheck(123L, Instant.parse("2024-01-01T00:00:00Z"))
        assertTrue(result is ReadmeFetchResult.NotModified)
    }

    @Test
    fun `getRepositoryTopics reads project topics`() {
        val integration = client { req -> ok(req, projectJson) }
        assertEquals(listOf("kotlin", "kmp"), integration.getRepositoryTopics(123L))
    }

    @Test
    fun `markdownToHtml posts to the markdown endpoint`() {
        val integration = client { req ->
            assertEquals("/api/v4/markdown", req.url.encodedPath)
            assertEquals("POST", req.method)
            ok(req, """{"html":"<h1>H</h1>"}""")
        }
        assertEquals("<h1>H</h1>", integration.markdownToHtml("# H", null))
    }
}
