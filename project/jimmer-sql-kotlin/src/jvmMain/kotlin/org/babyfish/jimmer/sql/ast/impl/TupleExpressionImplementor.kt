package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

interface TupleExpressionImplementor<T : TupleImplementor> : ExpressionImplementor<T> {

    fun size(): Int

    operator fun get(index: Int): Selection<*>

    fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean)
}
