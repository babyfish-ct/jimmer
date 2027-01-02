package org.babyfish.jimmer

import org.babyfish.jimmer.meta.GeneratorVersionChecker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VersionContractTest {

    @Test
    fun testVersions() {
        assertEquals(
            "${JimmerVersion.major}.${JimmerVersion.minor}.${JimmerVersion.patch}",
            currentVersion()
        )
        assertEquals(currentVersion(), JimmerVersion.asString())
        assertTrue(isCurrentVersion(currentVersion()))
        assertFalse(isCurrentVersion("999.999.999"))
        assertTrue(Regex("\\d+\\.\\d+\\.\\d+").matches(generationVersion()))
    }

    @Test
    fun testCompareVersion() {
        assertEquals(0, compareVersion("1.2.3", "1.2.3"))
        assertTrue(compareVersion("1.2.3", "1.2.4") < 0)
        assertTrue(compareVersion("1.2.3", "1.3.0") < 0)
        assertTrue(compareVersion("2.0.0", "1.9.9") > 0)
    }

    @Test
    fun testGeneratorVersionChecker() {
        GeneratorVersionChecker.checkGeneratorVersion(
            generationVersion(),
            "example.Book",
            "KSP"
        )
        val error = assertFailsWith<IllegalStateException> {
            GeneratorVersionChecker.checkGeneratorVersion("0.0.0", "example.Book", "annotation processor")
        }
        assertTrue(error.message!!.contains("example.Book"))
        assertTrue(error.message!!.contains("annotation processor"))
    }
}
