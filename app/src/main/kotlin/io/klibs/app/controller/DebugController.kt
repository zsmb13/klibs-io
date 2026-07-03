package io.klibs.app.controller

import io.klibs.app.indexing.PackageIndexingService
import io.klibs.app.util.toIndexRequest
import io.klibs.core.pckg.repository.IndexingRequestRepository
import io.klibs.integration.maven.MavenArtifact
import io.klibs.integration.maven.ScraperType
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody

@Tag(name = "Debug", description = "Internal endpoints to debug something. DO NOT USE FOR ANYTHING!")
@Controller
@ConditionalOnProperty("klibs.debug", havingValue = "true")
@Profile("!prod")
class DebugController(
    private val indexingRequestRepository: IndexingRequestRepository,
    private val packageIndexingService: PackageIndexingService,
) {
    @GetMapping("/")
    fun index() = "redirect:/api-docs/swagger-ui.html"

    /**
     * Force-indexes a single Maven coordinate without enabling the full crawl. Queues an indexing
     * request and processes the next queued item. Handy for demoing e.g. a `gitlab.com`-hosted library.
     */
    @ResponseBody
    @PostMapping("/debug/index")
    fun forceIndex(
        @RequestParam groupId: String,
        @RequestParam artifactId: String,
        @RequestParam version: String,
        @RequestParam(defaultValue = "CENTRAL_SONATYPE") scraper: ScraperType,
    ): String {
        val request = MavenArtifact(groupId, artifactId, version, scraper).toIndexRequest()
        indexingRequestRepository.save(request)
        val processed = packageIndexingService.processPackageQueue()
        return "Queued $groupId:$artifactId:$version via $scraper; processedQueue=$processed"
    }
}
