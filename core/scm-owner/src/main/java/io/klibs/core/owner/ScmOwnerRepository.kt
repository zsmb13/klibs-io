package io.klibs.core.owner

interface ScmOwnerRepository {

    fun upsert(entity: ScmOwnerEntity): ScmOwnerEntity

    fun updateLoginByNativeId(provider: ScmProvider, nativeId: Long, newLogin: String): Boolean

    fun findById(id: Int): ScmOwnerEntity?

    fun findByLogin(login: String): ScmOwnerEntity?

    /** Provider-scoped lookup; use during indexing since logins can collide across providers. */
    fun findByLogin(provider: ScmProvider, login: String): ScmOwnerEntity?

    fun findForUpdate(): ScmOwnerEntity?
}

