package org.babyfish.jimmer.ksp.dto

import com.tschuchort.compiletesting.*
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import kotlin.test.*

class DtoGeneratorTest : AbstractTest() {
    @Test
    @OptIn(ExperimentalCompilerApi::class)
    fun `dto file generates a view class`() {
        val compilation = prepare(
            """
                package org.example
                
                import org.babyfish.jimmer.sql.*
                import java.math.BigDecimal
                import javax.validation.constraints.NotEmpty
                import javax.validation.constraints.Positive
                import javax.validation.constraints.PositiveOrZero
                
                @Entity
                @KeyUniqueConstraint
                interface Book {
                    /**
                     * The id property
                     */
                    @Id
                    @GeneratedValue(strategy = GenerationType.IDENTITY)
                    val id: Long
                
                    /**
                     * The name property, 100% immutable
                     */
                    @Key
                    val name: @NotEmpty(message = "The book name cannot be empty") String
                
                    /**
                     * The edition property, 100% immutable
                     */
                    @Key
                    val edition: @PositiveOrZero Int
                
                    /**
                     * The price property, 100% immutable
                     */
                    val price: @Positive BigDecimal
                }
            """.trimIndent(),
            """
                export org.example.Book
                
                BookView {
                    id
                    name
                    edition
                    price
                }
            """.trimIndent(),
        )

        val result = compilation.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode)

