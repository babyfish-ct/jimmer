package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryRead
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryReadSupport
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.query.ConfigurableBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.MergedBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.TypedBaseQueryImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.impl.FetchPath
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import org.babyfish.jimmer.sql.fetcher.impl.FetcherSelection
import org.babyfish.jimmer.sql.fetcher.impl.JoinFetchFieldVisitor
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MultipleJoinColumns
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.meta.SqlTemplate
import org.babyfish.jimmer.sql.meta.Storage
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.Collections
import java.util.IdentityHashMap
import java.util.function.Function

class FetcherSelectionImpl<T> private constructor(
    override val path: FetchPath?,
    private val tableValue: Table<*>,
    override val embeddedPropExpression: PropExpression.Embedded<*>?,
    private val fetcherValue: Fetcher<*>?,
    private val dtoMetadataValue: DtoMetadata<*, *>?,
    private val converterValue: Function<*, *>?
) : FetcherSelection<T>, Ast {

    constructor(table: Table<T>, fetcher: Fetcher<T>) :
        this(null, table, null, fetcher, null, null)

    constructor(table: Table<T>, path: FetchPath, fetcher: Fetcher<T>) :
        this(path, table, null, fetcher, null, null)

    constructor(table: Table<*>, fetcher: Fetcher<*>, converter: Function<*, T>?) :
        this(null, table, null, fetcher, null, converter)

    constructor(
        table: Table<*>,
        metadata: DtoMetadata<*, T>
    ) : this(null, table, null, null, metadata, null)

    constructor(embeddedPropExpression: PropExpression.Embedded<T>, fetcher: Fetcher<T>) :
        this(
            null,
            (embeddedPropExpression as PropExpressionImplementor<*>).table,
            embeddedPropExpression,
            fetcher,
            null,
            null
        )

    constructor(
        embeddedPropExpression: PropExpression.Embedded<*>,
        fetcher: Fetcher<*>,
        converter: Function<*, *>?
    ) : this(
        null,
        (embeddedPropExpression as PropExpressionImplementor<*>).table,
        embeddedPropExpression,
        fetcher,
        null,
        converter
    )

    constructor(
        embeddedPropExpression: PropExpression.Embedded<*>,
        metadata: DtoMetadata<*, *>
    ) : this(
        null,
        (embeddedPropExpression as PropExpressionImplementor<*>).table,
        embeddedPropExpression,
        null,
        metadata,
        null
    )

    val table: Table<*>
        get() = tableValue

    override val fetcher: Fetcher<*>
        get() = dtoMetadataValue?.getFetcher() ?: fetcherValue!!

    override val dtoMetadata: DtoMetadata<*, *>?
        get() = dtoMetadataValue

    override val converter: Function<*, *>?
        get() = dtoMetadataValue?.getConverter() ?: converterValue

    override fun accept(visitor: AstVisitor) {
        accept(tableValue, visitor)
        val baseTableOwner = BaseTableOwner.of(tableValue)
        if (baseTableOwner != null) {
            val index = baseTableOwner.index
            val query = baseTableOwner.baseTable.query
            val mergedBy = MergedBaseQueryImpl.from(query)
            if (mergedBy != null) {
                for (q in mergedBy.expandedQueries) {
                    visitor.astContext.pushStatement((q as ConfigurableBaseQueryImpl<*>).mutableQuery)
                    accept(mergedBy.getSelections()[index] as Table<*>, visitor)
                    visitor.astContext.popStatement()
                }
            }
        }
    }

    private fun accept(table: Table<*>, visitor: AstVisitor) {
        val embeddedRawReferenceProp = getEmbeddedRawReferenceProp(visitor.astContext.sqlClient)
        if (embeddedRawReferenceProp != null) {
            val tableImplementor = TableProxies.resolve(TableUtils.parent(table)!!, visitor.astContext)
            visitor.visitTableReference(
                visitor.realTableForAnalysis(tableImplementor),
                embeddedRawReferenceProp,
                true
            )
            return
        }
        val tableImplementor = TableProxies.resolve(table, visitor.astContext)
        val realTable = visitor.realTableForAnalysis(tableImplementor)
        if (tableImplementor.polymorphicDiscriminatorProp != null) {
            visitor.visitTableReference(realTable, null, false)
        }
        val fetcher = fetcher
        acceptFields(visitor, realTable, fetcher)
        visitor.visitTableFetcher(realTable, fetcher)
    }

    private fun acceptFields(visitor: AstVisitor, realTable: RealTable, fetcher: Fetcher<*>) {
        for (field in fetcher.fieldMap.values) {
            val prop = field.prop
            if (prop.isColumnDefinition ||
                prop.sqlTemplate is FormulaTemplate ||
                JoinFetchFieldVisitor.isJoinField(field, visitor.astContext.sqlClient)
            ) {
                visitor.visitTableFetcherField(realTable, field)
            }
        }
        val implementor = realTable.tableLikeImplementor
        if (implementor !is TableImplementor<*>) {
            return
        }
        for ((type, typeFetcher) in typeBranchFetcherMap(fetcher)) {
            if (!JoinFetchFieldVisitor.hasTableFields(typeFetcher, visitor.astContext.sqlClient, true)) {
                continue
            }
            val treatedImplementor = implementor.treatAsImplementor<Any>(type, JoinType.LEFT)
            val treatedTable = visitor.realTableForAnalysis(treatedImplementor)
            acceptFields(visitor, treatedTable, typeFetcher)
        }
    }

    override fun renderTo(abstractBuilder: AbstractSqlBuilder<*>) {
        val builder = abstractBuilder.assertSimple()
        val ctx = builder.astContext!!
        val sqlClient = ctx.sqlClient
        val strategy = sqlClient.metadataStrategy
        val embeddedRawReferenceProp = getEmbeddedRawReferenceProp(builder.sqlClient())
        val realTable = TableProxies
            .resolve(tableValue, builder.astContext!!)
            .realTable(builder.queryRenderContext!!)
        val visitor = object : JoinFetchFieldVisitor(builder.sqlClient()) {

            private var currentTable: RealTable = realTable

            private var typeBranchDepth: Int = 0

            private var discriminatorRenderedTable: RealTable? = null

            private var discriminatorRenderedTables: MutableSet<RealTable>? = null

            override fun enter(field: Field): Any? {
                val oldTable = currentTable
                val implementor = oldTable.tableLikeImplementor
                if (implementor is TableImplementor<*>) {
                    currentTable = implementor
                        .joinFetchImplementor(field.prop, oldTable.baseTableOwner)
                        .realTable(builder.queryRenderContext!!)
                }
                return oldTable
            }

            override fun leave(field: Field, enterValue: Any?) {
                currentTable = enterValue as RealTable
            }

            override fun shouldVisitTypeBranch(branchType: ImmutableType, fetcher: Fetcher<*>): Boolean =
                JoinFetchFieldVisitor.hasTableFields(fetcher, builder.sqlClient(), true)

            override fun enterTypeBranch(branchType: ImmutableType): Any? {
                val oldTable = currentTable
                val implementor = oldTable.tableLikeImplementor
                if (implementor is TableImplementor<*>) {
                    currentTable = implementor
                        .treatAsImplementor<Any>(branchType, JoinType.LEFT)
                        .realTable(builder.queryRenderContext!!)
                }
                typeBranchDepth++
                return oldTable
            }

            override fun leaveTypeBranch(branchType: ImmutableType, enterValue: Any?) {
                typeBranchDepth--
                currentTable = enterValue as RealTable
            }

            override fun visit(field: Field, depth: Int) {
                if (field.prop.isFormula && field.prop.sqlTemplate == null) {
                    return
                }
                val prop = field.prop
                if (typeBranchDepth != 0 && prop.isId) {
                    return
                }
                if (prop.isDiscriminator && (
                        typeBranchDepth != 0 ||
                            isRenderedByDiscriminatorSlot(currentTable, prop)
                    )
                ) {
                    return
                }
                val readSupport: BaseQueryReadSupport? =
                    if (depth == 0) {
                        builder.queryRenderContext!!.getBaseQueryReadSupport()
                    } else {
                        null
                    }
                val baseTableOwner: BaseTableOwner? =
                    if (readSupport != null) currentTable.baseTableOwner else null
                val embeddedProp = this@FetcherSelectionImpl.embeddedPropExpression
                if (embeddedProp != null) {
                    val path = (embeddedProp as PropExpressionImplementor<*>).path
                    renderEmbedded(
                        embeddedRawReferenceProp,
                        if (embeddedRawReferenceProp != null) {
                            embeddedRawReferenceProp.targetType.idProp.getStorage<EmbeddedColumns>(strategy)
                        } else {
                            (embeddedProp as PropExpressionImplementor<*>).prop.getStorage<EmbeddedColumns>(strategy)
                        },
                        field.childFetcher,
                        if (path != null) path + "." + field.prop.name else field.prop.name,
                        readSupport,
                        baseTableOwner,
                        builder
                    )
                } else {
                    val storage = prop.getStorage<Storage>(strategy)
                    val template = prop.sqlTemplate
                    if (storage is EmbeddedColumns) {
                        renderEmbedded(
                            null,
                            storage,
                            field.childFetcher,
                            "",
                            readSupport,
                            baseTableOwner,
                            builder
                        )
                    } else if (storage is ColumnDefinition) {
                        builder.separator()
                        currentTable.renderSelection(prop, field.isRawId, builder, null, true, null, false)
                    } else if (template is FormulaTemplate) {
                        builder.separator()
                        val read = if (readSupport != null) {
                            readSupport.formula(baseTableOwner, currentTable, template)
                        } else {
                            null
                        }
                        if (read != null) {
                            renderBaseQueryRead(builder, read, 0)
                        } else {
                            builder.sql(template.toSql(builder.alias(currentTable)))
                        }
                    }
                }
                if (typeBranchDepth == 0 && prop.isId) {
                    renderDiscriminator(currentTable)
                }
            }

            private fun renderDiscriminator(targetTable: RealTable) {
                val discriminatorProp = this.discriminatorProp(targetTable)
                if (discriminatorProp == null || !markDiscriminatorRendered(targetTable)) {
                    return
                }
                builder.separator()
                targetTable.renderColumn(
                    builder,
                    (discriminatorProp.getStorage<Storage>(
                        builder.astContext!!.sqlClient.metadataStrategy
                    ) as SingleColumn).name,
                    false,
                    null,
                    null
                )
            }

            private fun markDiscriminatorRendered(targetTable: RealTable): Boolean {
                val discriminatorRenderedTable = this.discriminatorRenderedTable
                if (discriminatorRenderedTable == null) {
                    this.discriminatorRenderedTable = targetTable
                    return true
                }
                if (discriminatorRenderedTable == targetTable) {
                    return false
                }
                var discriminatorRenderedTables = this.discriminatorRenderedTables
                if (discriminatorRenderedTables == null) {
                    discriminatorRenderedTables = Collections.newSetFromMap(
                        IdentityHashMap<RealTable, Boolean>()
                    )
                    this.discriminatorRenderedTables = discriminatorRenderedTables
                    discriminatorRenderedTables.add(discriminatorRenderedTable)
                }
                return discriminatorRenderedTables.add(targetTable)
            }

            private fun discriminatorProp(targetTable: RealTable): ImmutableProp? {
                val implementor = targetTable.tableLikeImplementor
                if (implementor !is TableImplementor<*>) {
                    return null
                }
                return implementor.polymorphicDiscriminatorProp
            }

            private fun isRenderedByDiscriminatorSlot(targetTable: RealTable, prop: ImmutableProp): Boolean {
                val discriminatorProp = discriminatorProp(targetTable)
                return discriminatorProp != null &&
                    prop.isDiscriminator &&
                    prop.toOriginal() === discriminatorProp.toOriginal()
            }

            private fun renderEmbedded(
                embeddedRawReferenceProp: ImmutableProp?,
                columns: EmbeddedColumns,
                childFetcher: Fetcher<*>?,
                path: String,
                readSupport: BaseQueryReadSupport?,
                baseTableOwner: BaseTableOwner?,
                builder: SqlBuilder
            ) {
                val realTable: RealTable
                if (embeddedRawReferenceProp != null) {
                    realTable = currentTable.parent!!
                } else {
                    realTable = currentTable
                }
                val joinColumns: MultipleJoinColumns? =
                    if (embeddedRawReferenceProp != null) {
                        embeddedRawReferenceProp.getStorage<MultipleJoinColumns>(builder.sqlClient().metadataStrategy)
                    } else {
                        null
                    }
                if (childFetcher == null) {
                    for (originalColumnName in columns.partial(path)) {
                        var columnName = originalColumnName
                        if (joinColumns != null) {
                            columnName = joinColumns.name(joinColumns.referencedIndex(columnName))
                        }
                        builder.separator()
                        val read = if (readSupport != null) {
                            readSupport.column(baseTableOwner, realTable, columnName, false)
                        } else {
                            null
                        }
                        if (read != null) {
                            renderBaseQueryRead(builder, read, 0)
                        } else {
                            realTable.renderColumn(builder, columnName, false, null, null)
                        }
                    }
                } else {
                    for (field in childFetcher.fieldMap.values) {
                        val prop = field.prop
                        if (prop.isFormula && prop.sqlTemplate == null) {
                            continue
                        }
                        val propName = field.prop.name
                        renderEmbedded(
                            embeddedRawReferenceProp,
                            columns,
                            field.childFetcher,
                            if (path.isEmpty()) propName else path + '.' + propName,
                            readSupport,
                            baseTableOwner,
                            builder
                        )
                    }
                }
            }

            private fun renderBaseQueryRead(builder: SqlBuilder, read: BaseQueryRead, index: Int) {
                builder
                    .sql(builder.alias(read.realBaseTable))
                    .sql(".c")
                    .sql(Integer.toString(read.index(index)))
            }
        }
        visitor.visit(fetcher)
    }

    private fun getEmbeddedRawReferenceProp(sqlClient: JSqlClientImplementor): ImmutableProp? {
        val embeddedPropExpression = embeddedPropExpression ?: return null
        val pei = embeddedPropExpression as PropExpressionImpl<*>
        if (!pei.prop.isId) {
            return null
        }
        var joinProp: ImmutableProp?
        if (tableValue is TableProxy<*>) {
            val tableProxy = tableValue as TableProxy<*>
            joinProp = tableProxy.__prop()
            if (tableProxy.__isInverse()) {
                joinProp = joinProp?.mappedBy
            }
        } else {
            val tableImplementor = tableValue as TableImplementor<*>
            joinProp = tableImplementor.joinProp
            if (tableImplementor.isInverse) {
                joinProp = joinProp?.mappedBy
            }
        }
        if (joinProp == null || !joinProp.isColumnDefinition) {
            return null
        }
        if (sqlClient.filters.getTargetFilter(joinProp) != null) {
            return null
        }
        return joinProp
    }

    override fun hasVirtualPredicate(): Boolean = false

    override fun resolveVirtualPredicate(ctx: AstContext): Ast = this

    override fun toString(): String =
        "FetcherSelectionImpl{" +
            "fetcher=" + fetcher +
            '}'

    companion object {

        private fun typeBranchFetcherMap(fetcher: Fetcher<*>): Map<ImmutableType, Fetcher<*>> =
            if (fetcher is FetcherImplementor<*>) {
                fetcher.__getTypeBranchFetcherMap()
            } else {
                Collections.emptyMap()
            }
    }
}
