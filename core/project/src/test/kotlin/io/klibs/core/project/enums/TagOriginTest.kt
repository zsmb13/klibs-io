package io.klibs.core.project.enums

import io.klibs.core.owner.ScmProvider
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TagOriginTest {

    @Test
    fun `fromScmProvider maps each provider to its matching origin`() {
        assertEquals(TagOrigin.GITHUB, TagOrigin.fromScmProvider(ScmProvider.GITHUB))
        assertEquals(TagOrigin.GITLAB, TagOrigin.fromScmProvider(ScmProvider.GITLAB))
    }

    @Test
    fun `isScmTopic is true only for provider-sourced origins`() {
        assertTrue(TagOrigin.GITHUB.isScmTopic)
        assertTrue(TagOrigin.GITLAB.isScmTopic)
        assertFalse(TagOrigin.USER.isScmTopic)
        assertFalse(TagOrigin.AI.isScmTopic)
    }
}