        val bookViewFile = compilation.kspSourcesDir.resolve("kotlin/org/example/dto/BookView.kt")
        assertTrue(bookViewFile.exists())
        val bookViewText = bookViewFile.readText()
        assertContains(bookViewText, "public open class BookView")
        assertContains(bookViewText, "val name: String")
    }

    @Test
    @OptIn(ExperimentalCompilerApi::class)
    fun `jackson annotation without applicable target is not forced onto getter`() {
        val compilation = prepare(
            """
                package org.example
                
                import org.babyfish.jimmer.sql.*
                import javax.validation.constraints.NotEmpty
                
                @Entity
                @KeyUniqueConstraint
                interface Book {
                    /**
                     * The id property
                     */
                    @Id
                    @GeneratedValue(strategy = GenerationType.IDENTITY)
                    val id: Long
                
                    /**
                     * The name property, 100% immutable
                     */
                    @Key
                    val name: @NotEmpty(message = "The book name cannot be empty") String
                }
            """.trimIndent(),
            """
                export org.example.Book
                
                import com.fasterxml.jackson.annotation.JsonAutoDetect
                import com.fasterxml.jackson.annotation.JsonIgnore
                
                BookView {
                    @JsonIgnore
                    id
                    
                    @JsonAutoDetect
                    name
                }
            """.trimIndent(),
        )

        val result = compilation.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode)

        val bookViewFile = compilation.kspSourcesDir.resolve("kotlin/org/example/dto/BookView.kt")
        assertTrue(bookViewFile.exists())

        val bookView = bookViewFile.readText()
        assertContains(bookView, "public open class BookView")
        assertContains(bookView, "@get:JsonIgnore")
        assertFalse("JsonAutoDetect" in bookView)
    }

    @Test
    fun `immutable dto properties are not shadowed by parameters or local variables`() {
        checkShadowing(false)
    }

    @Test
    fun `mutable dto properties are not shadowed by parameters or local variables`() {
        checkShadowing(true)
    }

    @OptIn(ExperimentalCompilerApi::class)
    private fun checkShadowing(mutable: Boolean) {
        val compilation = prepare(
            """
                package org.example

                import org.babyfish.jimmer.sql.*

                @Entity
                interface Book {
                    @Id
                    val id: Long
                    val name: String
                }
            """.trimIndent(),
            """
                export org.example.Book

                ShadowingView {
                    name?
                    _hash: String?
                    other: String?
                    _other: Array<String>?
                }

                ShadowingConversionView {
                    name as _draft
                }

                dynamic input ShadowingValidationInput {
                    name?
                }

                dynamic input ShadowingDynamicInput {
                    name? as _draft
                }

                fuzzy input ShadowingInput {
                    name? as builder
                    dynamic id?
                    separator: String?
                    _input: String?
                }
            """.trimIndent()
        )
        compilation.kspProcessorOptions = mutableMapOf(
            "jimmer.dto.hibernateValidatorEnhancement" to "true",
            "jimmer.dto.mutable" to mutable.toString()
        )
        compilation.sources += SourceFile.kotlin(
            "Checks.kt",
            """
                package org.example

                import org.example.dto.*
                import kotlin.test.*

                fun checkShadowing() {
                    val view = ShadowingView("book", "hash value", "other value", arrayOf("one", "two"))
                    val validation = ShadowingValidationInput("book")
                    assertEquals("book", validation.`${'$'}${'$'}_hibernateValidator_getFieldValue`("name"))
                    assertEquals("book", validation.`${'$'}${'$'}_hibernateValidator_getGetterValue`("getName"))
                    val empty = validation.copy(name = null)
                    assertNull(empty.`${'$'}${'$'}_hibernateValidator_getFieldValue`("name"))
                    assertNull(empty.`${'$'}${'$'}_hibernateValidator_getGetterValue`("getName"))
                    assertFailsWith<IllegalArgumentException> {
                        validation.`${'$'}${'$'}_hibernateValidator_getFieldValue`("missing")
                    }
                    assertFailsWith<IllegalArgumentException> {
                        validation.`${'$'}${'$'}_hibernateValidator_getGetterValue`("missing")
                    }
                    assertEquals(view, view.copy(_other = arrayOf("one", "two")))
                    assertNotEquals(view, view.copy(other = "different"))
                    assertNotEquals(view, view.copy(_other = arrayOf("different")))
                    var hash = "book".hashCode()
                    hash = hash * 31 + "hash value".hashCode()
                    hash = hash * 31 + "other value".hashCode()
                    hash = hash * 31 + arrayOf("one", "two").contentHashCode()
                    assertEquals(hash, view.hashCode())

                    assertEquals("book", ShadowingConversionView("book").toEntity().name)
                    val dynamic = ShadowingDynamicInput("book")
                    assertEquals("book", dynamic.toEntity().name)
                    assertEquals(dynamic, dynamic.copy())
                    assertNotEquals(dynamic, dynamic.copy(is_draftLoaded = false))
                    ${if (mutable) "dynamic._draft = \"changed\"; assertEquals(\"changed\", dynamic.toEntity().name)" else ""}

                    assertEquals("ShadowingInput(separator=null, _input=null)", ShadowingInput.Builder().build().toString())
                    val input = ShadowingInput.Builder()
                        .builder("book")
                        .separator("separator value")
                        ._input("input value")
                        .build()
                    assertEquals("book", input.builder)
                    assertEquals("separator value", input.separator)
                    assertEquals("input value", input._input)
                    assertEquals("ShadowingInput(builder=book, separator=separator value, _input=input value)", input.toString())
                }
            """.trimIndent()
        )
        val result = compilation.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)
        result.classLoader.loadClass("org.example.ChecksKt").getMethod("checkShadowing").invoke(null)
    }

    @OptIn(ExperimentalCompilerApi::class)
    private fun prepare(entity: String, dto: String): KotlinCompilation {
        val compilation = createCompilation().apply {
            sources = listOf(SourceFile.kotlin("Entity.kt", entity))
        }
        compilation.workingDir.resolve("src/main/dto").mkdirs()
        compilation.workingDir.resolve("src/main/dto/Entity.dto").writeText(dto)
        return compilation
    }

    @Test
    @OptIn(ExperimentalCompilerApi::class)
    fun `type argument annotations are preserved in generated dtos`() {
        checkTypeArgumentAnnotations(mutable = false)
        checkTypeArgumentAnnotations(mutable = true)
    }

    @OptIn(ExperimentalCompilerApi::class)
    private fun checkTypeArgumentAnnotations(mutable: Boolean) {
        val compilation = prepare(
            """
                package org.example

                import jakarta.validation.constraints.NotBlank
                import jakarta.validation.constraints.NotEmpty
                import jakarta.validation.constraints.Positive
                import org.babyfish.jimmer.Scalar
                import org.babyfish.jimmer.sql.*

                @Target(AnnotationTarget.TYPE)
                @Retention(AnnotationRetention.RUNTIME)
                annotation class TypeOnlyMarker(val tag: String = "default")

                @Entity
                interface Book : GenericBase<@NotBlank(message = "genericItem不能为空") String> {
                    @Id
                    val id: Long

                    val title: @NotEmpty(message = "title不能为空") @TypeOnlyMarker("title") String

                    @get:NotEmpty(message = "列表不能为空")
                    val authorNames: List<@NotBlank(message = "authorName不能为空") String>

                    @Scalar
                    val tags: List<@NotBlank(message = "tag不能为空") String>

                    @Serialized
                    val metrics: Map<@NotBlank(message = "key不能为空") String, @Positive(message = "val必须为正") Int>

                    @Serialized
                    val matrix: List<List<@NotBlank(message = "cell不能为空") String?>?>?

                    @Scalar
                    val labelArray: Array<@TypeOnlyMarker("arr") String>

                    val nullableItems: List<@javax.validation.constraints.NotBlank(message = "item不能为空") String>?

                    @ManyToOne
                    val publisher: Publisher?
                }
            """.trimIndent(),
            """
                export org.example.Book
                -> package org.example.dto

                input AddBookParam {
                    title
                    authorNames
                    tags
                    metrics
                    matrix
                    labelArray
                    nullableItems
                    genericItems
                    flat(publisher) {
                        badges
                    }
                }

                BookView {
                    id
                    title
                    authorNames
                    tags
                    metrics
                    matrix
                    labelArray
                    nullableItems
                    genericItems
                }

                dynamic input DynamicBookParam {
                    authorNames?
                    tags
                    metrics
                }

                fuzzy input FuzzyBookParam {
                    authorNames
                    tags
                    metrics
                }

                specification BookSpec {
                    tags
                    valueIn(title) as titles
                }
            """.trimIndent()
        )
        compilation.sources += SourceFile.kotlin(
            "GenericBase.kt",
            """
                package org.example

                import org.babyfish.jimmer.Scalar
                import org.babyfish.jimmer.sql.MappedSuperclass

                @MappedSuperclass
                interface GenericBase<T> {
                    @Scalar
                    val genericItems: List<T>
                }
            """.trimIndent()
        )
        compilation.sources += SourceFile.kotlin(
            "Publisher.kt",
            """
                package org.example

                import jakarta.validation.constraints.NotBlank
                import org.babyfish.jimmer.sql.Entity
                import org.babyfish.jimmer.sql.Id

                @Entity
                interface Publisher {
                    @Id
                    val id: Long

                    val badges: List<@NotBlank(message = "badge不能为空") String>
                }
            """.trimIndent()
        )
        compilation.kspProcessorOptions = mutableMapOf(
            "jimmer.dto.mutable" to mutable.toString(),
            "jimmer.dto.hibernateValidatorEnhancement" to "true"
        )
        compilation.kotlincArguments = listOf("-Xemit-jvm-type-annotations")
        compilation.sources += SourceFile.kotlin(
            "Checks.kt",
            """
                package org.example

                import jakarta.validation.Validation
                import jakarta.validation.constraints.NotBlank
                import org.example.dto.*
                import org.hibernate.validator.HibernateValidator
                import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator
                import kotlin.test.*

                fun checkTypeAnnotations() {
                    val elemAnnotation = AddBookParam::authorNames
                        .returnType
                        .arguments
                        .single()
                        .type
                        ?.annotations
                        ?.filterIsInstance<NotBlank>()
                        ?.singleOrNull()
                    assertNotNull(elemAnnotation)
                    assertEquals("authorName不能为空", elemAnnotation.message)

                    val validator = Validation
                        .byProvider(HibernateValidator::class.java)
                        .configure()
                        .messageInterpolator(ParameterMessageInterpolator())
                        .buildValidatorFactory()
                        .validator

                    val invalidParam = AddBookParam(
                        title = "Valid Title",
                        authorNames = listOf("   "),
                        tags = listOf(""),
                        metrics = mapOf("" to -1),
                        matrix = listOf(listOf("ok")),
                        labelArray = arrayOf("a"),
                        nullableItems = listOf("ok"),
                        genericItems = listOf(" "),
                        badges = listOf("")
                    )
                    val messages = validator.validate(invalidParam).map { it.message }.toSet()
                    assertTrue("authorName不能为空" in messages, "Actual messages: ${'$'}messages")
                    assertTrue("tag不能为空" in messages, "Actual messages: ${'$'}messages")
                    assertTrue("key不能为空" in messages, "Actual messages: ${'$'}messages")
                    assertTrue("val必须为正" in messages, "Actual messages: ${'$'}messages")
                    assertTrue("genericItem不能为空" in messages, "Actual messages: ${'$'}messages")
                    assertTrue("badge不能为空" in messages, "Actual messages: ${'$'}messages")

                    val validParam = AddBookParam(
                        title = "Valid Title",
                        authorNames = listOf("Alice"),
                        tags = listOf("kotlin"),
                        metrics = mapOf("pages" to 100),
                        matrix = listOf(listOf("cell")),
                        labelArray = arrayOf("ok"),
                        nullableItems = listOf("item"),
                        genericItems = listOf("ok"),
                        badges = listOf("top")
                    )
                    assertTrue(validator.validate(validParam).isEmpty())

                    val invalidDynamic = DynamicBookParam(
                        authorNames = listOf("  "),
                        tags = listOf("ok"),
                        metrics = mapOf("k" to 1)
                    )
                    val dynamicMessages = validator.validate(invalidDynamic).map { it.message }.toSet()
                    assertTrue("authorName不能为空" in dynamicMessages, "Actual dynamic messages: ${'$'}dynamicMessages")
                }
            """.trimIndent()
        )
        val result = compilation.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)

        val addBookParam = compilation.kspSourcesDir
            .resolve("kotlin/org/example/dto/AddBookParam.kt")
            .readText()
        val bookView = compilation.kspSourcesDir
            .resolve("kotlin/org/example/dto/BookView.kt")
            .readText()
        val dynamicBookParam = compilation.kspSourcesDir
            .resolve("kotlin/org/example/dto/DynamicBookParam.kt")
            .readText()
        val fuzzyBookParam = compilation.kspSourcesDir
            .resolve("kotlin/org/example/dto/FuzzyBookParam.kt")
            .readText()
        val bookSpec = compilation.kspSourcesDir
            .resolve("kotlin/org/example/dto/BookSpec.kt")
            .readText()

        assertContains(addBookParam, """@JakartaValidationConstraintsNotBlank(message = "authorName不能为空"""")
        assertContains(addBookParam, """@JakartaValidationConstraintsNotBlank(message = "tag不能为空"""")
        assertContains(addBookParam, """@JakartaValidationConstraintsNotBlank(message = "key不能为空"""")
        assertContains(addBookParam, """@Positive(message = "val必须为正"""")
        assertContains(addBookParam, """@JakartaValidationConstraintsNotBlank(message = "cell不能为空"""")
        assertContains(addBookParam, """@JavaxValidationConstraintsNotBlank(message = "item不能为空"""")
        assertContains(addBookParam, """@JakartaValidationConstraintsNotBlank(message = "genericItem不能为空"""")
        assertContains(addBookParam, """@JakartaValidationConstraintsNotBlank(message = "badge不能为空"""")
        assertContains(addBookParam, """@TypeOnlyMarker(tag = "title") String""")
        assertContains(addBookParam, """@TypeOnlyMarker(tag = "arr") String""")
        assertFalse("val title:\n            @NotEmpty" in addBookParam)
        assertFalse("val title: @NotEmpty" in addBookParam)
        assertContains(addBookParam, "base.authorNames,")
        assertContains(bookView, """@JakartaValidationConstraintsNotBlank(message = "authorName不能为空"""")
        assertContains(dynamicBookParam, """@NotBlank(message = "authorName不能为空"""")
        assertContains(dynamicBookParam, ".get<List<String>?>(base)")
        assertContains(fuzzyBookParam, """@NotBlank(message = "authorName不能为空"""")
        assertContains(bookSpec, """@NotBlank(message = "tag不能为空"""")
        assertContains(bookSpec, """Collection<@TypeOnlyMarker(tag = "title") String>""")

        result.classLoader.loadClass("org.example.ChecksKt").getMethod("checkTypeAnnotations").invoke(null)
    }
}
