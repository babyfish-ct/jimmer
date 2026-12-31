package org.babyfish.jimmer.sql.kt.ast.query.specification

import org.babyfish.jimmer.Specification
import org.babyfish.jimmer.client.ApiIgnore
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.and
import org.babyfish.jimmer.sql.kt.ast.expression.not
import org.babyfish.jimmer.sql.kt.ast.expression.or

@ApiIgnore
interface KSpecification<E : Any> : Specification<E> {

    fun applyTo(args: KSpecificationArgs<E>)

    companion object {
        fun <E : Any> and(vararg specifications: KSpecification<out E>?): KSpecification<E>? =
            compose(true, specifications.asList())

        fun <E : Any> and(specifications: Iterable<KSpecification<out E>?>): KSpecification<E>? =
            compose(true, specifications)

        fun <E : Any> or(vararg specifications: KSpecification<out E>?): KSpecification<E>? =
            compose(false, specifications.asList())

        fun <E : Any> or(specifications: Iterable<KSpecification<out E>?>): KSpecification<E>? =
            compose(false, specifications)

        @Suppress("UNCHECKED_CAST")
        fun <E : Any> not(specification: KSpecification<out E>?): KSpecification<E>? =
            specification?.let {
                NegatedKSpecification(it.entityType() as PlatformClass<E>, it as KSpecification<E>)
            }
    }
}

@Suppress("UNCHECKED_CAST")
private fun <E : Any> compose(
    conjunction: Boolean,
    specifications: Iterable<KSpecification<out E>?>
): KSpecification<E>? {
    val list = specifications.filterNotNull() as List<KSpecification<E>>
    if (list.isEmpty()) {
        return null
    }
    val entityType = list.first().entityType()
    for (specification in list) {
        if (specification.entityType() != entityType) {
            throw IllegalArgumentException(
                "The specifications cannot be composed because their entity types do not share " +
                    "a common inheritance hierarchy"
            )
        }
    }
    return CompositeKSpecification(entityType, conjunction, list)
}

private class CompositeKSpecification<E : Any>(
    private val entityType: PlatformClass<E>,
    private val conjunction: Boolean,
    private val specifications: List<KSpecification<E>>
) : KSpecification<E> {
    override fun entityType(): PlatformClass<E> = entityType

    override fun applyTo(args: KSpecificationArgs<E>) {
        val parts = mutableListOf<KNonNullExpression<Boolean>>()
        for (specification in specifications) {
            val child = KSpecificationArgs(args.table)
            (specification as KSpecification<E>).applyTo(child)
            parts += child.predicates
        }
        val combined: KNonNullExpression<Boolean>? =
            if (conjunction) and(*parts.toTypedArray()) else or(*parts.toTypedArray())
        args.where(combined)
    }
}

private class NegatedKSpecification<E : Any>(
    private val entityType: PlatformClass<E>,
    private val specification: KSpecification<E>
) : KSpecification<E> {
    override fun entityType(): PlatformClass<E> = entityType

    override fun applyTo(args: KSpecificationArgs<E>) {
        val child = KSpecificationArgs(args.table)
        (specification as KSpecification<E>).applyTo(child)
        if (child.predicates.isNotEmpty()) {
            args.where(not(or(*child.predicates.toTypedArray())))
        }
    }
}
