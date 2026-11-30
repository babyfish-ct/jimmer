package org.babyfish.jimmer.ksp.dto

import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.kspProcessorOptions
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCompilerApi::class)
class PolymorphicDtoMutabilityTest : AbstractTest() {

    @Test
    fun `mutable polymorphic properties can be assigned through the root type`() {
        checkMutability(true)
    }

    @Test
    fun `immutable polymorphic properties have no setters`() {
        checkMutability(false)
    }

    private fun checkMutability(mutable: Boolean) {
        val compilation = createCompilation().apply {
            kspProcessorOptions = mutableMapOf("jimmer.dto.mutable" to mutable.toString())
            sources = listOf(
                SourceFile.kotlin("Client.kt", """
                    package org.example

                    import org.babyfish.jimmer.sql.*

                    @Entity
                    @Inheritance(strategy = InheritanceType.SINGLE_TABLE)
                    interface Client {
                        @Id
                        val id: Long
                        @Discriminator
                        val type: String
                        val name: String
                    }
                """.trimIndent()),
                SourceFile.kotlin("Organization.kt", """
                    package org.example

                    import org.babyfish.jimmer.sql.*

                    @Entity
                    @DiscriminatorValue("ORG")
                    interface Organization : Client {
                        val taxCode: String
                    }
                """.trimIndent()),
                SourceFile.kotlin("Checks.kt", """
                    package org.example

                    import org.example.dto.*
                    import kotlin.test.*

                    fun checkMutability() {
                        val views: List<ClientView> = listOf(
                            ClientView.Default(id = 1L, label = "default"),
                            ClientView.Organization(id = 2L, label = "organization", taxCode = "T")
                        )
                        val inputs: List<ClientInput> = listOf(
                            ClientInput.Default(id = 1L),
                            ClientInput.Organization(id = 2L, taxCode = "T")
                        )
                        ${if (mutable) """
                            for (view in views) {
                                view.id = 3L
                                view.label = "changed"
                                view.note = "custom"
                                assertEquals(3L, view.toEntity().id)
                                assertEquals("changed", view.toEntity().name)
                                assertEquals("custom", view.note)
                                view.label = null
                                assertNull(view.label)
                            }
                            for (input in inputs) {
                                assertFalse(org.babyfish.jimmer.ImmutableObjects.isLoaded(input.toEntity(), "name"))
                                input.name = "changed"
                                assertEquals("changed", input.toEntity().name)
                            }
                        """.trimIndent() else """
                            for (type in listOf(ClientView::class.java, ClientInput::class.java) +
                                views.map { it.javaClass } + inputs.map { it.javaClass }) {
                                assertTrue(type.methods.none { it.name.startsWith("set") })
                            }
                            assertEquals(listOf("default", "organization"), views.map { it.label })
                        """.trimIndent()}
                    }
                """.trimIndent())
            )
        }
        compilation.workingDir.resolve("src/main/dto").mkdirs()
        compilation.workingDir.resolve("src/main/dto/Client.dto").writeText("""
            export org.example.Client

            ClientView {
                id
                name? as label
                note: String?
                #types {
                    Organization {
                        taxCode
                    }
                }
            }

            dynamic input ClientInput {
                id
                name?
                #types {
                    Organization {
                        taxCode
                    }
                }
            }
        """.trimIndent())
        val result = compilation.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)
        result.classLoader.loadClass("org.example.ChecksKt").getMethod("checkMutability").invoke(null)
    }
}
