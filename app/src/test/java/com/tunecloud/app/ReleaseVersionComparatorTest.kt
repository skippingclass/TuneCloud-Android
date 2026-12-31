package com.tunecloud.app

import com.tunecloud.app.data.update.ReleaseVersionComparator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseVersionComparatorTest {

    @Test
    fun `detects newer semantic versions across v-prefix and debug suffix`() {
        assertTrue(ReleaseVersionComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(ReleaseVersionComparator.isNewer("v1.1.0", "1.0.9-debug"))
        assertTrue(ReleaseVersionComparator.isNewer("V2.0.0", "1.9.9"))
        assertTrue(ReleaseVersionComparator.isNewer("1.0.0.1", "1.0.0"))
    }

    @Test
    fun `returns false for equal, older, or malformed versions`() {
        assertFalse(ReleaseVersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(ReleaseVersionComparator.isNewer("v1.0.0", "1.0.0-debug"))
        assertFalse(ReleaseVersionComparator.isNewer("v0.9.9", "1.0.0"))
        assertFalse(ReleaseVersionComparator.isNewer("v1.2.0", "1.3.0"))
        assertFalse(ReleaseVersionComparator.isNewer("invalid", "1.0.0"))
        assertFalse(ReleaseVersionComparator.isNewer("v1.0.0", ""))
    }
}
