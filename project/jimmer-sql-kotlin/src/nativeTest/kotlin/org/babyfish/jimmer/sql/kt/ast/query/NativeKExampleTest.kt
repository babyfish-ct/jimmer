package org.babyfish.jimmer.sql.kt.ast.query

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.babyfish.jimmer.View
import org.babyfish.jimmer.kt.toImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.LikeMode

private class ExampleModel
private class ExampleConfigModel(val exampleName: String?, val exampleCount: Int?)

private class ExampleView(private val entity: ExampleModel) : View<ExampleModel> {
    override fun toEntity(): ExampleModel = entity
}

class NativeKExampleTest {
    @Test
    fun testInvalidExampleInputs() {
        assertFailsWith<IllegalArgumentException> { example(Any()) }
        assertFailsWith<IllegalArgumentException> { example(ExampleView(ExampleModel())) }
        assertFailsWith<IllegalArgumentException> { viewExample(ExampleView(ExampleModel())) }
    }

    @Test
    fun testDslConfiguration() {
        ImmutableType.newBuilder("1", ExampleConfigModel::class)
            .id(0, "id", Int::class)
            .add(1, "exampleName", ImmutablePropCategory.SCALAR, String::class, true)
            .add(2, "exampleCount", ImmutablePropCategory.SCALAR, Int::class, true)
            .build()
        val nameProp = ExampleConfigModel::exampleName.toImmutableProp()
        val countProp = ExampleConfigModel::exampleCount.toImmutableProp()
        val dsl = KExample.Dsl<ExampleConfigModel>()
        dsl.match(KExample.MatchMode.NOT_NULL)
        dsl.trim()
        dsl.match(ExampleConfigModel::exampleName, KExample.MatchMode.NULLABLE)
        dsl.trim(ExampleConfigModel::exampleName)
        dsl.ignoreZero(ExampleConfigModel::exampleCount)
        dsl.like(ExampleConfigModel::exampleName, LikeMode.START)
        dsl.ilike(ExampleConfigModel::exampleName, LikeMode.END)
        assertEquals(KExample.MatchMode.NOT_NULL, dsl.matchMode)
        assertTrue(dsl.trim)
        val nameData = dsl.propDataMap[nameProp]!!
        assertEquals(KExample.MatchMode.NULLABLE, nameData.matchMode)
        assertTrue(nameData.trim)
        assertTrue(nameData.insensitive)
        assertEquals(LikeMode.END, nameData.likeMode)
        assertTrue(dsl.propDataMap[countProp]!!.ignoredZero)
    }
}
