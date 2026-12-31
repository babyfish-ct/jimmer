package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.sql.ast.impl.CompositePredicate
import org.babyfish.jimmer.sql.ast.impl.NativeBuilderImpl
import org.babyfish.jimmer.sql.ast.impl.PredicateImplementor
import java.util.function.Consumer

interface Predicate : Expression<Boolean> {

    companion object {

        @JvmStatic
        fun and(vararg predicates: Predicate?): Predicate? = CompositePredicate.and(*predicates)

        @JvmStatic
        fun or(vararg predicates: Predicate?): Predicate? = CompositePredicate.or(*predicates)

        @JvmStatic
        fun not(predicate: Predicate?): Predicate? {
            if (predicate == null) {
                return null
            }
            return (predicate as PredicateImplementor).not()
        }

        @JvmStatic
        fun sqlBuilder(sql: String): NativeBuilder.Prd = NativeBuilderImpl.predicate(sql)

        @JvmStatic
        fun sql(sql: String): Predicate = sqlBuilder(sql).build()

        @JvmStatic
        fun sql(sql: String, vararg expressions: Expression<*>): Predicate {
            val builder = sqlBuilder(sql)
            for (expression in expressions) {
                builder.expression(expression)
            }
            return builder.build()
        }

        @JvmStatic
        fun sql(sql: String, block: Consumer<NativeContext>): Predicate {
            val builder = sqlBuilder(sql)
            block.accept(builder)
            return builder.build()
        }
    }
}
