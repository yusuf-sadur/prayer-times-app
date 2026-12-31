package com.prayertimes.core

import com.prayertimes.core.update.UpdateVersionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionPolicyTest {

    @Test
    fun normalizeStripsPrefixAndWhitespace() {
        assertEquals("1.2.3", UpdateVersionPolicy.normalize("  v1.2.3  "))
        assertEquals("1.2.3", UpdateVersionPolicy.normalize("V1.2.3"))
        assertEquals("2.0.0", UpdateVersionPolicy.normalize("2.0.0"))
    }

    @Test
    fun compareSemverHandlesMultiDigitAndUnequalSegments() {
        assertTrue(UpdateVersionPolicy.compareSemver("1.10.0", "1.2.9") > 0)
        assertTrue(UpdateVersionPolicy.compareSemver("v1.2.2", "1.2.1") > 0)
        assertEquals(0, UpdateVersionPolicy.compareSemver("1.2", "1.2.0"))
        assertEquals(0, UpdateVersionPolicy.compareSemver("V1.2.0", "1.2.0"))
        assertTrue(UpdateVersionPolicy.compareSemver("1.2.0", "1.2.1") < 0)
    }

    @Test
    fun isNewerVersionChecksStrictlyGreater() {
        assertTrue(UpdateVersionPolicy.isNewerVersion("1.2.2", "1.2.1"))
        assertFalse(UpdateVersionPolicy.isNewerVersion("1.2.1", "1.2.1"))
        assertFalse(UpdateVersionPolicy.isNewerVersion("1.2.0", "1.2.1"))
    }

    @Test
    fun shouldNotifyUpdateSuppressesDuplicatesAndOlderVersions() {
        assertTrue(UpdateVersionPolicy.shouldNotifyUpdate("1.2.2", "1.2.1", null))
        assertTrue(UpdateVersionPolicy.shouldNotifyUpdate("1.2.2", "1.2.1", ""))
        assertFalse(UpdateVersionPolicy.shouldNotifyUpdate("1.2.2", "1.2.1", "1.2.2"))
        assertFalse(UpdateVersionPolicy.shouldNotifyUpdate("1.2.2", "1.2.1", "v1.2.2"))
        assertTrue(UpdateVersionPolicy.shouldNotifyUpdate("1.2.3", "1.2.1", "1.2.2"))
        assertFalse(UpdateVersionPolicy.shouldNotifyUpdate("1.2.2", "1.2.1", "1.2.3"))
        assertFalse(UpdateVersionPolicy.shouldNotifyUpdate("1.2.1", "1.2.1", null))
        assertFalse(UpdateVersionPolicy.shouldNotifyUpdate("1.2.0", "1.2.1", null))
    }
}
