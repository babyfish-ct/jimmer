package org.babyfish.jimmer.ksp

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.JsPlatformInfo
import com.google.devtools.ksp.processing.JvmPlatformInfo
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.NativePlatformInfo
import com.google.devtools.ksp.processing.PlatformInfo
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSNode
import java.io.File
import java.io.OutputStream
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KspPlatformTest {

    @Test
    fun `JVM and legacy environments are JVM targets`() {
        assertTrue(KspPlatform.isJvmTarget(emptyList()))
        assertTrue(KspPlatform.isJvmTarget(listOf(platform("JVM"))))
        assertTrue(KspPlatform.isJvmTarget(listOf(jvmPlatform())))
    }

    @Test
    fun `native JS and common metadata platforms are not JVM targets`() {
        assertFalse(KspPlatform.isJvmTarget(listOf(nativePlatform())))
        assertFalse(KspPlatform.isJvmTarget(listOf(jsPlatform())))
        assertFalse(KspPlatform.isJvmTarget(listOf(platform("Unknown"))))
        assertFalse(
            KspPlatform.isJvmTarget(
                listOf(jvmPlatform(), nativePlatform())
            )
        )
    }

    @Test
    fun `native platforms are native targets`() {
        assertTrue(KspPlatform.isNativeTarget(listOf(nativePlatform())))
        assertFalse(KspPlatform.isNativeTarget(listOf(jvmPlatform())))
        assertFalse(KspPlatform.isNativeTarget(listOf(jsPlatform())))
        assertTrue(KspPlatform.isNativeTarget(listOf(platform("Native"))))
    }

    @Test
    fun `processor accepts KMP main and test source directories`() {
        JimmerProcessor(environment("jimmer.dto.dirs" to "src/commonMain/dto,src/jvmMain/dto,src/nativeMain/dto"))
        JimmerProcessor(environment("jimmer.dto.testDirs" to "src/commonTest/dto,src/jvmTest/dto,src/nativeTest/dto"))
        JimmerProcessor(environment("jimmer.dto.dirs" to "src/iosArm64Main/dto"))
        JimmerProcessor(environment("jimmer.dto.testDirs" to "src/iosSimulatorArm64Test/dto"))
    }

    @Test
    fun `processor rejects source directories of the wrong category`() {
        assertFailsWith<GeneratorException> {
            JimmerProcessor(environment("jimmer.dto.dirs" to "src/commonTest/dto"))
        }
        assertFailsWith<GeneratorException> {
            JimmerProcessor(environment("jimmer.dto.testDirs" to "src/commonMain/dto"))
        }
        assertFailsWith<GeneratorException> {
            JimmerProcessor(environment("jimmer.dto.dirs" to "somewhere/dto"))
        }
    }

    private fun platform(name: String): PlatformInfo = object : PlatformInfo {
        override val platformName: String = name
    }

    private fun jvmPlatform(): JvmPlatformInfo = object : JvmPlatformInfo {
        override val platformName: String = "JVM"
        override val jvmTarget: String = "1.8"
        override val jvmDefaultMode: String = "disable"
    }

    private fun nativePlatform(): NativePlatformInfo = object : NativePlatformInfo {
        override val platformName: String = "Native"
        override val targetName: String = "linux_x64"
    }

    private fun jsPlatform(): JsPlatformInfo = object : JsPlatformInfo {
        override val platformName: String = "JS"
    }

    private fun environment(vararg options: Pair<String, String>): SymbolProcessorEnvironment =
        SymbolProcessorEnvironment(
            mapOf(*options),
            kotlin.KotlinVersion.CURRENT,
            TestCodeGenerator,
            TestLogger
        )

    private object TestCodeGenerator : CodeGenerator {
        override fun createNewFile(dependencies: Dependencies, packageName: String, fileName: String, extensionName: String): OutputStream = error("Not used")
        override fun createNewFileByPath(dependencies: Dependencies, path: String, extensionName: String): OutputStream = error("Not used")
        override fun associate(files: List<KSFile>, packageName: String, fileName: String, extensionName: String) {}
        override fun associateByPath(files: List<KSFile>, path: String, extensionName: String) {}
        override fun associateWithClasses(classes: List<KSClassDeclaration>, packageName: String, fileName: String, extensionName: String) {}
        override val generatedFile: Collection<File> = emptyList()
    }

    private object TestLogger : KSPLogger {
        override fun logging(message: String, symbol: KSNode?) {}
        override fun info(message: String, symbol: KSNode?) {}
        override fun warn(message: String, symbol: KSNode?) {}
        override fun error(message: String, symbol: KSNode?) {}
        override fun exception(e: Throwable) {}
    }
}
