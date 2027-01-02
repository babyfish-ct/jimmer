package org.babyfish.jimmer.sql.ast.query.specification

import org.babyfish.jimmer.Specification
import org.babyfish.jimmer.client.ApiIgnore
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

@ApiIgnore
interface JSpecification<E : Any, T : TableLike<E>> : Specification<E> {

    fun applyTo(args: SpecificationArgs<E, T>)

    companion object {

        @JvmStatic
        @SafeVarargs
        fun <E : Any> and(vararg specifications: JSpecification<out E, *>?): JSpecification<E, Table<E>>? =
            Specifications.compose(Specifications.Operator.AND, specifications.asList())

        @JvmStatic
        fun <E : Any> and(
            specifications: Iterable<JSpecification<out E, *>?>
        ): JSpecification<E, Table<E>>? =
            Specifications.compose(Specifications.Operator.AND, specifications)

        @JvmStatic
        @SafeVarargs
        fun <E : Any> or(vararg specifications: JSpecification<out E, *>?): JSpecification<E, Table<E>>? =
            Specifications.compose(Specifications.Operator.OR, specifications.asList())

        @JvmStatic
        fun <E : Any> or(
            specifications: Iterable<JSpecification<out E, *>?>
        ): JSpecification<E, Table<E>>? =
            Specifications.compose(Specifications.Operator.OR, specifications)

        @JvmStatic
        fun <E : Any> not(
            specification: JSpecification<out E, *>?
        ): JSpecification<E, Table<E>>? =
            Specifications.negate(specification)
    }
}
