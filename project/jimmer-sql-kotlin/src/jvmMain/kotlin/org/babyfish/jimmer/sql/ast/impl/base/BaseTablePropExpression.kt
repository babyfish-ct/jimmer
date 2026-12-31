package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.PropExpressionEquality
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.time.temporal.Temporal
import java.util.Date

open class BaseTablePropExpression<T>(
    raw: PropExpressionImplementor<T>,
    baseTableOwner: BaseTableOwner
) : AbstractBaseTableExpression<T, PropExpressionImplementor<T>>(unwrapPropExpression(raw), baseTableOwner),
    PropExpressionImplementor<T> {

    protected override fun rawAst(): Ast = raw().unwrap() as Ast

    override val table: Table<*>
        get() = raw().table

    override val prop: ImmutableProp
        get() = raw().prop

    override val deepestProp: ImmutableProp
        get() = raw().deepestProp

    override val base: PropExpressionImpl.EmbeddedImpl<*>?
        get() = raw().base

    override val path: String?
        get() = raw().path

    override val isRawId: Boolean
        get() = raw().isRawId

    override fun getPartial(strategy: MetadataStrategy): EmbeddedColumns.Partial? =
        raw().getPartial(strategy)

    override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
        renderWithMutationReplacement(
            builder,
            Runnable { renderWithoutReplacement(builder, ignoreBrackets, false) }
        )
    }

    override fun unwrap(): PropExpression<T> = this

    override fun toString(): String = raw().toString()

    override fun equals(o: Any?): Boolean = PropExpressionEquality.equals(this, o)

    override fun hashCode(): Int = PropExpressionEquality.hashCode(this)

    protected override fun renderWithoutReplacement(builder: AbstractSqlBuilder<*>) {
        renderWithoutReplacement(builder, false, true)
    }

    private fun renderWithoutReplacement(
        builder: AbstractSqlBuilder<*>,
        ignoreBrackets: Boolean,
        simpleCall: Boolean
    ) {
        val simpleBuilder = builder.assertSimple()
        val ctx = simpleBuilder.astContext
        val renderContext = simpleBuilder.queryRenderContext!!
        ctx.pushStatement(baseTableOwner.baseTable.query.mutableQuery)
        try {
            val realTable = TableProxies.resolve(raw().table, ctx).realTable(renderContext)
            val readSupport = renderContext.getBaseQueryReadSupport()
            val read = readSupport.propExpression(
                baseTableOwner,
                raw(),
                realTable,
                builder.sqlClient().metadataStrategy
            )
            if (read != null) {
                renderExportedRead(builder, read, ignoreBrackets)
                return
            }
            readSupport.requireSelection(baseTableOwner)
        } finally {
            ctx.popStatement()
        }
        if (simpleCall) {
            rawAst().renderTo(builder)
        } else {
            raw().renderTo(builder, ignoreBrackets)
        }
    }

    private fun renderExportedRead(
        builder: AbstractSqlBuilder<*>,
        read: BaseQueryRead,
        ignoreBrackets: Boolean
    ) {
        if (!ignoreBrackets && read.size() > 1) {
            builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            renderExportedColumns(builder, read)
            builder.leave()
        } else {
            renderExportedColumns(builder, read)
        }
    }

    private fun renderExportedColumns(builder: AbstractSqlBuilder<*>, read: BaseQueryRead) {
        val size = read.size()
        for (i in 0 until size) {
            if (i != 0) {
                builder.sql(", ")
            }
            renderExportedColumn(builder, read, i)
        }
    }

    private fun renderExportedColumn(
        builder: AbstractSqlBuilder<*>,
        read: BaseQueryRead,
        index: Int
    ) {
        builder
            .sql(builder.assertSimple().alias(read.realBaseTable))
            .sql(".c")
            .sql(read.index(index).toString())
    }

    open class Cmp<T : Comparable<*>>(
        raw: PropExpressionImplementor<T>,
        baseTableOwner: BaseTableOwner
    ) : BaseTablePropExpression<T>(raw, baseTableOwner), PropExpression.Cmp<T>

    class Str(
        raw: PropExpressionImplementor<String>,
        baseTableOwner: BaseTableOwner
    ) : Cmp<String>(raw, baseTableOwner), PropExpression.Str {

        override val type: Class<String>
            get() = String::class.java
    }

    class Num<N>(
        raw: PropExpressionImplementor<N>,
        baseTableOwner: BaseTableOwner
    ) : Cmp<N>(raw, baseTableOwner), PropExpression.Num<N>
        where N : Number, N : Comparable<N>

    class Dt<T>(
        raw: PropExpressionImplementor<T>,
        baseTableOwner: BaseTableOwner
    ) : Cmp<T>(raw, baseTableOwner), PropExpression.Dt<T>
        where T : Date, T : Comparable<Date>

    class Tp<T>(
        raw: PropExpressionImplementor<T>,
        baseTableOwner: BaseTableOwner
    ) : Cmp<T>(raw, baseTableOwner), PropExpression.Tp<T>
        where T : Temporal, T : Comparable<*>
}

@Suppress("UNCHECKED_CAST")
private fun <T> unwrapPropExpression(raw: PropExpressionImplementor<T>): PropExpressionImplementor<T> {
    if (raw is BaseTablePropExpression<*>) {
        return (raw as BaseTablePropExpression<T>).raw()
    }
    return raw
}
