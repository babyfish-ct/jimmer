package org.babyfish.jimmer.sql.kt.common.model.enumeration

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.kt.common.model.enumeration.dto.AnotherWriterView
import org.babyfish.jimmer.sql.kt.common.model.enumeration.dto.ApproverView
import org.babyfish.jimmer.sql.kt.common.model.enumeration.dto.ArticleInput
import org.babyfish.jimmer.sql.kt.common.model.enumeration.dto.ArticleNullableIdInput
import org.babyfish.jimmer.sql.kt.common.model.enumeration.dto.ArticleNullableInput
import org.babyfish.jimmer.sql.kt.common.model.enumeration.dto.ArticleView
import org.babyfish.jimmer.sql.kt.common.model.enumeration.dto.DynamicApproverInput
import org.babyfish.jimmer.sql.kt.common.model.enumeration.dto.WriterView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun writer(
    id: Long = 1L,
    name: String = "Writer",
    gender: Gender = Gender.MALE
): Writer = new(Writer::class).by {
    this.id = id
    this.name = name
    this.gender = gender
}

private fun approver(
    id: Long = 2L,
    name: String = "Approver",
    gender: Gender? = Gender.FEMALE
): Approver = new(Approver::class).by {
    this.id = id
    this.name = name
    this.gender = gender
}

private fun article(
    id: Long = 3L,
    name: String = "Article",
    writer: Writer = writer(),
    approver: Approver = approver()
): Article = new(Article::class).by {
    this.id = id
    this.name = name
    this.writer = writer
    this.approver = approver
}

class CommonEnumerationModelTest {

    @Test
    fun testEnumerationMetadata() {
        val writerType = (writer() as ImmutableSpi).__type()
        val approverType = (approver() as ImmutableSpi).__type()
        val articleType = (article() as ImmutableSpi).__type()
        assertEquals(setOf("id", "name", "gender"), writerType.props.keys)
        assertEquals(setOf("id", "name", "gender"), approverType.props.keys)
        assertEquals(setOf("id", "name", "writer", "approver"), articleType.props.keys)
        assertEquals(ImmutablePropCategory.SCALAR, writerType.getProp("gender").category)
        assertEquals(ImmutablePropCategory.REFERENCE, articleType.getProp("writer").category)
        assertEquals(ImmutablePropCategory.REFERENCE, articleType.getProp("approver").category)
        assertEquals("name", WriterProps.NAME.unwrap().name)
        assertEquals("gender", WriterProps.GENDER.unwrap().name)
        assertEquals("approver", ArticleProps.APPROVER.unwrap().name)
        assertEquals(listOf("MALE", "FEMALE"), Gender.entries.map { it.name })
    }

    @Test
    fun testWriterEntityAndDto() {
        val entity = writer(gender = Gender.FEMALE)
        assertEquals("Writer", entity.name)
        assertEquals(Gender.FEMALE, entity.gender)

        val view = WriterView(entity)
        assertEquals(1L, view.id)
        assertEquals("Writer", view.name)
        assertEquals(200, view.sex)
        val fromValues = WriterView(2L, "W2", 100)
        assertEquals(100, fromValues.sex)
        val copy = fromValues.copy(name = "copy")
        assertEquals("copy", copy.name)
        assertEquals("W2", fromValues.name)
        assertEquals(fromValues, WriterView(2L, "W2", 100))
        assertEquals(fromValues.hashCode(), WriterView(2L, "W2", 100).hashCode())
        assertTrue(fromValues.toString().contains("WriterView("))
        val converted = fromValues.toEntity()
        assertEquals(2L, converted.id)
        assertEquals("W2", converted.name)
        assertEquals(Gender.MALE, converted.gender)
        assertNotNull(WriterView.METADATA)

        val another = AnotherWriterView(entity)
        assertEquals(20, another.sex)
        val nullableSex = AnotherWriterView(3L, "W3", null)
        assertNull(nullableSex.sex)
        assertEquals(null, nullableSex.sex)
    }

