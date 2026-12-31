package org.babyfish.jimmer.sql.ast.query.specification

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.table.Table
import java.util.ArrayDeque
import java.util.ArrayList
import java.util.LinkedHashSet

class Specifications private constructor() {

    enum class Operator {
        AND,
        OR
    }

    private interface Wrapper

    companion object {

        @JvmStatic
        fun <E : Any> negate(specification: JSpecification<out E, *>?): JSpecification<E, Table<E>>? {
            if (specification == null) {
                return null
            }
            return NotSpecification(
                castEntityType(specification.entityType()),
                specification
            )
        }

        @JvmStatic
        fun <E : Any> compose(
            operator: Operator,
            specifications: Iterable<JSpecification<out E, *>?>
        ): JSpecification<E, Table<E>>? {
            val implementors = ArrayList<JSpecification<*, *>>()
            var entityType: Class<*>? = null
            for (specification in specifications) {
                if (specification == null) {
                    continue
                }
                implementors.add(specification)
                entityType = if (entityType == null) {
                    specification.entityType()
                } else {
                    commonEntityType(entityType, specification.entityType())
                }
                if (entityType == null) {
                    throw IllegalArgumentException(
                        "The specifications cannot be composed because their entity types do not share " +
                            "a common inheritance hierarchy"
                    )
                }
            }
            if (implementors.isEmpty()) {
                return null
            }
            return CompositeSpecification(
                castEntityType(entityType!!),
                operator,
                implementors
            )
        }

        @JvmStatic
        fun apply(applier: PredicateApplier, specification: JSpecification<*, *>) {
            if (specification is Wrapper) {
                applier.applyBody(specification)
            } else {
                applier.applyWithTypeContext(specification)
            }
        }

        @Suppress("UNCHECKED_CAST")
        private fun <E> castEntityType(type: Class<*>): Class<E> =
            type as Class<E>

        private fun commonEntityType(a: Class<*>, b: Class<*>): Class<*>? {
            if (isCommonEntityType(a, b)) {
                return a
            }
            if (isCommonEntityType(b, a)) {
                return b
            }
            for (type in allSuperTypes(a)) {
                if (type != Any::class.java && isCommonEntityType(type, b)) {
                    return type
                }
            }
            return null
        }

        private fun isCommonEntityType(candidate: Class<*>, type: Class<*>): Boolean {
            val candidateType = ImmutableType.tryGet(candidate)
            val otherType = ImmutableType.tryGet(type)
            return candidateType != null &&
                otherType != null &&
                candidateType.isEntity &&
                otherType.isEntity &&
                candidateType.isAssignableFrom(otherType)
        }

        private fun allSuperTypes(type: Class<*>): Set<Class<*>> {
            val types = LinkedHashSet<Class<*>>()
            val deque = ArrayDeque<Class<*>>()
            deque.add(type)
            while (!deque.isEmpty()) {
                val current = deque.removeFirst()
                if (!types.add(current)) {
                    continue
                }
                val superclass = current.getSuperclass()
                if (superclass != null) {
                    deque.addLast(superclass)
                }
                for (interfaceType in current.getInterfaces()) {
                    deque.addLast(interfaceType)
                }
            }
            return types
        }

        private fun capture(args: SpecificationArgs<*, *>, specification: JSpecification<*, *>): Predicate? =
            args.applier.capture(Runnable { apply(args.applier, specification) })
    }

    private class CompositeSpecification<E : Any>(
        private val entityType: Class<E>,
        private val operator: Operator,
        private val specifications: List<JSpecification<*, *>>
    ) : JSpecification<E, Table<E>>, Wrapper {

        override fun entityType(): Class<E> = entityType

        override fun applyTo(args: SpecificationArgs<E, Table<E>>) {
            val predicates = ArrayList<Predicate>()
            for (specification in specifications) {
                capture(args, specification)?.let { predicates.add(it) }
            }
            args.where(
                if (operator == Operator.AND) {
                    Predicate.and(*predicates.toTypedArray())
                } else {
                    Predicate.or(*predicates.toTypedArray())
                }
            )
        }
    }

    private class NotSpecification<E : Any>(
        private val entityType: Class<E>,
        private val specification: JSpecification<*, *>
    ) : JSpecification<E, Table<E>>, Wrapper {

        override fun entityType(): Class<E> = entityType

        override fun applyTo(args: SpecificationArgs<E, Table<E>>) {
            args.where(Predicate.not(capture(args, specification)))
        }
    }
}
