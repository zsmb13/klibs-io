package io.klibs.integration.gitlab

import io.micrometer.core.instrument.MeterRegistry
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.Configuration

@Configuration
@EnableConfigurationProperties(value = [GitLabIntegrationProperties::class])
@ComponentScan(basePackages = ["io.klibs.integration.gitlab"])
class GitLabIntegrationConfiguration {

    @Bean
    fun gitLabOkHttpClient(
        properties: GitLabIntegrationProperties,
        meterRegistry: MeterRegistry,
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .cache(createRequestCache(properties))
            .addInterceptor(GitLabRequestMeteringInterceptor(meterRegistry))
            .apply {
                properties.personalAccessToken?.takeIf { it.isNotBlank() }?.let { token ->
                    // GitLab authenticates via the PRIVATE-TOKEN header.
                    addInterceptor { chain ->
                        chain.proceed(chain.request().newBuilder().header("PRIVATE-TOKEN", token).build())
                    }
                }
            }
            .build()
    }

    private fun createRequestCache(properties: GitLabIntegrationProperties): Cache? {
        val requestCachePath = properties.cache.requestCachePath ?: return null
        val cacheSizeMb = properties.cache.requestCacheSizeMb ?: 10
        return Cache(
            directory = requestCachePath,
            maxSize = cacheSizeMb * 1024L * 1024L
        )
    }
}
