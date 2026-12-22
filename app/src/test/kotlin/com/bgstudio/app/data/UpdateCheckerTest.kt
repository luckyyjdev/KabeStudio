package com.bgstudio.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun isNewerVersion_comparesSemanticVersionsAccurately() {
        assertTrue(UpdateChecker.isNewerVersion("v1.0.2", "1.0.1"))
        assertTrue(UpdateChecker.isNewerVersion("V1.1.0", "1.0.9"))
        assertTrue(UpdateChecker.isNewerVersion("2.0.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewerVersion("1.0.1.1", "1.0.1"))

        assertFalse(UpdateChecker.isNewerVersion("v1.0.1", "1.0.1"))
        assertFalse(UpdateChecker.isNewerVersion("1.0.0", "1.0.1"))
        assertFalse(UpdateChecker.isNewerVersion("0.9.9", "1.0.0"))
    }

    @Test
    fun isNewerVersion_handlesPreReleaseTagsCorrectly() {
        assertTrue(UpdateChecker.isNewerVersion("v1.0.3-beta.1", "1.0.2"))
        assertTrue(UpdateChecker.isNewerVersion("v1.0.3", "1.0.3-beta.1"))
        assertTrue(UpdateChecker.isNewerVersion("v1.0.3-beta.2", "1.0.3-beta.1"))
        assertTrue(UpdateChecker.isNewerVersion("v1.0.3-rc.1", "1.0.3-beta.9"))

        assertFalse(UpdateChecker.isNewerVersion("v1.0.3-beta.1", "1.0.3"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0.3-beta.1", "1.0.3-beta.1"))
        assertFalse(UpdateChecker.isNewerVersion("v1.0.2-rc.1", "1.0.2"))
    }
}
