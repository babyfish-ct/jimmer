package org.babyfish.jimmer.ksp.dto

import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import org.babyfish.jimmer.meta.ImmutableType
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import kotlin.test.*

@OptIn(ExperimentalCompilerApi::class)
class InheritanceVersionTest : AbstractTest() {

    @Test
    fun `derived entity cannot declare a version`() = checkHierarchy("child")

    @Test
    fun `derived entity cannot inherit a version from another mapped superclass`() = checkHierarchy("childMapped")

    @Test
    fun `derived entity cannot add another mapped version to a versioned root`() = checkHierarchy("extraMapped")

    @Test
    fun `root can declare a version`() = checkHierarchy("root")

    @Test
    fun `root can inherit a version through mapped superclasses`() = checkHierarchy("rootMapped")

    private fun checkHierarchy(placement: String) {
        for (strategy in listOf("JOINED", "SINGLE_TABLE")) {
            val compilation = createCompilation()
            compilation.sources = listOf(
                source("Versioned", "@MappedSuperclass interface Versioned { @Version val version: Int }"),
                source("VersionedBase", "@MappedSuperclass interface VersionedBase : Versioned"),
                source("ExtraVersioned", "@MappedSuperclass interface ExtraVersioned { @Version val revision: Int }"),
                source("Animal", """
                    @Entity
                    @Inheritance(strategy = InheritanceType.$strategy)
                    interface Animal ${if (placement == "rootMapped") ": VersionedBase" else ""} {
                        @Id val id: Long
                        @Discriminator val kind: String
                        ${if (placement == "root" || placement == "extraMapped") "@Version val version: Int" else ""}
                    }
                """),
                source("Dog", """
                    @Entity
                    @DiscriminatorValue("DOG")
                    interface Dog : Animal${when (placement) {
                        "childMapped" -> ", VersionedBase"
                        "extraMapped" -> ", ExtraVersioned"
                        else -> ""
                    }} {
                        ${if (placement == "child") "@Version val version: Int" else ""}
                    }
                """),
                source("Puppy", "@Entity @DiscriminatorValue(\"PUPPY\") interface Puppy : Dog")
            )
            val result = compilation.compile()
            if (placement == "root" || placement == "rootMapped") {
                assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)
                val root = ImmutableType.get(result.classLoader.loadClass("repro.Animal"))
                val child = ImmutableType.get(result.classLoader.loadClass("repro.Puppy"))
                assertNotNull(root.versionProp)
                assertSame(root.versionProp!!.toOriginal(), child.versionProp!!.toOriginal())
            } else {
                assertEquals(KotlinCompilation.ExitCode.COMPILATION_ERROR, result.exitCode, result.messages)
                assertContains(result.messages, "@Version must be declared or inherited by inheritance root type \"repro.Animal\"")
                assertContains(result.messages, "repro.Dog")
            }
        }
    }

    @Test
    fun `entity may introduce a version below an unversioned mapped superclass`() {
        val compilation = createCompilation()
        compilation.sources = listOf(
            source("Named", "@MappedSuperclass interface Named { val name: String }"),
            source("Animal", "@Entity interface Animal : Named { @Id val id: Long; @Version val version: Int }")
        )
        val result = compilation.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)
        assertNotNull(ImmutableType.get(result.classLoader.loadClass("repro.Animal")).versionProp)
    }

    private fun source(name: String, declaration: String) = SourceFile.kotlin(
        "$name.kt",
        "package repro\nimport org.babyfish.jimmer.sql.*\n${declaration.trimIndent()}"
    )
}
