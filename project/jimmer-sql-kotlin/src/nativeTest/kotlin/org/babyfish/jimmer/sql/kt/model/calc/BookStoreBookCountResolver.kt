package org.babyfish.jimmer.sql.kt.model.calc

import org.babyfish.jimmer.sql.event.AssociationEvent
import org.babyfish.jimmer.sql.kt.KSqlClient
import org.babyfish.jimmer.sql.kt.KTransientResolver
import org.babyfish.jimmer.sql.kt.ast.expression.valueIn
import org.babyfish.jimmer.sql.kt.model.classic.book.Book
import org.babyfish.jimmer.sql.kt.model.classic.book.storeId
import org.babyfish.jimmer.sql.kt.model.classic.store.BookStore

class BookStoreBookCountResolver(
    private val sqlClient: KSqlClient
) : KTransientResolver<Long, Int> {

    override fun resolve(ids: Collection<Long>): Map<Long, Int> =
        sqlClient.createQuery(Book::class) {
            where(table.storeId valueIn ids)
            select(table.storeId)
        }.execute(KTransientResolver.currentConnection)
            .mapNotNull { it }
            .groupingBy { it }
            .eachCount()

    override fun getDefaultValue(): Int? = 0

    override fun getAffectedSourceIds(e: AssociationEvent): Collection<*>? =
        if (e.immutableProp.declaringType.kotlinClass == BookStore::class &&
            e.immutableProp.name == "books"
        ) {
            listOf(e.sourceId)
        } else {
            null
        }
}
