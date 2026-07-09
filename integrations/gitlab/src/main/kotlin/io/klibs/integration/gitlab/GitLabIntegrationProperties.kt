package io.klibs.integration.gitlab

import org.springframework.boot.context.properties.ConfigurationProperties
import java.io.File

@ConfigurationProperties("klibs.integration.gitlab")
data class GitLabIntegrationProperties(
    /**
     * Base URL of the GitLab REST v4 API. Defaults to gitlab.com; kept configurable so a
     * self-hosted instance can be pointed at later.
     */
    val apiBaseUrl: String = "https://gitlab.com/api/v4",
    val personalAccessToken: String? = null,
    val cache: Cache = Cache(),
) {
    data class Cache(
        val requestCachePath: File? = null,
        val requestCacheSizeMb: Int? = null,
    )
}
