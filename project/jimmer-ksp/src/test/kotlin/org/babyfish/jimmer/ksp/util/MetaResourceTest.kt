package org.babyfish.jimmer.ksp.util

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class MetaResourceTest {

    @Test
    fun `resolves JVM KSP resource directory`() {
        val root = Files.createTempDirectory("jimmer-ksp-jvm-resource").toFile()
        try {
            val sourceDir = java.io.File(root, "build/generated/ksp/main/kotlin/demo").apply { mkdirs() }
            val resourceDir = java.io.File(root, "build/generated/ksp/main/resources/META-INF/jimmer").apply { mkdirs() }
            val file = assertNotNull(guessResourceFile(sourceDir, "entities"))
            assertEquals(java.io.File(resourceDir, "entities").canonicalPath, file.canonicalPath)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `resolves resource directory from the same KMP target label`() {
        val root = Files.createTempDirectory("jimmer-ksp-kmp-sibling-resource").toFile()
        try {
            val otherResourceDir = java.io.File(root, "build/generated/ksp/macosArm64/macosArm64Test/resources/META-INF/jimmer").apply { mkdirs() }
            java.io.File(otherResourceDir, "entities").writeText("OtherEntity\n")
            val sourceDir = java.io.File(root, "build/generated/ksp/jvm/jvmTest/kotlin/demo").apply { mkdirs() }
            val resourceDir = java.io.File(root, "build/generated/ksp/jvm/jvmTest/resources/META-INF/jimmer").apply { mkdirs() }
            val file = assertNotNull(guessResourceFile(sourceDir, "entities"))
            assertEquals(java.io.File(resourceDir, "entities").canonicalPath, file.canonicalPath)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `resolves KMP target resource directory`() {
        val root = Files.createTempDirectory("jimmer-ksp-kmp-resource").toFile()
        try {
            val sourceDir = java.io.File(root, "build/generated/ksp/jvm/jvmMain/kotlin/demo").apply { mkdirs() }
            val resourceDir = java.io.File(root, "build/generated/ksp/jvm/jvmMain/resources/META-INF/jimmer").apply { mkdirs() }
            val file = assertNotNull(guessResourceFile(sourceDir, "entities"))
            assertEquals(java.io.File(resourceDir, "entities").canonicalPath, file.canonicalPath)
        } finally {
            root.deleteRecursively()
        }
    }
}
