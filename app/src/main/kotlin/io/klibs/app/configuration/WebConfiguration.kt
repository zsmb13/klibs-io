package io.klibs.app.configuration

import org.apache.tomcat.util.buf.EncodedSolidusHandling
import org.springframework.boot.tomcat.ConfigurableTomcatWebServerFactory
import org.springframework.boot.tomcat.TomcatConnectorCustomizer
import org.springframework.boot.web.server.WebServerFactoryCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.servlet.config.annotation.CorsRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebConfiguration : WebMvcConfigurer {

    override fun addCorsMappings(registry: CorsRegistry) {
        registry
            .addMapping("/**")
            .allowedMethods("*")
            .allowedHeaders("*")
    }

    /**
     * Let Tomcat pass %2F through undecoded so multi-segment SCM owners (GitLab nested groups) survive
     * as a single path segment. Spring Boot 4 dropped the `server.tomcat.encoded-solidus-handling`
     * property, so it must be set on the connector directly.
     */
    @Bean
    fun encodedSolidusCustomizer(): WebServerFactoryCustomizer<ConfigurableTomcatWebServerFactory> =
        WebServerFactoryCustomizer { factory ->
            factory.addConnectorCustomizers(TomcatConnectorCustomizer { connector ->
                connector.encodedSolidusHandling = EncodedSolidusHandling.PASS_THROUGH.value
            })
        }

    @Bean
    fun webClient(): WebClient = WebClient.builder().build()
}
