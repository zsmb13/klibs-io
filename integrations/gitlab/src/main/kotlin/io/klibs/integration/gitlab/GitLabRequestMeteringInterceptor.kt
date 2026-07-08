package io.klibs.integration.gitlab

import io.micrometer.core.instrument.MeterRegistry
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Counts every outgoing HTTP request to the GitLab API as `klibs.gitlab.requests`.
 *
 * Label `origin` is a call-site identifier inferred from the URL path (e.g. `repository`,
 * `user`, `readme`), mapping dynamic paths to a bounded label set so cardinality stays sane.
 * Mirrors [io.klibs.integration.github.GitHubRequestMeteringInterceptor].
 */
class GitLabRequestMeteringInterceptor(
    private val meterRegistry: MeterRegistry,
) : Interceptor {

    enum class Origin(val label: String) {
        REPOSITORY("repository"),
        USER("user"),
        GROUP("group"),
        README("readme"),
        MARKDOWN("markdown"),
        OTHER("other"),
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        meterRegistry.counter(METER_NAME, "origin", inferOrigin(request.url).label).increment()
        return response
    }

    private fun inferOrigin(url: HttpUrl): Origin {
        val s = url.pathSegments
        // GitLab REST v4 paths look like: /api/v4/projects/{id}/repository/files/{path}/raw
        val v4 = s.dropWhile { it == "api" || it == "v4" }
        return when {
            v4.isEmpty() -> Origin.OTHER
            v4[0] == "markdown" -> Origin.MARKDOWN
            v4[0] == "users" -> Origin.USER
            v4[0] == "groups" -> Origin.GROUP
            v4[0] == "projects" -> when {
                v4.getOrNull(2) == "repository" && v4.getOrNull(3) == "files" -> Origin.README
                else -> Origin.REPOSITORY
            }
            else -> Origin.OTHER
        }
    }

    companion object {
        const val METER_NAME = "klibs.gitlab.requests"
    }
}
