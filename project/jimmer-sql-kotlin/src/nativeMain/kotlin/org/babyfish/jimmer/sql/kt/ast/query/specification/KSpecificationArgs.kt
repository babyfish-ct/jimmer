package org.babyfish.jimmer.sql.kt.ast.query.specification

import org.babyfish.jimmer.sql.ast.query.specification.PredicateApplier
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTable

class KSpecificationArgs<E : Any> private constructor(
    val table: KNonNullTable<E>,
    val predicates: MutableList<KNonNullExpression<Boolean>>
) {
    val applier: PredicateApplier = PredicateApplier(
        predicates,
        (table as? org.babyfish.jimmer.sql.kt.impl.NativeNonNullTable<*>)?.core
    )

    constructor(table: KNonNullTable<E>) : this(table, mutableListOf())

    fun where(vararg predicates: KNonNullExpression<Boolean>?) {
        for (predicate in predicates) {
            if (predicate != null) {
                this.predicates += predicate
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun <X : Any> child(): KSpecificationArgs<X> =
        KSpecificationArgs(table as KNonNullTable<X>, predicates)
}
