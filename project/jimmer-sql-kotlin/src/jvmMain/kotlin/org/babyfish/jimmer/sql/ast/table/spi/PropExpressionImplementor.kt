package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.MetadataStrategy

/**
 * Implementations must preserve property equality across API wrappers, as defined
 * by [org.babyfish.jimmer.sql.ast.impl.PropExpressionEquality].
 */
interface PropExpressionImplementor<T> : PropExpression<T>, ExpressionImplementor<T> {

    val table: Table<*>

    val prop: ImmutableProp

    val deepestProp: ImmutableProp

    val base: PropExpressionImpl.EmbeddedImpl<*>?

    val path: String?

    val isRawId: Boolean

    fun getPartial(strategy: MetadataStrategy): EmbeddedColumns.Partial?

    fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean)

    fun unwrap(): PropExpression<T>

    val isNullable: Boolean
        get() = prop.isNullable
}
