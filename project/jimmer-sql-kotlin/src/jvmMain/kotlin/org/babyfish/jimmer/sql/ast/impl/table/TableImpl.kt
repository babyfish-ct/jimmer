package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ImmutableProps
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.OneToOne
import org.babyfish.jimmer.sql.association.meta.AssociationProp
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.AssociatedPredicate
import org.babyfish.jimmer.sql.ast.impl.ExampleImpl
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbols
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.util.AbstractDataManager
import org.babyfish.jimmer.sql.ast.query.Example
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SqlTemplate
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.HashMap
import java.util.Locale
import java.util.Objects
import java.util.function.Function
import java.util.function.Supplier

open class TableImpl<E> private constructor(
    private val statementField: AbstractMutableStatementImpl?,
    private val immutableTypeField: ImmutableType?,
    private val parentImpl: TableImpl<*>?,
    open override val order: Long,
    final override val isInverse: Boolean,
    private val joinPropField: ImmutableProp?,
    final override val weakJoinHandle: WeakJoinHandle?,
    final override val joinType: JoinType,
    private val fetch: Boolean,
    final override val isTreated: Boolean,
    open override val baseTableOwner: BaseTableOwner?
) : AbstractDataManager<TableImpl.Key, TableLikeImplementor<*>>(), TableImplementor<E> {

    final override val statement: AbstractMutableStatementImpl
        get() = unsafeCast(statementField)

    final override val immutableType: ImmutableType
        get() = unsafeCast(immutableTypeField)

    final override val parent: TableImpl<*>?
        get() = parentImpl

    final override val joinProp: ImmutableProp
        get() = unsafeCast(joinPropField)

    open override val size: Int
        get() = size()

    private var neighborMap: MutableMap<BaseTableOwner?, TableImpl<E>>? = null

    private var realTable: RealTableImpl? = null

    private var hasBaseTableFlag: Boolean = false

    constructor(
        statement: AbstractMutableStatementImpl?,
        immutableType: ImmutableType?,
        parent: TableImpl<*>?,
        order: Long,
        isInverse: Boolean,
        joinProp: ImmutableProp?,
        weakJoinHandle: WeakJoinHandle?,
        joinType: JoinType,
        fetch: Boolean
    ) : this(
        statement,
        immutableType,
        parent,
        if (order != -1L) order else if (parent != null) parent.size().toLong() else 0L,
        isInverse,
        joinProp,
        weakJoinHandle,
        joinType,
        fetch,
        false,
        parent?.baseTableOwner
    ) {
        if (statement == null) {
            throw AssertionError("Internal bug: Bad constructor arguments for TableImpl")
        }
        if (parent != null && immutableType is AssociationType) {
            throw AssertionError("Internal bug: Bad constructor arguments for TableImpl")
        }
        if ((parent == null) != (joinProp == null && weakJoinHandle == null)) {
            throw AssertionError("Internal bug: Bad constructor arguments for TableImpl")
        }
        if (parent != null && (joinProp == null) == (weakJoinHandle == null)) {
            throw AssertionError("Internal bug: Bad constructor arguments for TableImpl")
        }
        if (weakJoinHandle != null && isInverse) {
            throw AssertionError("Internal bug: Bad constructor arguments for TableImpl")
        }
    }

    private constructor(
        statement: AbstractMutableStatementImpl?,
        immutableType: ImmutableType?,
        parent: TableImpl<*>?,
        order: Long,
        joinType: JoinType
    ) : this(
        statement,
        immutableType,
        parent,
        if (order != -1L) order else parent?.size()?.toLong() ?: 0L,
        false,
        null,
        null,
        joinType,
        false,
        true,
        parent?.baseTableOwner
    ) {
        if (statement == null || immutableType == null || parent == null) {
            throw AssertionError("Internal bug: Bad constructor arguments for TableImpl")
        }
    }

    private constructor(
        base: TableImpl<E>,
        parent: TableImpl<*>?,
        baseTableOwner: BaseTableOwner?
    ) : this(
        base.statementField,
        base.immutableTypeField,
        parent,
        base.order,
        base.isInverse,
        base.joinPropField,
        base.weakJoinHandle,
        base.joinType,
        base.fetch,
        base.isTreated,
        baseTableOwner
    ) {
        this.neighborMap = base.neighborMap
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> unsafeCast(value: Any?): T = value as T

    final override val isRemote: Boolean
        get() = joinPropField != null && joinPropField.isRemote

    final override fun isEmpty(filter: java.util.function.Predicate<TableLikeImplementor<*>>?): Boolean {
        if (isEmpty()) {
            return true
        }
        if (filter == null) {
            return false
        }
        for (childTable in this) {
            if (filter.test(childTable)) {
                return false
            }
        }
        return true
    }

    final override fun realTable(ctx: AstContext): RealTableImpl =
        realTable0(ctx.joinTypeMergeScope, parentImpl, null)

    final override fun realTable(ctx: QueryRenderContext): RealTableImpl {
        val realTable = realTable0(
            ctx.getAstContext().joinTypeMergeScope,
            parentImpl,
            ctx.getRequiredJoinType(this)
        )
        ctx.applyAliases(realTable)
        ctx.getTableAliasScope()!!.ensureAlias(realTable)
        return realTable
    }

    final override fun realTableForAnalysis(ctx: QueryRenderContext): RealTableImpl =
        realTable0(
            ctx.getAstContext().joinTypeMergeScope,
            parentImpl,
            ctx.getRequiredJoinType(this)
        )

    final override fun realTableForRender(builder: AbstractSqlBuilder<*>): RealTableImpl {
        val queryRenderContext = builder.queryRenderContext
        if (queryRenderContext != null) {
            return realTable(queryRenderContext)
        }
        val astContext = builder.astContext
        return if (astContext != null) {
            realTable(astContext)
        } else {
            realTable(null)
        }
    }

    final override fun realTable(scope: JoinTypeMergeScope?): RealTableImpl =
        realTable0(scope, parentImpl, null)

    private fun realTable0(
        scope: JoinTypeMergeScope?,
        parent: TableImpl<*>?,
        requiredJoinType: JoinType?
    ): RealTableImpl {
        var realTable = this.realTable
        if (realTable == null) {
            realTable = if (parent == null) {
                RealTableImpl(this)
            } else {
                parent.realTable(scope).child(scope, this, requiredJoinType)
            }
            this.realTable = realTable
        }
        return realTable
    }

    override fun eq(other: Table<E>): Predicate {
        if (other.immutableType !== immutableTypeField) {
            throw IllegalArgumentException("Cannot compare tables of different types")
        }
        val idProp = immutableType.idProp!!
        return this.get<Any>(idProp).eq(other.get<Any>(idProp))
    }

    override fun eq(example: Example<E>): Predicate =
        (example as ExampleImpl<E>).toPredicate(this)

    override fun eq(example: E): Predicate =
        eq(Example.of(example))

    override fun eq(view: View<E>): Predicate =
        eq(Example.of(view))

    override fun isNull(): Predicate {
        val idPropName = immutableType.idProp!!.name
        return this.get<Any>(idPropName).isNull()
    }

    override fun isNotNull(): Predicate {
        val idPropName = immutableType.idProp!!.name
        return this.get<Any>(idPropName).isNotNull()
    }

    override fun count(): NumericExpression<Long> = count(false)

    override fun count(distinct: Boolean): NumericExpression<Long> {
        val type = immutableType
        if (type is AssociationType) {
            return this.get<Any>(type.sourceProp.name).count()
        }
        return this.get<Any>(type.idProp!!.name).count(distinct)
    }

    override fun <X> get(prop: String): PropExpression<X> =
        get(immutableType.getProp(prop))

    override fun <X> get(prop: ImmutableProp): PropExpression<X> =
        get(prop, false)

    @Suppress("UNCHECKED_CAST")
    override fun <X> get(prop: ImmutableProp, rawId: Boolean): PropExpression<X> {
        var p = prop
        if (isRemote && immutableType.idProp !== p) {
            throw IllegalArgumentException(
                "The current table is remote so that only the id property \"" +
                    immutableType.idProp +
                    "\" can be accessed"
            )
        }
        if (p.declaringType !== immutableType) {
            if (!p.declaringType.isAssignableFrom(immutableType)) {
                throw IllegalArgumentException(
                    "The property \"" +
                        p +
                        "\" does not belong to the current type \"" +
                        immutableType +
                        "\""
                )
            }
            p = immutableType.getProp(p.name)
        }
        val idViewBaseProp = p.idViewBaseProp
        if (idViewBaseProp != null && idViewBaseProp.isReference(TargetLevel.ENTITY)) {
            return joinImplementor<Any>(
                idViewBaseProp.name,
                if (idViewBaseProp.isNullable) JoinType.LEFT else JoinType.INNER
            ).get<X>(idViewBaseProp.targetType!!.idProp!!, true)
        }
        return PropExpressionImpl.of(this, p, rawId) as PropExpression<X>
    }

    override fun <X> getId(): PropExpression<X> =
        get(immutableType.idProp!!)

    override fun <X> getAssociatedId(prop: String): PropExpression<X> {
        val immutableProp = immutableType.getProp(prop)
        return getAssociatedId(immutableProp)
    }

    override fun <X> getAssociatedId(prop: ImmutableProp): PropExpression<X> {
        val joinedTable = joinImplementor<Any>(
            prop,
            if (prop.isNullable) JoinType.LEFT else JoinType.INNER
        )
        return joinedTable.get<X>(joinedTable.immutableType.idProp!!, true)
    }

    override fun <XT : Table<*>> join(prop: ImmutableProp): XT =
        TableProxies.wrap<XT>(joinImplementor<Any>(prop))

    override fun <XT : Table<*>> join(prop: String): XT =
        TableProxies.wrap<XT>(joinImplementor<Any>(prop))

    override fun <XT : Table<*>> join(prop: ImmutableProp, joinType: JoinType): XT =
        TableProxies.wrap<XT>(joinImplementor<Any>(prop, joinType))

    override fun <XT : Table<*>> join(prop: String, joinType: JoinType): XT =
        TableProxies.wrap<XT>(joinImplementor<Any>(prop, joinType))

    override fun <X> inverseGetAssociatedId(prop: ImmutableProp): PropExpression<X> {
        val mappedBy = prop.mappedBy
        if (mappedBy != null) {
            return getAssociatedId(mappedBy)
        }
        val oppositeProp = prop.opposite
        val joinedTable = inverseJoinImplementor<Any>(
            prop,
            if (oppositeProp != null && oppositeProp.isNullable) JoinType.LEFT else JoinType.INNER,
            -1
        )
        return joinedTable.get<X>(joinedTable.immutableType.idProp!!, true)
    }

    override fun <XT : Table<*>> inverseJoin(prop: ImmutableProp): XT =
        TableProxies.wrap<XT>(inverseJoinImplementor<Any>(prop))

    override fun <XT : Table<*>> inverseJoin(prop: ImmutableProp, joinType: JoinType): XT =
        TableProxies.wrap<XT>(inverseJoinImplementor<Any>(prop, joinType, -1))

    override fun <XT : Table<*>> inverseJoin(prop: TypedProp.Association<*, *>): XT =
        TableProxies.wrap<XT>(inverseJoinImplementor<Any>(prop))

    override fun <XT : Table<*>> inverseJoin(
        prop: TypedProp.Association<*, *>,
        joinType: JoinType
    ): XT =
        TableProxies.wrap<XT>(inverseJoinImplementor<Any>(prop, joinType))

    override fun <XT : Table<*>> inverseJoin(
        targetTableType: Class<XT>,
        backPropBlock: Function<XT, out Table<*>>
    ): XT =
        inverseJoin(ImmutableProps.join(targetTableType, backPropBlock as Function<XT, Table<*>>))

    override fun <XT : Table<*>> inverseJoin(
        targetTableType: Class<XT>,
        backPropBlock: Function<XT, out Table<*>>,
        joinType: JoinType
    ): XT =
        inverseJoin(ImmutableProps.join(targetTableType, backPropBlock as Function<XT, Table<*>>), joinType)

    override fun <X> joinImplementor(prop: String): TableImplementor<X> =
        joinImplementor(immutableType.getProp(prop), JoinType.INNER)

    override fun <X> joinImplementor(prop: ImmutableProp): TableImplementor<X> =
        joinImplementor(prop, JoinType.INNER)

    override fun <X> joinImplementor(
        prop: String,
        joinType: JoinType
    ): TableImplementor<X> =
        joinImplementor(immutableType.getProp(prop), joinType)

    override fun <X> joinImplementor(
        prop: ImmutableProp,
        joinType: JoinType
    ): TableImplementor<X> =
        joinImplementor(prop, joinType, -1)

    override fun <X> joinImplementor(
        prop: String,
        joinType: JoinType,
        order: Long
    ): TableImplementor<X> =
        joinImplementor(immutableType.getProp(prop), joinType, order)

    @Suppress("UNCHECKED_CAST")
    override fun <X> joinImplementor(
        prop: ImmutableProp,
        joinType: JoinType,
        order: Long
    ): TableImplementor<X> {
        var p = prop
        if (p.declaringType !== immutableType) {
            if (!p.declaringType.isAssignableFrom(immutableType)) {
                throw IllegalArgumentException(
                    "The property \"" +
                        p +
                        "\" does not belong to the current type \"" +
                        immutableType +
                        "\""
                )
            }
            p = immutableType.getProp(p.name)
        }
        val manyToManyViewBaseProp = p.manyToManyViewBaseProp
        if (manyToManyViewBaseProp != null) {
            return (join0(false, manyToManyViewBaseProp, joinType, order) as TableImpl<Any>)
                .join0(false, p.manyToManyViewBaseDeeperProp!!, joinType, order) as TableImplementor<X>
        }
        if (!p.isAssociation(TargetLevel.ENTITY)) {
            if (isRemote) {
                throw IllegalStateException(
                    "The current table is remote so that join is not supported"
                )
            }
            if (p.isTransient) {
                throw IllegalArgumentException(
                    "\"$p\" cannot be transient"
                )
            }
            if (p.isRemote && p.mappedBy != null) {
                throw IllegalArgumentException(
                    "\"$p\" cannot be remote and reversed(with `mappedBy`)"
                )
            }
            throw IllegalArgumentException(
                "\"" +
                    p +
                    "\" is not association property of \"" +
                    immutableType +
                    "\""
            )
        }
        return join0(false, p, joinType, order) as TableImplementor<X>
    }

    @Suppress("UNCHECKED_CAST")
    override fun <X> treatAsImplementor(
        treatedAs: ImmutableType,
        joinType: JoinType
    ): TableImplementor<X> {
        val inheritanceInfo = immutableType.inheritanceInfo
        if (inheritanceInfo == null || !immutableType.isAssignableFrom(treatedAs)) {
            throw IllegalArgumentException(
                "The type \"" +
                    treatedAs +
                    "\" is not a derived type of \"" +
                    immutableType +
                    "\""
            )
        }
        if (inheritanceInfo.getConcreteTypes(treatedAs).isEmpty()) {
            throw ExecutionException(
                "Cannot treat table \"" +
                    this +
                    "\" as \"" +
                    treatedAs +
                    "\" because it is abstract and has no instantiable type"
            )
        }
        if (treatedAs === immutableType) {
            return this as TableImplementor<X>
        }
        val key = Key("treatAs($treatedAs)", joinType, null, false)
        val table = getValue(key) as TableImpl<*>?
        if (table != null) {
            return table as TableImplementor<X>
        }
        val newTable = TableImpl<E>(
            statement,
            treatedAs,
            this,
            -1,
            joinType
        )
        putValue(key, newTable)
        return newTable as TableImplementor<X>
    }

    override fun <X> inverseJoinImplementor(prop: ImmutableProp): TableImplementor<X> =
        inverseJoinImplementor(prop, JoinType.INNER, -1)

    override fun <X> inverseJoinImplementor(
        prop: TypedProp.Association<*, *>
    ): TableImplementor<X> =
        inverseJoinImplementor(prop.unwrap(), JoinType.INNER, -1)

    override fun <X> inverseJoinImplementor(
        prop: TypedProp.Association<*, *>,
        joinType: JoinType
    ): TableImplementor<X> =
        inverseJoinImplementor(prop.unwrap(), joinType, -1)

    @Suppress("UNCHECKED_CAST")
    override fun <X> inverseJoinImplementor(
        backProp: ImmutableProp,
        joinType: JoinType,
        order: Long
    ): TableImplementor<X> {
        if (backProp.targetType !== immutableType) {
            throw IllegalArgumentException("'$backProp' is not back association property")
        }
        if (!backProp.declaringType.isEntity) {
            throw IllegalArgumentException("'$backProp' is not declared in entity")
        }
        val manyToManyViewBaseProp = backProp.manyToManyViewBaseProp
        if (manyToManyViewBaseProp != null) {
            return (join0(true, backProp.manyToManyViewBaseDeeperProp!!, joinType, order) as TableImpl<*>)
                .join0(true, manyToManyViewBaseProp, joinType, order) as TableImplementor<X>
        }
        return join0(true, backProp, joinType, order) as TableImplementor<X>
    }

    private fun join0(
        isInverse: Boolean,
        prop: ImmutableProp,
        joinType: JoinType,
        order: Long
    ): TableImplementor<*> {
        if (prop.isTransient) {
            throw ExecutionException(
                "Cannot join to '" +
                    prop.name +
                    "' because it's transient association"
            )
        }
        if (isInverse && prop is AssociationProp) {
            throw ExecutionException(
                "Cannot join to '$prop' by inverse mode because it's property of association entity"
            )
        }

        // TODO:
        // statement.validateMutable();

        val joinName: String
        if (!isInverse) {
            joinName = prop.name
        } else if (prop.opposite != null) {
            joinName = prop.opposite!!.name
        } else {
            joinName = "inverse($prop)"
        }

        if (prop.mappedBy != null) {
            return join1(
                joinName,
                !isInverse,
                prop.mappedBy!!,
                joinType,
                order
            )
        }
        return join1(
            joinName,
            isInverse,
            prop,
            joinType,
            order
        )
    }

    private fun join1(
        joinName: String,
        isInverse: Boolean,
        prop: ImmutableProp,
        joinType: JoinType,
        order: Long
    ): TableImplementor<*> {
        val key = Key(joinName, joinType, null, false)
        val joinedTable = getValue(key) as TableImpl<*>?
        if (joinedTable != null) {
            return joinedTable
        }
        val newTable = TableImpl<E>(
            statement,
            if (isInverse) prop.declaringType else prop.targetType!!,
            this,
            order,
            isInverse,
            prop,
            null,
            joinType,
            false
        )
        putValue(key, newTable)
        return newTable
    }

    override fun <X> weakJoinImplementor(
        weakJoinType: Class<out WeakJoin<*, *>>,
        joinType: JoinType
    ): TableImplementor<X> =
        weakJoinImplementor(WeakJoinHandle.of(weakJoinType), joinType, -1)

    @Suppress("UNCHECKED_CAST")
    override fun <X> weakJoinImplementor(
        targetTableType: Class<out Table<*>>,
        joinType: JoinType,
        weakJoinLambda: WeakJoin<*, *>
    ): TableImplementor<X> {
        return weakJoinImplementor(
            WeakJoinHandle.of(
                JWeakJoinLambdaFactory.get(weakJoinLambda),
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            ),
            joinType,
            -1
        )
    }

    override fun <X> weakJoinImplementor(
        handle: WeakJoinHandle,
        joinType: JoinType,
        order: Long
    ): TableImplementor<X> =
        TableImpl<X>(
            statement,
            (handle as WeakJoinHandle.EntityTableHandle).targetType,
            this,
            order,
            isInverse,
            null,
            handle,
            joinType,
            false
        )

    @Suppress("UNCHECKED_CAST")
    override fun <X : BaseTable> weakJoinImplementor(
        targetBaseTable: X,
        handle: WeakJoinHandle,
        joinType: JoinType
    ): X =
        BaseTableSymbols.of(
            targetBaseTable as BaseTableSymbol,
            this,
            handle,
            joinType,
            null
        ) as X

    override fun joinFetchImplementor(
        prop: ImmutableProp,
        baseTableOwner: BaseTableOwner?
    ): TableImplementor<*> {
        if (!prop.isAssociation(TargetLevel.PERSISTENT) ||
            prop.isReferenceList(TargetLevel.PERSISTENT)
        ) {
            throw IllegalArgumentException(
                "Cannot join fetch \"" +
                    prop +
                    "\" because it is not decorated by \"@" +
                    ManyToOne::class.java.name +
                    "\" or \"@" +
                    OneToOne::class.java.name +
                    "\""
            )
        }
        val joinType = if (prop.isNullable) JoinType.LEFT else JoinType.INNER

        val key = Key(prop.name, joinType, null, true)
        val joinedTable = getValue(key) as TableImpl<*>?
        if (joinedTable != null) {
            return joinedTable
        }
        val mappedBy = prop.mappedBy
        val newTable = TableImpl<E>(
            statement,
            prop.targetType!!,
            this,
            order,
            mappedBy != null,
            mappedBy ?: prop,
            null,
            joinType,
            true
        )
        putValue(key, newTable)
        return newTable
    }

    override fun hasBaseTable(): Boolean = hasBaseTableFlag

    override fun fetch(fetcher: Fetcher<E>?): Selection<E> {
        if (fetcher == null) {
            return this
        }
        if (immutableType !== fetcher.immutableType) {
            throw IllegalArgumentException(
                "Illegal fetcher type, the entity type of current table is \"" +
                    this +
                    "\" but the fetcher type is \"" +
                    fetcher.immutableType +
                    "\""
            )
        }
        return FetcherSelectionImpl(this, fetcher)
    }

    override fun <V : View<E>> fetch(viewType: Class<V>?): Selection<V> {
        if (viewType == null) {
            throw IllegalArgumentException("The argument `staticType` cannot be null")
        }
        val metadata: DtoMetadata<E, V> = DtoMetadata.of(viewType)
        val fetcher = metadata.getFetcher()
        if (immutableType !== fetcher.immutableType) {
            throw IllegalArgumentException(
                "Illegal fetcher type, the entity type of current table is \"" +
                    this +
                    "\" but the static type is based on \"" +
                    fetcher.immutableType +
                    "\""
            )
        }
        return FetcherSelectionImpl(this, metadata)
    }

    override fun asTableEx(): TableEx<E> =
        TableProxies.wrap<TableEx<E>>(this)

    override fun accept(visitor: AstVisitor) {
        val realTable = visitor.realTableForAnalysis(this)
        visitor.visitTableReference(realTable, null, false)
    }

    override fun renderJoinAsFrom(builder: SqlBuilder, mode: TableImplementor.RenderMode) {
        realTableForRender(builder).renderJoinAsFrom(builder, mode)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        realTableForRender(builder).renderTo(builder, false)
    }

    override fun renderSelection(
        prop: ImmutableProp,
        rawId: Boolean,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?,
        idViewAllowed: Boolean
    ) {
        if (renderJoinedTypeBranchUpdateSelection(prop, builder, optionalDefinition, asBlock)) {
            return
        }
        realTableForRender(builder).renderSelection(
            prop,
            rawId,
            builder,
            optionalDefinition,
            withPrefix,
            asBlock,
            idViewAllowed
        )
    }

    private fun renderJoinedTypeBranchUpdateSelection(
        prop: ImmutableProp,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?,
        asBlock: Function<Int, String>?
    ): Boolean {
        val astContext = builder.astContext ?: return false
        if (isTreated || prop.isId || prop.toOriginal().isId) {
            return false
        }
        var alias = astContext.getJoinedTypeBranchUpdateAlias(this, prop)
        if (alias == null) {
            if (!astContext.isJoinedTypeBranchUpdateTargetStage(this, prop)) {
                return false
            }
            alias = builder.assertSimple().alias(realTableForRender(builder))
        }
        if (alias == null) {
            return false
        }
        val template: SqlTemplate? = prop.sqlTemplate
        if (template is FormulaTemplate) {
            builder.sql(template.toSql(alias))
            if (asBlock != null) {
                builder.sql(" ").sql(asBlock.apply(0))
            }
            return true
        }
        val strategy: MetadataStrategy = builder.sqlClient().metadataStrategy
        val definition: ColumnDefinition =
            optionalDefinition ?: prop.getStorage<ColumnDefinition>(strategy)!!
        builder.definition(alias, definition, asBlock)
        return true
    }

    override fun toString(): String {
        val builder = StringBuilder()
        val parent = parentImpl
        val immutableType = immutableTypeField
        if (parent == null) {
            builder.append(immutableType!!.javaClass.simpleName)
        } else if (isTreated) {
            builder
                .append(parent)
                .append("[treatAs ")
                .append(immutableType!!.javaClass.simpleName)
                .append(']')
        } else {
            builder.append(parent)
            if (isInverse) {
                val opposite = joinPropField!!.opposite
                if (opposite != null) {
                    builder.append('.').append(opposite.name)
                } else {
                    builder.append("[← ").append(joinPropField!!.name).append(']')
                }
            } else {
                val jp = joinPropField
                if (jp != null) {
                    builder.append('.').append(jp.name)
                }
                if (weakJoinHandle != null) {
                    builder.append('[').append(weakJoinHandle).append(']')
                }
            }
        }
        val joinType = this.joinType
        if (joinType != JoinType.INNER) {
            builder
                .append('(')
                .append(joinType.name.lowercase(Locale.getDefault()))
                .append(')')
        }
        val baseTableOwner = baseTableOwner
        if (baseTableOwner != null) {
            builder.append(':').append(baseTableOwner)
        }
        return builder.toString()
    }

    open override val destructive: TableRowCountDestructive
        get() {
            if (isTreated) {
                return if (joinType == JoinType.LEFT) {
                    TableRowCountDestructive.NONE
                } else {
                    TableRowCountDestructive.BREAK_ROW_COUNT
                }
            }
            val jp = joinPropField ?: return TableRowCountDestructive.NONE
            val prop: ImmutableProp
            if (isInverse) {
                prop = jp.opposite ?: return TableRowCountDestructive.BREAK_REPEATABILITY
            } else {
                prop = jp
            }
            if (prop.isReferenceList(TargetLevel.PERSISTENT)) {
                return TableRowCountDestructive.BREAK_REPEATABILITY
            }
            if (prop.isNullable && joinType != JoinType.LEFT) {
                return TableRowCountDestructive.BREAK_ROW_COUNT
            }
            return TableRowCountDestructive.NONE
        }

    override fun <XT : Table<*>> exists(
        prop: String,
        block: Function<XT, Predicate>
    ): Predicate {
        val joinProp = immutableType.props[prop]
            ?: throw IllegalArgumentException(
                "Illegal property name \"" +
                    prop +
                    "\", there is no such property \"" +
                    immutableType +
                    "\""
            )
        return exists(joinProp, block)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <XT : Table<*>> exists(
        prop: ImmutableProp,
        block: Function<XT, Predicate>
    ): Predicate =
        AssociatedPredicate(
            this,
            prop,
            block as Function<Table<*>, Predicate?>
        )

    override fun hasVirtualPredicate(): Boolean = false

    override fun resolveVirtualPredicate(ctx: AstContext): Ast = this

    override fun baseTableOwner(baseTableOwner: BaseTableOwner?): TableImpl<E> {
        if (Objects.equals(this.baseTableOwner, baseTableOwner)) {
            return this
        }
        var neighborMap = this.neighborMap
        if (neighborMap == null) {
            neighborMap = HashMap()
            neighborMap[this.baseTableOwner] = this
            this.neighborMap = neighborMap
        }
        val neighbor = neighborMap[baseTableOwner]
        if (neighbor != null) {
            return neighbor
        }
        val parent = this.parentImpl
        val neighborParent: TableImpl<*>? =
            if (parent != null) parent.baseTableOwner(baseTableOwner) else null
        val newNeighbor = TableImpl(this, neighborParent, baseTableOwner)
        neighborMap[baseTableOwner] = newNeighbor
        return newNeighbor
    }

    @Suppress("UNCHECKED_CAST")
    open fun <T : TableLikeImplementor<*>> computedIfAbsent(
        key: Key,
        tableLikeSupplier: Supplier<T>
    ): T {
        var child = getValue(key) as T?
        if (child == null) {
            child = tableLikeSupplier.get()
            putValue(key, child)
        }
        return child
    }

    override fun setHasBaseTable() {
        if (!hasBaseTableFlag) {
            hasBaseTableFlag = true
            parentImpl?.setHasBaseTable()
        }
    }

    open class Key(
        @JvmField val joinName: String,
        @JvmField val joinType: JoinType,
        @JvmField val weakJoinHandle: WeakJoinHandle?,
        @JvmField val fetch: Boolean
    ) {

        override fun hashCode(): Int {
            var result = joinName.hashCode()
            result = 31 * result + joinType.hashCode()
            result = 32 * result + fetch.hashCode()
            result = 31 * result + Objects.hashCode(weakJoinHandle)
            return result
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other == null || javaClass != other.javaClass) {
                return false
            }
            val that = other as Key
            if (fetch != that.fetch) {
                return false
            }
            if (joinName != that.joinName) {
                return false
            }
            if (joinType != that.joinType) {
                return false
            }
            return Objects.equals(weakJoinHandle, that.weakJoinHandle)
        }

        override fun toString(): String =
            "Key{" +
                "joinName='$joinName'" +
                ", joinType = $joinType" +
                ", weakJoinHandle=$weakJoinHandle" +
                ", fetch = $fetch" +
                "}"
    }
}
