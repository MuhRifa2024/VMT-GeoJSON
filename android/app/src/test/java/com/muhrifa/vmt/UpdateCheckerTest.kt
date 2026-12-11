package com.muhrifa.vmt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test fun newerVersion() {
        assertTrue(UpdateChecker.isNewer("v0.2.1", "0.2.0"))
        assertTrue(UpdateChecker.isNewer("v0.3.0", "0.2.9"))
        assertTrue(UpdateChecker.isNewer("v0.2.10", "0.2.9")) // Dibandingkan sebagai angka, bukan teks.
        assertTrue(UpdateChecker.isNewer("v1.0.0", "0.99.99"))
    }

    @Test fun sameOrOlderVersion() {
        assertFalse(UpdateChecker.isNewer("v0.2.0", "0.2.0"))
        assertFalse(UpdateChecker.isNewer("v0.1.9", "0.2.0"))
    }

    @Test fun invalidVersionNeverPrompts() {
        assertFalse(UpdateChecker.isNewer("v0.3.0", "0.0.0-dev"))
        assertFalse(UpdateChecker.isNewer("", "0.2.0"))
        assertFalse(UpdateChecker.isNewer(null, "0.2.0"))
        assertNull(UpdateChecker.parseVersion("v0.2"))
    }
}
