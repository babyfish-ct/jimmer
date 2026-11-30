package org.babyfish.jimmer.ksp.dto

import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.kspProcessorOptions
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCompilerApi::class)
class NestedPolymorphicDtoTest : AbstractTest() {

    @Test
    fun `mutable nested branches override their immediate polymorphic interface`() {
        checkNestedBranches(true)
    }

    @Test
    fun `immutable nested branches override their immediate polymorphic interface`() {
        checkNestedBranches(false)
    }

    private fun checkNestedBranches(mutable: Boolean) {
        val compilation = createCompilation().apply {
            kspProcessorOptions = mutableMapOf("jimmer.dto.mutable" to mutable.toString())
            sources = listOf(
                SourceFile.kotlin("AssetCase.kt", """
                    package org.example
                    import org.babyfish.jimmer.sql.*

                    @Entity
                    interface AssetCase {
                        @Id
                        val id: Long
                        val title: String
                        @ManyToMany
                        val assets: List<Asset>
                    }
                """.trimIndent()),
                SourceFile.kotlin("Asset.kt", """
                    package org.example
                    import org.babyfish.jimmer.sql.*

                    @Entity
                    @Inheritance(strategy = InheritanceType.SINGLE_TABLE)
                    interface Asset {
                        @Id
                        val id: Long
                        @Discriminator
                        val assetType: String
                        val guid: String
                    }
                """.trimIndent()),
                SourceFile.kotlin("Vehicle.kt", """
                    package org.example
                    import org.babyfish.jimmer.sql.*

                    @Entity
                    @DiscriminatorValue("VEHICLE")
                    interface Vehicle : Asset {
                        val vin: String
                    }
                """.trimIndent()),
                SourceFile.kotlin("Checks.kt", """
                    package org.example
                    import org.example.dto.*
                    import kotlin.test.*

                    fun checkNestedBranches() {
                        ${listOf("AssetCaseView", "ExhaustiveAssetCaseView").joinToString("\n") { dto -> """
                            run {
                                val asset: $dto.TargetOf_assets = $dto.TargetOf_assets.Vehicle(
                                    id = 2L, guid = "asset", type = "VEHICLE", vin = "VIN",
                                    folderId = "folder", docs = listOf("doc")
                                )
                                ${if (mutable) """
                                    asset.id = 3L
                                    asset.guid = "changed"
                                    asset.folderId = "changed folder"
                                    asset.docs = null
                                    assertEquals(3L, asset.id)
                                    assertEquals("changed folder", asset.folderId)
                                    assertNull(asset.docs)
                                """.trimIndent() else ""}
                                val view = $dto(caseId = 1L, vin = "case title", assets = listOf(asset))
                                val entity = view.toEntity {
                                    // Populate the read-only discriminator as a database load would.
                                    org.babyfish.jimmer.DraftObjects.set(assets()[0], "assetType", "VEHICLE")
                                }
                                assertEquals("case title", entity.title)
                                assertEquals(asset.id, entity.assets.single().id)
                                assertEquals(asset.guid, entity.assets.single().guid)
                                assertEquals("VIN", assertIs<Vehicle>(entity.assets.single()).vin)
                                val restored = $dto(entity).assets.single()
                                assertIs<$dto.TargetOf_assets.Vehicle>(restored)
                                assertEquals("VIN", restored.vin)
                                assertEquals(asset.guid, restored.guid)
                            }
                        """.trimIndent()}}
                        val fallback: AssetCaseView.TargetOf_assets = AssetCaseView.TargetOf_assets.Default(
                            id = 4L, guid = "default", type = "OTHER"
                        )
                        assertEquals(4L, fallback.toEntity().id)
                    }
                """.trimIndent())
            )
        }
        compilation.workingDir.resolve("src/main/dto").mkdirs()
        compilation.workingDir.resolve("src/main/dto/AssetCase.dto").writeText("""
            export org.example.AssetCase

            ${listOf("AssetCaseView", "ExhaustiveAssetCaseView").joinToString("\n") { dto -> """
                $dto {
                    id as caseId
                    title as vin
                    assets {
                        id
                        guid
                        assetType as type
                        folderId: String?
                        docs: List<String>?
                        #types {
                            ${if (dto.startsWith("Exhaustive")) "#exhaustive" else ""}
                            Vehicle {
                                vin
                            }
                        }
                    }
                }
            """.trimIndent()}}
        """.trimIndent())
        val result = compilation.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)
        result.classLoader.loadClass("org.example.ChecksKt").getMethod("checkNestedBranches").invoke(null)
    }
}
