package org.babyfish.jimmer.ksp.dto

import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCompilerApi::class)
class PolymorphicFoldTest : AbstractTest() {

    @Test
    fun `polymorphic folds compile and preserve entity subtypes`() {
        val compilation = createCompilation().apply {
            sources = listOf(
                SourceFile.kotlin("Animal.kt", """
                    package example
                    import org.babyfish.jimmer.sql.*
                    @Entity @Inheritance(strategy = InheritanceType.JOINED)
                    interface Animal {
                        @Id val id: Long
                        @Discriminator val kind: String
                        val name: String
                    }
                """.trimIndent()),
                SourceFile.kotlin("Dog.kt", """
                    package example
                    import org.babyfish.jimmer.sql.*
                    @Entity @DiscriminatorValue("DOG")
                    interface Dog : Animal { val bark: String }
                """.trimIndent()),
                SourceFile.kotlin("Cat.kt", """
                    package example
                    import org.babyfish.jimmer.sql.*
                    @Entity @DiscriminatorValue("CAT")
                    interface Cat : Animal { val meow: String }
                """.trimIndent()),
                SourceFile.kotlin("Checks.kt", """
                    package example
                    import example.dto.*
                    import org.babyfish.jimmer.kt.new
                    import kotlin.test.*

                    fun check() {
                        val dog = new(Dog::class).by { id = 1L; name = "Dog"; bark = "Woof" }
                        val view = AnimalFoldView(dog)
                        assertIs<AnimalFoldView.TargetOf_details.Dog>(view.details)
                        val restored = assertIs<Dog>(view.toEntity())
                        assertEquals("Woof", restored.bark)
                        assertEquals("Dog", restored.name)
                        assertEquals(1L, restored.id)
                        assertEquals("Updated", view.toEntity { name = "Updated" }.name)
                        assertEquals("Woof", assertIs<Dog>(AnimalFoldInput(dog).toEntity()).bark)
                        val nested = AnimalNestedFoldView(dog)
                        assertEquals("Woof", assertIs<Dog>(nested.toEntity()).bark)
                        val cat = new(Cat::class).by { id = 2L; name = "Cat"; meow = "Meow" }
                        assertEquals("Meow", assertIs<Cat>(AnimalFoldView(cat).toEntity()).meow)
                        val fallback = AnimalDefaultFoldInput(new(Cat::class).by {
                            id = 3L; name = "Fallback"
                            org.babyfish.jimmer.DraftObjects.set(this, "kind", "CAT")
                        })
                        assertIs<AnimalDefaultFoldInput.TargetOf_details.Default>(fallback.details)
                        assertEquals("Fallback", assertIs<Cat>(fallback.toEntity()).name)
                        val fields = AnimalFoldView.METADATA.fetcher.toString()
                        assertTrue(fields.contains("bark"), fields)
                        assertTrue(fields.contains("meow"), fields)
                    }
                """.trimIndent())
            )
        }
        compilation.workingDir.resolve("src/main/dto").mkdirs()
        compilation.workingDir.resolve("src/main/dto/Animal.dto").writeText("""
            export example.Animal
            AnimalFoldView {
                id
                name
                fold(details) { #types { #exhaustive Dog { bark } Cat { meow } } }
            }
            input AnimalFoldInput {
                id
                name
                fold(details) { #types { #exhaustive Dog { bark } Cat { meow } } }
            }
            AnimalNestedFoldView {
                id
                fold(summary) {
                    name
                    fold(details)? { #types { #exhaustive Dog { bark } Cat { meow } } }
                }
            }
            input AnimalDefaultFoldInput {
                id
                name
                fold(details) { kind #types { Dog { bark } default {} } }
            }
        """.trimIndent())
        val result = compilation.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)
        result.classLoader.loadClass("example.ChecksKt").getMethod("check").invoke(null)
    }
}
