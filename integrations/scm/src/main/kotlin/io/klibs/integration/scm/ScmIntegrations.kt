package io.klibs.integration.scm

import io.klibs.core.owner.ScmProvider
import org.springframework.stereotype.Component

/**
 * Resolves the [ScmIntegration] for a given [ScmProvider]. Backed by all adapter beans on the
 * classpath, keyed by their declared provider.
 */
@Component
class ScmIntegrations(integrations: List<ScmIntegration>) {

    private val byProvider: Map<ScmProvider, ScmIntegration> = integrations.associateBy { it.provider }

    fun get(provider: ScmProvider): ScmIntegration =
        byProvider[provider] ?: error("No ScmIntegration registered for provider: $provider")
}
