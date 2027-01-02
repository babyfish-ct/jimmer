package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Predicate

interface PredicateImplementor : Predicate, ExpressionImplementor<Boolean> {

    fun not(): Predicate =
        NotPredicate(this)

    companion object {

        @JvmField
        val EMPTY_PREDICATES: Array<Predicate> = emptyArray()
    }
}
