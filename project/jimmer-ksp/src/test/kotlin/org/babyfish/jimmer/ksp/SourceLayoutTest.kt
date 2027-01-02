package org.babyfish.jimmer.ksp

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SourceLayoutTest {

    @Test
    fun `recognizes JVM and KMP test source sets`() {
        assertTrue(SourceLayout.isTestPath("/work/model/src/test/kotlin/demo/A.kt"))
        assertTrue(SourceLayout.isTestPath("/work/model/src/jvmTest/kotlin/demo/A.kt"))
        assertTrue(SourceLayout.isTestPath("/work/model/src/commonTest/kotlin/demo/A.kt"))
        assertTrue(SourceLayout.isTestPath("/work/model/src/nativeTest/kotlin/demo/A.kt"))
        assertTrue(SourceLayout.isTestPath("/work/model/src/iosSimulatorArm64Test/kotlin/demo/A.kt"))
        assertTrue(SourceLayout.isTestPath("C:\\work\\model\\src\\commonTest\\kotlin\\demo\\A.kt"))

        assertFalse(SourceLayout.isTestPath("/work/model/src/main/kotlin/demo/A.kt"))
        assertFalse(SourceLayout.isTestPath("/work/model/src/jvmMain/kotlin/demo/A.kt"))
        assertFalse(SourceLayout.isTestPath("/work/model/src/commonMain/kotlin/demo/A.kt"))
        assertFalse(SourceLayout.isTestPath("/work/model/src/nativeMain/kotlin/demo/A.kt"))
        assertFalse(SourceLayout.isTestPath("/work/model/src/iosArm64Main/kotlin/demo/A.kt"))
    }

    @Test
    fun `recognizes JVM and KMP source set directories`() {
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/main/dto", false))
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/jvmMain/dto", false))
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/commonMain/dto", false))
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/nativeMain/dto", false))
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/iosArm64Main/dto", false))
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/test/dto", true))
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/jvmTest/dto", true))
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/commonTest/dto", true))
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/nativeTest/dto", true))
        assertTrue(SourceLayout.isAllowedSourceSetDir("src/iosArm64Test/dto", true))

        assertFalse(SourceLayout.isAllowedSourceSetDir("src/commonMain/dto", true))
        assertFalse(SourceLayout.isAllowedSourceSetDir("src/commonTest/dto", false))
        assertFalse(SourceLayout.isAllowedSourceSetDir("src/custom/dto", false))
        assertFalse(SourceLayout.isAllowedSourceSetDir("/tmp/dto", false))
        assertFalse(SourceLayout.isAllowedSourceSetDir("dto", false))
    }
}
