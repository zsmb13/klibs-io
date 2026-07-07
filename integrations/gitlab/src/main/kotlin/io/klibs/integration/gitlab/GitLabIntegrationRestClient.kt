package io.klibs.integration.gitlab

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.PropertyNamingStrategies
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import io.klibs.integration.gitlab.model.GitLabLicense
import io.klibs.integration.gitlab.model.GitLabRepository
import io.klibs.integration.gitlab.model.GitLabUser
import io.klibs.integration.gitlab.model.ReadmeFetchResult
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.atomic.AtomicReference

@Component
internal class GitLabIntegrationRestClient(
    private val meterRegistry: MeterRegistry,
    @Qualifier("gitLabOkHttpClient")
    private val okHttpClient: OkHttpClient,
    private val properties: GitLabIntegrationProperties,
) : GitLabIntegration {

    private val json: ObjectMapper = ObjectMapper()
        .registerKotlinModule()
        .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    private val baseUrl: HttpUrl = requireNotNull(properties.apiBaseUrl.toHttpUrlOrNull()) {
        "Invalid GitLab apiBaseUrl: ${properties.apiBaseUrl}"
    }

    private val lastSuccessfulRequestTime = AtomicReference(Instant.now())

    init {
        Gauge.builder("klibs.gitlab.lastSuccessfulRequestTime") {
            (Instant.now().toEpochMilli() - lastSuccessfulRequestTime.get().toEpochMilli()).toDouble()
        }
            .description("Time since the last successful GitLab API request (ms)")
            .register(meterRegistry)
    }

    override fun getRepository(nativeId: Long): GitLabRepository? =
        fetchProject(projectUrl(nativeId).build())?.toModel()

    override fun getRepository(owner: String, name: String): GitLabRepository? {
        val url = baseUrl.newBuilder().addPathSegment("projects").addPathSegment("$owner/$name").build()
        return fetchProject(url)?.toModel()
    }

    override fun getUser(login: String): GitLabUser? {
        val usersUrl = baseUrl.newBuilder().addPathSegment("users").addQueryParameter("username", login).build()
        val userStub = getJson(usersUrl, Array<UserJson>::class.java)?.firstOrNull()
        if (userStub != null) {
            val user = getJson(
                baseUrl.newBuilder().addPathSegment("users").addPathSegment(userStub.id.toString()).build(),
                UserJson::class.java
            ) ?: userStub
            return user.toModel()
        }

        val groupUrl = baseUrl.newBuilder().addPathSegment("groups").addPathSegment(login).build()
        return getJson(groupUrl, GroupJson::class.java)?.toModel()
    }

    override fun getLicense(repositoryId: Long): GitLabLicense? {
        val url = projectUrl(repositoryId).addQueryParameter("license", "true").build()
        val license = fetchProject(url)?.license ?: return null
        val key = license.key ?: return null
        val name = license.name ?: return null
        return GitLabLicense(key = key, name = name)
    }

    override fun getReadmeWithModifiedSinceCheck(repositoryId: Long, modifiedSince: Instant): ReadmeFetchResult {
        // A failed project fetch (transient 5xx, network) must NOT be reported as NotFound — that
        // could make a caller wipe a previously-stored README. Absence of a README is signalled
        // only by a null readme_url (below) or a 404 on the raw file.
        val project = fetchProject(projectUrl(repositoryId).build())
            ?: return ReadmeFetchResult.Error(message = "Failed to fetch project $repositoryId")
        val ref = project.defaultBranch
        val path = readmePath(project.readmeUrl, ref) ?: return ReadmeFetchResult.NotFound

        if (modifiedSince.isAfter(Instant.EPOCH) && !readmeChangedSince(repositoryId, path, ref, modifiedSince)) {
            return ReadmeFetchResult.NotModified
        }

        val url = projectUrl(repositoryId)
            .addPathSegment("repository").addPathSegment("files").addPathSegment(path).addPathSegment("raw")
            .apply { ref?.let { addQueryParameter("ref", it) } }
            .build()
        execute(Request.Builder().url(url).get().build()).use { response ->
            return when (response.code) {
                200 -> ReadmeFetchResult.Content(response.body?.string() ?: "")
                404 -> ReadmeFetchResult.NotFound
                else -> {
                    logger.error("Unexpected {} fetching README raw for project {}", response.code, repositoryId)
                    ReadmeFetchResult.Error(status = response.code)
                }
            }
        }
    }

    override fun markdownRender(markdownText: String, contextRepositoryId: Long): String? = renderMarkdown(markdownText)

    override fun markdownToHtml(markdownText: String, contextRepositoryId: Long?): String? = renderMarkdown(markdownText)

    override fun getRepositoryTopics(repositoryId: Long): List<String> =
        fetchProject(projectUrl(repositoryId).build())?.topics
            ?.mapNotNull { it?.trim() }?.filter { it.isNotEmpty() }
            ?: emptyList()

    override fun getLastSuccessfulRequestTime(): Instant = lastSuccessfulRequestTime.get()

    // --- helpers ---

    private fun projectUrl(projectId: Long): HttpUrl.Builder =
        baseUrl.newBuilder().addPathSegment("projects").addPathSegment(projectId.toString())

    private fun fetchProject(url: HttpUrl): ProjectJson? = getJson(url, ProjectJson::class.java)

    private fun renderMarkdown(text: String): String? {
        val payload = json.writeValueAsString(mapOf("text" to text, "gfm" to true))
        val request = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegment("markdown").build())
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        execute(request).use { response ->
            // GitLab's POST /markdown returns 201 Created on success.
            if (!response.isSuccessful) {
                logger.warn("GitLab /markdown returned {}", response.code)
                return null
            }
            return json.readValue(response.body?.string() ?: return null, MarkdownResponse::class.java).html
        }
    }

    /** True if any commit touched [path] after [since]; on error, assume changed so we re-fetch. */
    private fun readmeChangedSince(projectId: Long, path: String, ref: String?, since: Instant): Boolean {
        val url = projectUrl(projectId)
            .addPathSegment("repository").addPathSegment("commits")
            .addQueryParameter("path", path)
            .apply { ref?.let { addQueryParameter("ref_name", it) } }
            .addQueryParameter("since", DateTimeFormatter.ISO_INSTANT.format(since))
            .addQueryParameter("per_page", "1")
            .build()
        val commits = getJson(url, Array<CommitJson>::class.java) ?: return true
        return commits.isNotEmpty()
    }

    /**
     * Extracts the repo-relative README path from a `.../-/blob/{branch}/{path}` web URL. Uses the
     * known [branch] to strip the exact prefix so branch names containing `/` don't corrupt the path.
     */
    private fun readmePath(readmeUrl: String?, branch: String?): String? {
        val afterBlob = readmeUrl?.substringAfter("/-/blob/", "").orEmpty()
        if (afterBlob.isEmpty()) return null
        val path = if (branch != null && afterBlob.startsWith("$branch/")) {
            afterBlob.removePrefix("$branch/")
        } else {
            afterBlob.substringAfter("/", "")
        }
        return path.takeIf { it.isNotBlank() }
    }

    private fun <T> getJson(url: HttpUrl, type: Class<T>): T? {
        execute(Request.Builder().url(url).get().build()).use { response ->
            if (response.code != 200) return null
            val body = response.body?.string() ?: return null
            return json.readValue(body, type)
        }
    }

    private fun execute(request: Request): Response {
        val sample = Timer.start(meterRegistry)
        try {
            return okHttpClient.newCall(request).execute()
        } finally {
            sample.stop(meterRegistry.timer("klibs.gitlab.request.time"))
            lastSuccessfulRequestTime.set(Instant.now())
        }
    }

    private fun ProjectJson.toModel(): GitLabRepository {
        val created = requireNotNull(parseInstant(createdAt)) { "created_at is null/invalid for project $id" }
        return GitLabRepository(
            nativeId = id,
            name = path,
            createdAt = created,
            description = description?.takeIf { it.isNotBlank() },
            defaultBranch = requireNotNull(defaultBranch) { "default_branch is null for project $id" },
            // full_path is the complete namespace (e.g. "group/subgroup" for nested groups);
            // fall back to path for older payloads.
            owner = requireNotNull(namespace?.fullPath ?: namespace?.path) { "namespace path is null for project $id" },
            hasIssues = issuesAccessLevel?.let { it != "disabled" } ?: true,
            hasWiki = wikiAccessLevel?.let { it != "disabled" } ?: true,
            stars = starCount,
            openIssues = openIssuesCount,
            lastActivity = parseInstant(lastActivityAt) ?: created,
        )
    }

    /** Parses GitLab ISO-8601 timestamps ("...Z" or with an explicit offset). */
    private fun parseInstant(value: String?): Instant? {
        val raw = value?.takeIf { it.isNotBlank() } ?: return null
        return try {
            OffsetDateTime.parse(raw).toInstant()
        } catch (e: DateTimeParseException) {
            logger.warn("Unparseable GitLab timestamp: {}", raw)
            null
        }
    }

    private fun UserJson.toModel(): GitLabUser = GitLabUser(
        id = id,
        login = username,
        type = "user",
        name = name?.takeIf { it.isNotBlank() } ?: username,
        company = organization?.takeIf { it.isNotBlank() },
        blog = websiteUrl?.takeIf { it.isNotBlank() },
        location = location?.takeIf { it.isNotBlank() },
        email = publicEmail?.takeIf { it.isNotBlank() },
        bio = bio?.takeIf { it.isNotBlank() },
        twitterUsername = twitter?.takeIf { it.isNotBlank() },
        followers = followers ?: 0,
        avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
    )

    private fun GroupJson.toModel(): GitLabUser = GitLabUser(
        id = id,
        login = fullPath ?: path,
        type = "group",
        name = name?.takeIf { it.isNotBlank() } ?: path,
        company = null,
        blog = null,
        location = null,
        email = null,
        bio = description?.takeIf { it.isNotBlank() },
        twitterUsername = null,
        followers = 0,
        avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
    )

    private data class ProjectJson(
        val id: Long,
        val path: String,
        val description: String? = null,
        val defaultBranch: String? = null,
        val createdAt: String? = null,
        val starCount: Int = 0,
        val openIssuesCount: Int? = null,
        val lastActivityAt: String? = null,
        val topics: List<String>? = null,
        val readmeUrl: String? = null,
        val issuesAccessLevel: String? = null,
        val wikiAccessLevel: String? = null,
        val namespace: NamespaceJson? = null,
        val license: LicenseJson? = null,
    )

    private data class NamespaceJson(
        val id: Long? = null,
        val path: String? = null,
        val fullPath: String? = null,
        val kind: String? = null,
    )

    private data class LicenseJson(val key: String? = null, val name: String? = null)

    private data class UserJson(
        val id: Long,
        val username: String,
        val name: String? = null,
        val bio: String? = null,
        val location: String? = null,
        val publicEmail: String? = null,
        val organization: String? = null,
        val websiteUrl: String? = null,
        val twitter: String? = null,
        val followers: Int? = null,
        val avatarUrl: String? = null,
    )

    private data class GroupJson(
        val id: Long,
        val path: String,
        val fullPath: String? = null,
        val name: String? = null,
        val description: String? = null,
        val avatarUrl: String? = null,
    )

    private data class MarkdownResponse(val html: String? = null)

    private data class CommitJson(val id: String? = null)

    private companion object {
        private val logger = LoggerFactory.getLogger(GitLabIntegrationRestClient::class.java)
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
