package io.klibs.app.indexing

import io.klibs.app.util.BackoffProvider
import io.klibs.core.owner.ScmOwnerEntity
import io.klibs.core.owner.ScmOwnerRepository
import io.klibs.core.owner.ScmProvider
import io.klibs.core.project.ProjectEntity
import io.klibs.core.project.ProjectService
import io.klibs.core.project.enums.TagOrigin
import io.klibs.core.project.repository.ProjectRepository
import io.klibs.core.readme.ReadmeContentBuilder
import io.klibs.core.readme.entity.ReadmeMetadataEntity
import io.klibs.core.readme.repository.ReadmeMetadataRepository
import io.klibs.core.scm.repository.ScmRepositoryEntity
import io.klibs.core.scm.repository.ScmRepositoryRepository
import io.klibs.core.readme.service.ReadmeService
import io.klibs.integration.scm.ScmIntegration
import io.klibs.integration.scm.ScmIntegrations
import io.klibs.integration.scm.model.ScmReadmeFetchResult
import io.klibs.integration.scm.model.ScmRepository
import io.klibs.integration.scm.model.ScmUser
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit

@Service
class GitHubIndexingService(
    private val scmIntegrations: ScmIntegrations,

    private val scmRepositoryRepository: ScmRepositoryRepository,
    private val scmOwnerRepository: ScmOwnerRepository,
    private val readmeMetadataRepository: ReadmeMetadataRepository,

    private val readmeService: ReadmeService,
    private val readmeContentBuilder: ReadmeContentBuilder,
    private val projectRepository: ProjectRepository,
    @Qualifier("ownerBackoffProvider")
    private val ownerBackoffProvider: BackoffProvider,
    private val projectService: ProjectService,

    @Value("\${klibs.readme.reprocess-period-days}")
    private val readmeReprocessPeriodDays: Long
) {

    @Transactional
    fun syncOwnerWithGitHub() {
        var selectedOwnerId: Int? = null
        try {
            val ownerToUpdate = scmOwnerRepository.findForUpdate() ?: return

            if (ownerBackoffProvider.isBackedOff(ownerToUpdate.idNotNull)) {
                logger.debug(
                    "Selected ownerId={} login={} is in backoff; skipping this run",
                    ownerToUpdate.id,
                    ownerToUpdate.login
                )
                return
            }
            selectedOwnerId = ownerToUpdate.idNotNull

            val updated = updateOwner(ownerToUpdate)
            logger.debug("Updated GitHub owner: {}", updated)
            ownerBackoffProvider.onSuccess(ownerToUpdate.idNotNull)
        } catch (e: Exception) {
            logger.error("Error while updating a GitHub owner", e)
            selectedOwnerId?.let { ownerBackoffProvider.onFailure(it) }
        }
    }

    @Transactional
    fun updateRepo(repoToUpdate: ScmRepositoryEntity): ScmRepositoryEntity {
        val scm = scmIntegrations.get(repoToUpdate.provider)
        val ghRepo =
            scm.getRepository(repoToUpdate.nativeId) ?: scm.getRepository(
                repoToUpdate.ownerLogin,
                repoToUpdate.name
            )
        if (ghRepo == null) {
            // TODO disable indexing at all, remove / hide the project
            scmRepositoryRepository.setUpdatedAt(repoToUpdate.idNotNull, Instant.now()).also { require(it) }
            logger.warn("Unable to find the repository for update: $repoToUpdate. Skipping it.")
            return repoToUpdate.copy(updatedAtTs = Instant.now())
        }

        val ownerId = updateRepositoryOwnerIfChanged(repoToUpdate, ghRepo, scm)
        val projectEntity = projectRepository.findByNameAndScmRepoId(repoToUpdate.name, repoToUpdate.idNotNull)
            ?: error("Unable to find project entity for repoId=${repoToUpdate.idNotNull}")

        if (projectEntity.ownerId != ownerId) {
            logger.info("Updating project owner from ${projectEntity.ownerId} to $ownerId for projectId=${projectEntity.idNotNull}")
            projectRepository.updateOwnerId(projectEntity.idNotNull, ownerId)
        }

        val hasReadme = updateReadme(projectEntity, repoToUpdate, ghRepo, repoToUpdate.updatedAtTs, scm)
        val license = scm.getLicense(ghRepo.nativeId)

        val scmRepositoryEntity = repoToUpdate.copy(
            nativeId = ghRepo.nativeId,
            name = ghRepo.name,
            description = ghRepo.description,
            defaultBranch = ghRepo.defaultBranch,
            ownerId = ownerId,
            homepage = ghRepo.homepage,
            hasGhPages = ghRepo.hasPages,
            hasIssues = ghRepo.hasIssues,
            hasWiki = ghRepo.hasWiki,
            hasReadme = hasReadme,
            licenseKey = license?.key,
            licenseName = license?.name,
            stars = ghRepo.stars,
            openIssues = ghRepo.openIssues,
            lastActivityTs = ghRepo.lastActivity
        )

        logger.info("Updating ${ghRepo.owner}/${ghRepo.name}")
        val persistedRepo = if (scmRepositoryRepository.findByName(repoToUpdate.provider, ghRepo.owner, ghRepo.name) != null) {
            scmRepositoryRepository.update(scmRepositoryEntity)
        } else {
            scmRepositoryRepository.upsert(scmRepositoryEntity)
        }

        // After repository is persisted, fetch and update SCM topic tags for the linked project (if any)
        try {
            updateGithubTagsForProject(projectEntity, persistedRepo, scm)
        } catch (e: Exception) {
            logger.error("Failed to update GitHub tags for repoId=${persistedRepo.idNotNull}", e)
        }

        return persistedRepo
    }

    /**
     * @return owner_id to set for the repo
     */
    private fun updateRepositoryOwnerIfChanged(
        repoToUpdate: ScmRepositoryEntity,
        ghRepo: ScmRepository,
        scm: ScmIntegration,
    ): Int {
        val hasChangedOwner = !repoToUpdate.ownerLogin.equals(ghRepo.owner, ignoreCase = true)
        if (!hasChangedOwner) {
            // small chance it was relocated to the owner of the same name?
            // rename original to tmp1, create new with the same name, move from tmp1 to the new one
            return repoToUpdate.ownerId
        }

        val ghUser = scm.getUser(ghRepo.owner)
            ?: error("Unable to find user by login: ${ghRepo.owner}")

        val ownerEntity = scmOwnerRepository.findById(repoToUpdate.ownerId)
            ?: error("Unable to find owner entity by id: ${repoToUpdate.ownerId}")

        val relocatedToNewOwner = ghUser.id != ownerEntity.nativeId
        return if (relocatedToNewOwner) {
            indexOwner(ghUser, scm.provider).idNotNull
        } else {
            // this will get updated by the owner updater, it only needs the correct login
            scmOwnerRepository.updateLoginByNativeId(ownerEntity.provider, ownerEntity.nativeId, ghUser.login)
            ownerEntity.idNotNull
        }
    }

    /**
     * @return true if the repo has readme and it's been saved, false otherwise
     */
    private fun updateReadme(
        projectEntity: ProjectEntity,
        scmRepositoryEntity: ScmRepositoryEntity,
        ghRepo: ScmRepository,
        lastUpdatedTs: Instant,
        scm: ScmIntegration,
    ): Boolean {
        val readmeMetadataEntity = readmeMetadataRepository.findByScmRepoId(scmRepositoryEntity.idNotNull)
        val lastSyncedAt = readmeMetadataEntity?.lastSyncedAt ?: lastUpdatedTs

        return when (val result = scm.getReadmeWithModifiedSinceCheck(
            ghRepo.nativeId,
            lastSyncedAt
        )) {
            is ScmReadmeFetchResult.Content -> {
                processReadmeContent(
                    content = result.markdown,
                    ghRepo = ghRepo,
                    projectEntity = projectEntity,
                    scmRepoId = scmRepositoryEntity.idNotNull,
                    readmeMetadataEntity = readmeMetadataEntity,
                    provider = scm.provider,
                )
                true
            }

            is ScmReadmeFetchResult.NotModified -> {
                if (readmeMetadataEntity == null) {
                    logger.warn("Received NotModified but no readme metadata found for repo ${scmRepositoryEntity.idNotNull}")
                    return false
                }

                val reprocessThreshold = Instant.now().minus(readmeReprocessPeriodDays, ChronoUnit.DAYS)

                // reprocess at least once a week
                if (readmeMetadataEntity.lastProcessedAt.isBefore(reprocessThreshold)) {
                    val readmeRaw = readmeService.readReadmeRaw(
                        ReadmeService.ProjectInfo(
                            projectEntity.idNotNull,
                            projectEntity.scmRepoId,
                            projectEntity.name,
                            ghRepo.owner
                        )
                    ) ?: run {
                        logger.warn("Received NotModified but no readme content found for repo ${scmRepositoryEntity.idNotNull}")
                        return false
                    }

                    processReadmeContent(
                        content = readmeRaw,
                        ghRepo = ghRepo,
                        projectEntity = projectEntity,
                        scmRepoId = scmRepositoryEntity.idNotNull,
                        readmeMetadataEntity = readmeMetadataEntity,
                        provider = scm.provider,
                    )
                } else {
                    readmeMetadataEntity.apply {
                        this.lastSyncedAt = Instant.now()
                    }
                    readmeMetadataRepository.save(readmeMetadataEntity)
                }

                // README exists but hasn't changed; treat as having README
                true
            }

            is ScmReadmeFetchResult.NotFound -> false
            is ScmReadmeFetchResult.Error -> false
        }
    }

    private fun processReadmeContent(
        content: String,
        ghRepo: ScmRepository,
        projectEntity: ProjectEntity,
        scmRepoId: Int,
        readmeMetadataEntity: ReadmeMetadataEntity?,
        provider: ScmProvider,
        ) {
        val readmeContent = readmeContentBuilder.buildFromMarkdown(
            readmeMd = content,
            nativeId = ghRepo.nativeId,
            ownerLogin = ghRepo.owner,
            repoName = ghRepo.name,
            defaultBranch = ghRepo.defaultBranch,
            provider = provider,
        )
        readmeService.writeReadmeFiles(
            projectId = projectEntity.idNotNull,
            scmRepositoryId = scmRepoId,
            readmeMetadataEntity = readmeMetadataEntity,
            rawContent = readmeContent.raw,
            mdContent = readmeContent.markdown,
            htmlContent = readmeContent.html
        )
        projectEntity.minimizedReadme = readmeContent.minimized
        projectRepository.updateMinimizedReadme(projectEntity.idNotNull, readmeContent.minimized)
    }

    private fun updateOwner(ownerEntity: ScmOwnerEntity): ScmOwnerEntity {
        val scm = scmIntegrations.get(ownerEntity.provider)
        val ghUser = scm.getUser(ownerEntity.login)
            ?: error("Unable to find a user with login ${ownerEntity.login}")

        return scmOwnerRepository.upsert(
            ownerEntity.copy(
                nativeId = ghUser.id,
                type = ghUser.type,
                name = ghUser.name,
                description = ghUser.bio,
                location = ghUser.location,
                followers = ghUser.followers,
                company = ghUser.company,
                homepage = buildOwnerHomepageLink(ghUser.blog),
                twitterHandle = ghUser.twitterUsername,
                email = ghUser.email,
                updatedAtTs = Instant.now()
            )
        )
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun indexRepository(provider: ScmProvider, ownerLogin: String, name: String): ScmRepositoryEntity? {
        val entity = scmRepositoryRepository.findByName(provider, ownerLogin, name)
        if (entity != null) return entity

        logger.debug("Indexing a {} repository: {}/{}", provider, ownerLogin, name)
        val scm = scmIntegrations.get(provider)
        val repo = scm.getRepository(ownerLogin, name) ?: return null

        if (repo.hasBeenRelocated(originalOwnerLogin = ownerLogin, originalName = name)) {
            logger.debug("The indexed repository has been relocated: {}", repo)

            val relocatedEntity = scmRepositoryRepository.findByNativeId(provider, repo.nativeId)
            if (relocatedEntity != null) return relocatedEntity
        }

        val ownerEntity = indexOwner(repo.owner, provider)
        val license = scm.getLicense(repo.nativeId)

        val persistedEntity = scmRepositoryRepository.upsert(
            ScmRepositoryEntity(
                provider = provider,
                nativeId = repo.nativeId,
                name = repo.name,
                description = repo.description,
                defaultBranch = repo.defaultBranch,
                createdTs = repo.createdAt,
                ownerId = ownerEntity.idNotNull,
                ownerType = ownerEntity.type,
                ownerLogin = ownerEntity.login,
                homepage = repo.homepage,
                hasGhPages = repo.hasPages,
                hasIssues = repo.hasIssues,
                hasWiki = repo.hasWiki,
                hasReadme = false, // to be set later
                licenseKey = license?.key,
                licenseName = license?.name,
                stars = repo.stars,
                openIssues = repo.openIssues,
                lastActivityTs = repo.lastActivity,
                updatedAtTs = Instant.now()
            )
        )

        return persistedEntity
    }

    private fun ScmRepository.hasBeenRelocated(originalOwnerLogin: String, originalName: String): Boolean {
        return !originalOwnerLogin.equals(this.owner, ignoreCase = true)
                || !originalName.equals(this.name, ignoreCase = true)
    }


    private fun indexOwner(ownerLogin: String, provider: ScmProvider): ScmOwnerEntity {
        val persistedEntity = scmOwnerRepository.findByLogin(provider, ownerLogin)
        if (persistedEntity != null) return persistedEntity

        val ghUser = scmIntegrations.get(provider).getUser(ownerLogin)
            ?: error("Unable to find the following user: $ownerLogin")

        return indexOwner(ghUser, provider)
    }

    private fun indexOwner(ghUser: ScmUser, provider: ScmProvider): ScmOwnerEntity {
        return scmOwnerRepository.upsert(
            ScmOwnerEntity(
                id = null,
                provider = provider,
                nativeId = ghUser.id,
                type = ghUser.type,
                login = ghUser.login,
                name = ghUser.name,
                description = ghUser.bio,
                location = ghUser.location,
                followers = ghUser.followers,
                company = ghUser.company,
                homepage = buildOwnerHomepageLink(ghUser.blog),
                twitterHandle = ghUser.twitterUsername,
                email = ghUser.email,
                updatedAtTs = Instant.now()
            )
        )
    }

    private fun buildOwnerHomepageLink(homepage: String?): String? {
        val url = homepage ?: return null

        return when {
            url.startsWith("https://") -> url
            url.startsWith("http://") -> url.replaceFirst("http://", "https://")
            else -> "https://$url"
        }
    }

    private fun updateGithubTagsForProject(
        projectEntity: ProjectEntity?,
        scmRepositoryEntity: ScmRepositoryEntity?,
        scm: ScmIntegration,
    ) {
        if (projectEntity == null || scmRepositoryEntity == null) return
        val repositoryTopics = scm.getRepositoryTopics(scmRepositoryEntity.nativeId)
        try {
            projectService.updateProjectTags(
                scmRepositoryEntity.name,
                scmRepositoryEntity.ownerLogin,
                repositoryTopics,
                // TODO(M4 follow-up): TagOrigin has no GITLAB variant yet; topic tags from any
                //  provider are currently labelled GITHUB.
                TagOrigin.GITHUB,
                provider = scm.provider,
            )
        } catch (e: Exception) {
            logger.error("Failed to update SCM topic tags for projectId=${projectEntity.idNotNull}", e)
        }
    }

    private companion object {
        private val logger = LoggerFactory.getLogger(GitHubIndexingService::class.java)
    }
}