    @Test
    fun testApproverEntityAndDto() {
        val female = approver(gender = Gender.FEMALE)
        val view = ApproverView(female)
        assertEquals(200, view.sex)
        assertEquals("Approver", view.name)
        val nullGender = approver(gender = null)
        assertNull(ApproverView(nullGender).sex)
        val input = DynamicApproverInput(female.id, female.name, sex = 200)
        assertEquals(200, input.sex)
        assertTrue(input.isSexLoaded)
        assertFalse(DynamicApproverInput(1L, "n").isSexLoaded)
        assertEquals(Gender.FEMALE, input.toEntity().gender)
        val dynamicCopy = input.copy(name = "copy")
        assertEquals("copy", dynamicCopy.name)
        assertEquals(female.name, input.name)
        assertNotNull(DynamicApproverInput.METADATA)
        assertNotNull(ApproverView.METADATA)
    }

    @Test
    fun testArticleEntityAndViewDto() {
        val article = article()
        assertEquals("Article", article.name)
        assertEquals("Writer", article.writer.name)
        assertEquals("Approver", article.approver.name)

        val view = ArticleView(article)
        assertEquals(3L, view.id)
        assertEquals("Writer", view.writer.name)
        assertEquals(Gender.MALE, view.writer.gender)
        assertEquals("Approver", view.approver.name)
        assertEquals(Gender.FEMALE, view.approver.gender)
        val copy = view.copy(name = "copy")
        assertEquals("copy", copy.name)
        assertEquals("Article", view.name)
        assertTrue(view.toString().contains("ArticleView("))
        assertNotNull(ArticleView.METADATA)
    }

    @Test
    fun testArticleInputDto() {
        val input = ArticleInput(
            id = 3L,
            name = "Article",
            writerId = 1L,
            writerName = "Writer",
            writerGender = "Male",
            approverId = 2L,
            approverName = "Approver",
            approverGender = "Female"
        )
        assertEquals(3L, input.id)
        assertEquals("Writer", input.writerName)
        val entity = input.toEntity()
        assertEquals(3L, entity.id)
        assertEquals("Article", entity.name)
        assertEquals(1L, entity.writer.id)
        assertEquals("Writer", entity.writer.name)
        assertEquals(Gender.MALE, entity.writer.gender)
        assertEquals(2L, entity.approver.id)
        assertEquals("Approver", entity.approver.name)
        assertEquals(Gender.FEMALE, entity.approver.gender)
        val copy = input.copy(name = "copy")
        assertEquals("copy", copy.name)
        assertEquals("Article", input.name)
        assertNotNull(ArticleInput.METADATA)
    }

    @Test
    fun testArticleNullableInputDtos() {
        val nullable = ArticleNullableInput(
            id = 3L,
            name = "Article",
            writer = ArticleNullableInput.TargetOf_writer(1L, "Writer", Gender.MALE)
        )
        assertEquals(1L, nullable.writer?.id)
        assertEquals("Writer", nullable.writer?.name)
        val entity = nullable.toEntity()
        assertEquals(3L, entity.id)
        assertEquals(1L, entity.writer.id)
        assertEquals("Writer", entity.writer.name)
        val nullableCopy = nullable.copy(name = "copy")
        assertEquals("copy", nullableCopy.name)
        assertEquals("Article", nullable.name)
        assertNotNull(ArticleNullableInput.METADATA)

        val nullableId = ArticleNullableIdInput(id = 3L, name = "Article", writerId = 1L)
        assertEquals(1L, nullableId.writerId)
        val idEntity = nullableId.toEntity()
        assertEquals(1L, idEntity.writer.id)
        assertEquals(3L, nullableId.copy(name = "x").id)
        assertNotNull(ArticleNullableIdInput.METADATA)
    }
}
