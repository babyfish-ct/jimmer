package org.babyfish.jimmer.sql.runtime

import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi

private class BookStore
private class Author

private class NamingType(
    override val kotlinClass: KClass<*>
) : ImmutableType {
    private val propMap = linkedMapOf<String, ImmutableProp>()
    private var id: ImmutableProp? = null
    override val version: String = "1"
    override val superTypes: Set<ImmutableType> get() = emptySet()
    override val draftFactory: ((DraftContext?, Any?) -> DraftSpi)? = null
    override val props: Map<String, ImmutableProp> get() = propMap
    override val idProp: ImmutableProp get() = id ?: error("no id")
    override val versionProp: ImmutableProp? = null
    override val declaredProps: Map<String, ImmutableProp> get() = propMap
    override val allTypes: Set<ImmutableType> get() = setOf(this)
    override val directDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val allDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val isEntity: Boolean = true
    override val isInstantiable: Boolean = true
    override val isMappedSuperclass: Boolean = false
    override val isEmbeddable: Boolean = false
    override val immutableAnnotation: Annotation? = null

    fun add(prop: ImmutableProp, isId: Boolean = false) {
        propMap[prop.name] = prop
        if (isId) id = prop
    }
}

private class NamingProp(
    override val declaringType: ImmutableType,
    override val name: String,
    override val id: PropId,
    override val category: ImmutablePropCategory,
    private val target: ImmutableType = declaringType
) : ImmutableProp {
    override val mappedBy: ImmutableProp? = null
    override val isMiddleTableDefinition: Boolean = false
    override val targetType: ImmutableType get() = target
}

class NativeNamingStrategyTest {

    @Test
    fun testLowerAndUpperCaseNamingStrategies() {
        val book = NamingType(BookStore::class)
        val author = NamingType(Author::class)
        val firstName = NamingProp(book, "firstName", PropId.byIndex(0), ImmutablePropCategory.SCALAR)
        val owner = NamingProp(book, "owner", PropId.byIndex(1), ImmutablePropCategory.REFERENCE, author)
        book.add(firstName, isId = true)
        book.add(owner)

        val lower = DefaultDatabaseNamingStrategy.LOWER_CASE
        val upper = DefaultDatabaseNamingStrategy.UPPER_CASE

        assertEquals("book_store", lower.tableName(book))
        assertEquals("BOOK_STORE", upper.tableName(book))
        assertEquals("book_store_id_seq", lower.sequenceName(book))
        assertEquals("BOOK_STORE_ID_SEQ", upper.sequenceName(book))
        assertEquals("first_name", lower.columnName(firstName))
        assertEquals("FIRST_NAME", upper.columnName(firstName))
        assertEquals("first_name_id", lower.foreignKeyColumnName(firstName))
        assertEquals("FIRST_NAME_ID", upper.foreignKeyColumnName(firstName))
        assertEquals("book_store_author_mapping", lower.middleTableName(owner))
        assertEquals("BOOK_STORE_AUTHOR_MAPPING", upper.middleTableName(owner))
        assertEquals("book_store_id", lower.middleTableBackRefColumnName(owner))
        assertEquals("BOOK_STORE_ID", upper.middleTableBackRefColumnName(owner))
        assertEquals("author_id", lower.middleTableTargetRefColumnName(owner))
        assertEquals("AUTHOR_ID", upper.middleTableTargetRefColumnName(owner))
    }
}
