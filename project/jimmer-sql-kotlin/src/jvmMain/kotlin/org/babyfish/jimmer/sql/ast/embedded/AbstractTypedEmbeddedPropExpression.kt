package org.babyfish.jimmer.sql.ast.embedded

import org.babyfish.jimmer.EmbeddableDto
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.CoalesceBuilder
import org.babyfish.jimmer.sql.ast.impl.PropExpressionEquality
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.MetadataStrategy

abstract class AbstractTypedEmbeddedPropExpression<T> :
    PropExpressionImplementor<T>, PropExpression.Embedded<T> {

    private val raw: PropExpression.Embedded<T>

    private val baseTableOwner: BaseTableOwner?

    protected constructor(raw: PropExpression.Embedded<T>) {
        require(raw !is AbstractTypedEmbeddedPropExpression<*>) {
            "raw cannot be " + AbstractTypedEmbeddedPropExpression::class.java.name
        }
        this.raw = raw
        this.baseTableOwner = null
    }

    protected constructor(
        base: AbstractTypedEmbeddedPropExpression<T>,
        baseTableOwner: BaseTableOwner
    ) {
        this.raw = base.raw
        this.baseTableOwner = baseTableOwner
    }

    @Suppress("UNCHECKED_CAST")
    override val type: Class<T>
        get() = (raw as PropExpressionImpl.EmbeddedImpl<T>).type

    @Suppress("UNCHECKED_CAST")
    override fun precedence(): Int =
        (raw as PropExpressionImpl.EmbeddedImpl<T>).precedence()

    override fun eq(other: Expression<T>): Predicate = raw.eq(other)

    override fun eq(other: T?): Predicate = raw.eq(other)

    override fun ne(other: Expression<T>): Predicate = raw.ne(other)

    override fun ne(other: T?): Predicate = raw.ne(other)

    override fun isNull(): Predicate = raw.isNull()

    override fun isNotNull(): Predicate = raw.isNotNull()

    override fun `in`(values: Collection<@JvmSuppressWildcards T>): Predicate =
        raw.`in`(values)

    override fun notIn(values: Collection<@JvmSuppressWildcards T>): Predicate =
        raw.notIn(values)

    override fun `in`(subQuery: TypedSubQuery<T>): Predicate = raw.`in`(subQuery)

    override fun notIn(subQuery: TypedSubQuery<T>): Predicate = raw.notIn(subQuery)

    override fun count(): NumericExpression<Long> = raw.count()

    override fun count(distinct: Boolean): NumericExpression<Long> = raw.count(distinct)

    override fun asc(): Order = raw.asc()

    override fun desc(): Order = raw.desc()

    override fun <XE : Expression<*>> get(prop: String): XE = raw.get(prop)

    override fun <XE : Expression<*>> get(prop: ImmutableProp): XE = raw.get(prop)

    override fun fetch(fetcher: Fetcher<T>): Selection<T> = raw.fetch(fetcher)

    override fun <V : EmbeddableDto<T & Any>> fetch(dtoType: Class<V>?): Selection<V> =
        raw.fetch(dtoType)

    override fun coalesce(defaultValue: T): Expression<T> = raw.coalesce(defaultValue)

    override fun coalesce(defaultExpr: Expression<T>): Expression<T> =
        raw.coalesce(defaultExpr)

    override fun coalesceBuilder(): CoalesceBuilder<T> = raw.coalesceBuilder()

    override val table: Table<*>
        get() = (raw as PropExpressionImplementor<*>).table

    override val prop: ImmutableProp
        get() = (raw as PropExpressionImplementor<*>).prop

    override val deepestProp: ImmutableProp
        get() = (raw as PropExpressionImplementor<*>).deepestProp

    override val base: PropExpressionImpl.EmbeddedImpl<*>?
        get() = (raw as PropExpressionImplementor<*>).base

    override val path: String?
        get() = (raw as PropExpressionImplementor<*>).path

    override fun unwrap(): PropExpression<T> = raw

    override val isRawId: Boolean
        get() = (raw as PropExpressionImplementor<*>).isRawId

    override fun getPartial(strategy: MetadataStrategy): EmbeddedColumns.Partial? =
        (raw as PropExpressionImplementor<*>).getPartial(strategy)

    override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
        (raw as PropExpressionImplementor<*>).renderTo(builder, ignoreBrackets)
    }

    override fun toString(): String = raw.toString()

    override fun equals(other: Any?): Boolean =
        PropExpressionEquality.equals(this, other)

    override fun hashCode(): Int =
        PropExpressionEquality.hashCode(this)

    fun <EXP : PropExpression<*>> __get(prop: ImmutableProp): EXP = raw.get(prop)

    abstract fun __baseTableOwner(baseTableOwner: BaseTableOwner): AbstractTypedEmbeddedPropExpression<T>

    fun __baseTableOwner(): BaseTableOwner? = baseTableOwner

    companion object {

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T> unwrap(selection: Selection<*>): T {
            if (selection is AbstractTypedEmbeddedPropExpression<*>) {
                return selection.raw as T
            }
            return selection as T
        }
    }
}
