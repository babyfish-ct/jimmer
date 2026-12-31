package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter

class SaveAssignment private constructor(
    @JvmField val target: PropertyGetter,
    @JvmField val value: Expression<*>?,
    @JvmField val inputGetters: List<PropertyGetter>
) {

    companion object {

        @JvmStatic
        fun custom(
            target: PropertyGetter,
            value: Expression<*>,
            inputGetters: List<PropertyGetter>
        ): SaveAssignment {
            return SaveAssignment(
                target,
                value,
                java.util.Collections.unmodifiableList(ArrayList(inputGetters))
            )
        }

        @JvmStatic
        fun defaultOf(getter: PropertyGetter): SaveAssignment {
            return SaveAssignment(getter, null, emptyList())
        }

        @JvmStatic
        fun defaults(getters: List<PropertyGetter>): List<SaveAssignment> {
            val assignments = ArrayList<SaveAssignment>(getters.size)
            for (getter in getters) {
                assignments.add(defaultOf(getter))
            }
            return java.util.Collections.unmodifiableList(assignments)
        }
    }
}
