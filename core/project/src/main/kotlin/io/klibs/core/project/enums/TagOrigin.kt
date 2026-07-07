package io.klibs.core.project.enums

import io.klibs.core.owner.ScmProvider

/**
 * Origin of a project tag entry.
 *
 * Stored as string in the DB (see PackageEntity @Enumerated reference).
 */
enum class TagOrigin {
    USER,
    GITHUB,
    GITLAB,
    AI;

    /** Tags harvested from an SCM provider's repository topics (as opposed to user- or AI-supplied). */
    val isScmTopic: Boolean
        get() = this == GITHUB || this == GITLAB

    companion object {
        fun fromScmProvider(provider: ScmProvider): TagOrigin = when (provider) {
            ScmProvider.GITHUB -> GITHUB
            ScmProvider.GITLAB -> GITLAB
        }
    }
}
