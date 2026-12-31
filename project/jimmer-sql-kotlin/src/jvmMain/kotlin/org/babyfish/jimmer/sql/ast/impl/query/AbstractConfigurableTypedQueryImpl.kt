package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.base.BaseSelectionAliasRender
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.impl.table.TableSelection
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.dialect.OracleDialect
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.impl.FetcherSelection
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.meta.SqlTemplate
import org.babyfish.jimmer.sql.meta.Storage
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.JdbcOptions
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.TupleCreator
import java.util.Collections
import java.util.Objects
import java.util.function.Function

abstract class AbstractConfigurableTypedQueryImpl(
    data: TypedQueryData,
    open val mutableQuery: AbstractMutableQueryImpl
) : TypedQueryImplementor {

    var data: TypedQueryData = data
        private set

    override fun getSelections(): List<Selection<*>> = data.selections

    override fun getTupleCreator(): TupleCreator<*>? = data.tupleCreator

    override fun getJdbcOptions(): JdbcOptions = data.jdbcOptions

    override fun getSqlClient(): JSqlClientImplementor = mutableQuery.sqlClient

    override fun accept(visitor: AstVisitor) {
        bindParent(visitor)
        acceptImpl(visitor)
    }

    protected open fun bindParent(visitor: AstVisitor) {
    }

    protected fun acceptImpl(visitor: AstVisitor) {
        val astContext = visitor.astContext
        astContext.pushStatement(mutableQuery)
        try {
            val idOnlySelection = idOnlyPropExprByOffset()
            if (idOnlySelection != null) {
                mutableQuery.accept(visitor, Collections.singletonList(idOnlySelection), false)
            } else {
                mutableQuery.accept(visitor, data.oldSelections, data.withoutSortingAndPaging)
                for (selection in data.selections) {
                    acceptSelection(selection, visitor)
                }
                val tableLikeImplementor = mutableQuery.tableLikeImplementor
                if (tableLikeImplementor != null) {
                    visitBaseTable(tableLikeImplementor, visitor)
                }
            }
        } finally {
            astContext.popStatement()
        }
    }

    private fun acceptSelection(selection: Selection<*>, visitor: AstVisitor) {
        val self = this
        if (self is ConfigurableBaseQueryImpl<*> &&
            visitor is TableUsageCollector &&
            selection is Table<*> &&
            BaseTableOwner.of(selection) != null &&
            !data.distinct && !self.isFullTableSelectionRequired()
        ) {
            // Consumers propagate their required fields through an exported entity table.
            return
        }
        val astContext = visitor.astContext
        Ast.from(selection, astContext).accept(visitor)
        val tableSelection: TableSelection? = when {
            selection is TableSelection -> selection
            selection is Table<*> -> TableProxies.resolve(selection, astContext)
            else -> null
        }
        if (tableSelection is TableImplementor<*>) {
            acceptAllProps(tableSelection, visitor)
        }
    }

    private fun acceptAllProps(table: TableImplementor<*>, visitor: AstVisitor) {
        val realTable = visitor.realTableForAnalysis(table)
        val selectableProps = table.immutableType.selectableProps
        var hasDiscriminator = false
        for (prop in selectableProps.values) {
            visitor.visitTableReference(realTable, prop, !prop.isId)
            if (prop.isDiscriminator) {
                hasDiscriminator = true
            }
        }
        val discriminatorProp = table.polymorphicDiscriminatorProp
        if (discriminatorProp != null && !hasDiscriminator) {
            visitor.visitTableReference(realTable, discriminatorProp, false)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun visitBaseTable(tableLikeImplementor: TableLikeImplementor<*>, visitor: AstVisitor) {
        if (tableLikeImplementor is BaseTableImplementor) {
            visitBaseTableImpl(visitor.realTableForAnalysis(tableLikeImplementor), visitor)
        } else {
            val tableImplementor = tableLikeImplementor as TableImplementor<*>
            if (tableImplementor.hasBaseTable()) {
                val children = tableImplementor as Iterable<TableLikeImplementor<*>>
                for (child in children) {
                    visitBaseTable(child, visitor)
                }
            }
        }
    }

    private fun visitBaseTableImpl(realBaseTable: RealTable, visitor: AstVisitor) {
        val tableLikeImplementor = realBaseTable.tableLikeImplementor
        if (tableLikeImplementor is BaseTableImplementor) {
            visitor.visitTableReference(realBaseTable, null, false)
            val query = tableLikeImplementor.query
            query.acceptBaseTableReference(visitor)
        } else {
            tableLikeImplementor.accept(visitor)
        }
        for (childBaseTable in realBaseTable) {
            visitBaseTableImpl(childBaseTable, visitor)
        }
    }

    override fun renderTo(abstractBuilder: AbstractSqlBuilder<*>) {
        renderTo(abstractBuilder, null)
    }

    protected fun renderTo(
        abstractBuilder: AbstractSqlBuilder<*>,
        render: BaseSelectionAliasRender?
    ) {
        renderTo(abstractBuilder, render, true)
    }

    final override fun collectSelectionJoinRequirements(collector: TypedQueryImplementor.SelectionJoinRequirementCollector) {
        val analysisContext = collector.analysisContext()
        analysisContext.pushStatement(mutableQuery)
        try {
            for (selection in getSelections()) {
                if (selection is Table<*>) {
                    collector.require(selection)
                }
            }
        } finally {
            analysisContext.popStatement()
        }
    }

    final override fun renderAsMergedOperand(abstractBuilder: AbstractSqlBuilder<*>, leading: Boolean) {
        if (leading && renderLeadingCteForMergedOperand(abstractBuilder)) {
            abstractBuilder.sql("(")
            renderTo(abstractBuilder, null, false)
            abstractBuilder.sql(")")
        } else {
            super<TypedQueryImplementor>.renderAsMergedOperand(abstractBuilder, leading)
        }
    }

    private fun renderLeadingCteForMergedOperand(abstractBuilder: AbstractSqlBuilder<*>): Boolean {
        val builder = abstractBuilder.assertSimple()
        val astContext = builder.astContext
        astContext.pushStatement(mutableQuery)
        try {
            val cteDeclarations = getCteTableDeclarations(builder.queryRenderContext)
            if (cteDeclarations.isEmpty()) {
                return false
            }
            renderCte(builder, cteDeclarations)
            return true
        } finally {
            astContext.popStatement()
        }
    }

    private fun renderTo(
        abstractBuilder: AbstractSqlBuilder<*>,
        render: BaseSelectionAliasRender?,
        renderCte: Boolean
    ) {
        val builder = abstractBuilder.assertSimple()
        val astContext = builder.astContext
        astContext.pushStatement(mutableQuery)
        try {
            if (data.withoutSortingAndPaging || astContext.isQueryWithoutSortingAndPaging ||
                (data.offset == 0L && data.limit == Int.MAX_VALUE)
            ) {
                renderWithoutPaging(builder, null, render, renderCte)
            } else {
                val idPropExpr = idOnlyPropExprByOffset()
                if (idPropExpr != null) {
                    renderIdOnlyQuery(idPropExpr, builder)
                } else {
                    val subBuilder = builder.createChildBuilder()
                    renderWithoutPaging(subBuilder, null, render, renderCte)
                    subBuilder.build { result ->
                        val ctx = PaginationContextImpl(
                            mutableQuery.sqlClient.sqlFormatter,
                            data.limit,
                            data.offset,
                            result._1,
                            result._2,
                            result._3,
                            false
                        )
                        mutableQuery.sqlClient.dialect.paginate(ctx)
                        ctx.build()
                    }
                }
            }
            data.forUpdate?.let {
                getSqlClient().dialect.renderForUpdate(builder, it)
            }
        } finally {
            astContext.popStatement()
        }
    }

    override fun hasVirtualPredicate(): Boolean =
        mutableQuery.hasVirtualPredicate() || data.hasVirtualPredicate()

    override fun resolveVirtualPredicate(ctx: AstContext): Ast {
        mutableQuery.resolveVirtualPredicate(ctx)
        ctx.pushStatement(mutableQuery)
        try {
            data = data.resolveVirtualPredicate(ctx)
        } finally {
            ctx.popStatement()
        }
        return this
    }

    fun applyVirtualPredicates(ctx: AstContext) {
        var modCount = -1
        while (modCount != ctx.modCount()) {
            modCount = ctx.modCount()
            resolveVirtualPredicate(ctx)
        }
    }

    private fun renderWithoutPaging(
        builder: SqlBuilder,
        idPropExpr: PropExpressionImplementor<*>?,
        render: BaseSelectionAliasRender?,
        renderCte: Boolean
    ) {
        val cteDeclarations = getCteTableDeclarations(builder.queryRenderContext)
        if (!renderCte || cteDeclarations.isEmpty()) {
            renderWithoutPagingImpl(builder, idPropExpr, render)
        } else {
            val tmpBuilder = builder.createTempBuilder()
            renderWithoutPagingImpl(tmpBuilder, idPropExpr, render)
            renderCte(builder, cteDeclarations)
            builder.appendTempBuilder(tmpBuilder)
        }
    }

    private fun renderCte(builder: SqlBuilder, cteDeclarations: List<CteTableDeclaration>) {
        builder.sql("with ")
        for (declaration in cteDeclarations) {
            if (declaration.isRecursive) {
                builder.sql("recursive ")
                break
            }
        }
        builder.enter(AbstractSqlBuilder.ScopeType.COMMA)
        val renderContext = Objects.requireNonNull(
            builder.queryRenderContext,
            "Query render context is required to render CTE declarations"
        )!!
        for (declaration in cteDeclarations) {
            builder.separator()
            val cteRender = Objects.requireNonNull(
                renderContext.getBaseSelectionRender(declaration.symbol.query),
                "No base-selection render is available for CTE " + declaration.symbol
            )!!
            val cteTable = declaration.table
            builder.sql(builder.alias(cteTable))
            cteRender.renderCteColumns(cteTable, builder)
            builder.sql(" as ")
            cteTable.renderTo(builder, true)
        }
        builder.leave().sql(" ")
    }

    private fun getCteTableDeclarations(renderContext: QueryRenderContext?): List<CteTableDeclaration> {
        if (!rendersCteDeclarations()) {
            return Collections.emptyList()
        }
        return renderContext?.getCteTableDeclarations(mutableQuery) ?: Collections.emptyList()
    }

    protected open fun rendersCteDeclarations(): Boolean = true

    override fun requiresSubQueryInMergedOperand(builder: AbstractSqlBuilder<*>): Boolean {
        val data = data
        if (data.limit != Int.MAX_VALUE || data.offset != 0L) {
            return true
        }
        return !data.withoutSortingAndPaging &&
            !builder.assertSimple().astContext.isQueryWithoutSortingAndPaging &&
            mutableQuery.orders.isNotEmpty()
    }

    private fun renderWithoutPagingImpl(
        builder: SqlBuilder,
        idPropExpr: PropExpressionImplementor<*>?,
        render: BaseSelectionAliasRender?
    ) {
        builder.enter(if (data.distinct) AbstractSqlBuilder.ScopeType.SELECT_DISTINCT else AbstractSqlBuilder.ScopeType.SELECT)
        val hint = data.hint
        if (hint != null) {
            builder.sql(hint).sql(" ").resetScope()
        }
        if (render != null) {
            val selections = data.selections
            val size = selections.size
            for (i in 0 until size) {
                render.render(i, selections[i], builder)
            }
        } else if (idPropExpr != null) {
            val tableImplementor = TableProxies.resolve(
                idPropExpr.table,
                builder.astContext
            )
            tableImplementor.renderSelection(
                tableImplementor.immutableType.idProp,
                idPropExpr.isRawId,
                builder,
                null,
                true,
                Function { OffsetOptimizationWriter.idAlias(it) },
                true
            )
        } else {
            renderSelections(builder)
        }
        builder.leave()
        mutableQuery.renderTo(
            builder,
            data.withoutSortingAndPaging || builder.astContext.isQueryWithoutSortingAndPaging,
            data.reverseSorting
        )
    }

    private fun renderSelections(builder: SqlBuilder) {
        for (selection in data.selections) {
            builder.separator()
            when (selection) {
                is TableSelection -> renderAllProps(selection, builder)
                is Table<*> -> {
                    val tableSelection = TableProxies.resolve(
                        selection,
                        builder.astContext
                    )
                    renderAllProps(tableSelection, builder)
                }
                else -> {
                    val ast = Ast.from(selection, builder.astContext)
                    if (ast is PropExpressionImplementor<*>) {
                        ast.renderTo(builder, true)
                    } else {
                        ast.renderTo(builder)
                    }
                }
            }
        }
    }

    private fun idOnlyPropExprByOffset(): PropExpressionImplementor<*>? {
        if (data.offset >= mutableQuery.sqlClient.offsetOptimizingThreshold) {
            return data.idOnlyExpression
        }
        return null
    }

    private fun renderAllProps(table: TableSelection, builder: SqlBuilder) {
        val selectableProps = table.immutableType.selectableProps
        var discriminatorProp: ImmutableProp? = null
        if (table is TableImplementor<*>) {
            discriminatorProp = table.polymorphicDiscriminatorProp
        }
        for (prop in selectableProps.values) {
            if (discriminatorProp != null &&
                prop.isDiscriminator &&
                prop.toOriginal() == discriminatorProp.toOriginal()
            ) {
                continue
            }
            builder.separator()
            table.renderSelection(prop, !prop.isId, builder, null, true, null, false)
            if (discriminatorProp != null && prop.isId) {
                builder.separator()
                (table as TableImplementor<*>)
                    .realTableForRender(builder)
                    .renderColumn(
                        builder,
                        discriminatorProp.getStorage<SingleColumn>(
                            builder.astContext.sqlClient.metadataStrategy
                        ).name,
                        false,
                        null,
                        null
                    )
            }
        }
    }

    private fun renderIdOnlyQuery(idPropExpr: PropExpressionImplementor<*>, builder: SqlBuilder) {
        val strategy = builder.astContext.sqlClient.metadataStrategy
        val writer = OffsetOptimizationWriter(builder, strategy)
        val tableImplementor = TableProxies.resolve(
            idPropExpr.table,
            builder.astContext
        )
        builder.enter(AbstractSqlBuilder.ScopeType.SELECT)
        if (data.selections[0] is FetcherSelection<*>) {
            for (field in (data.selections[0] as FetcherSelection<*>).fetcher.fieldMap.values) {
                writer.prop(field.prop, OffsetOptimizationWriter.ALIAS, false)
            }
        } else {
            for (prop in tableImplementor.immutableType.selectableProps.values) {
                writer.prop(prop, OffsetOptimizationWriter.ALIAS, false)
            }
        }
        builder.leave()
        builder.from().enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
        val subBuilder = builder.createChildBuilder()
        renderWithoutPaging(subBuilder, idPropExpr, null, true)
        subBuilder.build { result ->
            val ctx = PaginationContextImpl(
                mutableQuery.sqlClient.sqlFormatter,
                data.limit,
                data.offset,
                result._1,
                result._2,
                result._3,
                true
            )
            mutableQuery.sqlClient.dialect.paginate(ctx)
            ctx.build()
        }
        builder
            .leave()
            .sql(" ")
            .sql(OffsetOptimizationWriter.CORE_ALIAS)
            .sql(" inner join ")
            .sql(tableImplementor.immutableType.getTableName(strategy))
            .sql(" ")
            .sql(OffsetOptimizationWriter.ALIAS)
            .on()
        writer.prop(
            tableImplementor.immutableType.idProp,
            OffsetOptimizationWriter.ALIAS,
            true
        )
        builder.sql(" = ")
        val size = tableImplementor.immutableType.idProp.getStorage<ColumnDefinition>(strategy).size()
        if (size == 1) {
            builder.sql(OffsetOptimizationWriter.CORE_ALIAS).sql(".")
            builder.sql(OffsetOptimizationWriter.idAlias(0))
        } else {
            builder.sql("(")
            for (i in 0 until size) {
                if (i != 0) {
                    builder.sql(", ")
                }
                builder.sql(OffsetOptimizationWriter.CORE_ALIAS).sql(".")
                builder.sql(OffsetOptimizationWriter.idAlias(i))
            }
            builder.sql(")")
        }
        if (mutableQuery.sqlClient.dialect.getOffsetOptimizationNumField() != null) {
            builder
                .enter(AbstractSqlBuilder.ScopeType.ORDER_BY)
                .sql(OffsetOptimizationWriter.CORE_ALIAS)
                .sql(".")
                .sql(OffsetOptimizationWriter.ROW_NUMBER_ALIAS)
                .leave()
        }
    }

    private class OffsetOptimizationWriter(
        private val builder: SqlBuilder,
        private val strategy: MetadataStrategy
    ) {

        fun prop(prop: ImmutableProp, alias: String, multiColumnsAsTuple: Boolean) {
            val template = prop.sqlTemplate
            if (template is FormulaTemplate) {
                builder.separator().sql(template.toSql(alias))
                return
            }
            val storage = prop.getStorage<Storage>(strategy)
            if (storage is ColumnDefinition) {
                val size = storage.size()
                if (size == 1) {
                    builder.separator().sql(alias).sql(".").sql(storage.name(0))
                } else if (multiColumnsAsTuple) {
                    builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
                    for (i in 0 until size) {
                        builder.separator().sql(alias).sql(".").sql(storage.name(i))
                    }
                    builder.leave()
                } else {
                    for (i in 0 until size) {
                        builder.separator().sql(alias).sql(".").sql(storage.name(i))
                    }
                }
            }
        }

        companion object {

            const val ALIAS = "optimize_"

            const val CORE_ALIAS = "optimize_core_"

            const val CORE_ID_ALIAS = "optimize_core_id_"

            val ROW_NUMBER_ALIAS = OracleDialect.OPTIMIZE_CORE_ROW_NUMBER_ALIAS

            fun idAlias(index: Int): String =
                if (index == 0) CORE_ID_ALIAS else CORE_ID_ALIAS + index + '_'
        }
    }
}
