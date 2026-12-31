package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.Collection
import java.util.Locale

interface TableImplementor<E> : TableEx<E>, Ast, TableSelection, TableLikeImplementor<E> {

    override val parent: TableImplementor<*>?

    val joinProp: ImmutableProp

    val isInverse: Boolean

    fun isEmpty(filter: java.util.function.Predicate<TableLikeImplementor<*>>?): Boolean

    override val isRemote: Boolean

    val destructive: TableRowCountDestructive

    fun renderJoinAsFrom(builder: SqlBuilder, mode: RenderMode)

    fun <X> get(prop: ImmutableProp, rawId: Boolean): PropExpression<X>

    fun <X> joinImplementor(prop: ImmutableProp): TableImplementor<X>

    fun <X> joinImplementor(prop: String): TableImplementor<X>

    fun <X> joinImplementor(prop: ImmutableProp, joinType: JoinType): TableImplementor<X>

    fun <X> joinImplementor(prop: String, joinType: JoinType): TableImplementor<X>

    fun <X> joinImplementor(prop: ImmutableProp, joinType: JoinType, order: Long): TableImplementor<X>

    fun <X> joinImplementor(prop: String, joinType: JoinType, order: Long): TableImplementor<X>

    fun <X> treatAsImplementor(treatedAs: ImmutableType, joinType: JoinType): TableImplementor<X>

    val isTreated: Boolean

    fun <X> inverseJoinImplementor(prop: ImmutableProp): TableImplementor<X>

    fun <X> inverseJoinImplementor(
        prop: ImmutableProp,
        joinType: JoinType,
        order: Long
    ): TableImplementor<X>

    fun <X> inverseJoinImplementor(prop: TypedProp.Association<*, *>): TableImplementor<X>

    fun <X> inverseJoinImplementor(
        prop: TypedProp.Association<*, *>,
        joinType: JoinType
    ): TableImplementor<X>

    fun <X> weakJoinImplementor(
        weakJoinType: Class<out WeakJoin<*, *>>,
        joinType: JoinType
    ): TableImplementor<X>

    fun <X> weakJoinImplementor(
        targetTableType: Class<out Table<*>>,
        joinType: JoinType,
        weakJoinLambda: WeakJoin<*, *>
    ): TableImplementor<X>

    fun <X> weakJoinImplementor(
        handle: WeakJoinHandle,
        joinType: JoinType,
        order: Long
    ): TableImplementor<X>

    fun <X : BaseTable> weakJoinImplementor(
        targetBaseTable: X,
        handle: WeakJoinHandle,
        joinType: JoinType
    ): X

    fun joinFetchImplementor(
        prop: ImmutableProp,
        baseTableOwner: BaseTableOwner?
    ): TableImplementor<*>

    val baseTableOwner: BaseTableOwner?

    fun baseTableOwner(baseTableOwner: BaseTableOwner?): TableImplementor<E>

    val discriminatorPredicate: Predicate?
        get() {
            if (parent != null) {
                return null
            }
            val type = immutableType
            val inheritanceInfo = type.inheritanceInfo
            if (inheritanceInfo == null || inheritanceInfo.rootType === type) {
                return null
            }
            val concreteTypes = inheritanceInfo.getConcreteTypes(type)
            if (concreteTypes.isEmpty()) {
                throw ExecutionException(
                    "Cannot query inheritance entity type \"" +
                        type +
                        "\" because it is abstract and has no instantiable type"
                )
            }
            return DiscriminatorPredicate(
                this,
                inheritanceInfo.discriminatorProp,
                DiscriminatorPredicate.values(inheritanceInfo, type)
            )
        }

    fun instanceOf(targetType: ImmutableType): Predicate {
        val type = immutableType
        if (!type.isAssignableFrom(targetType)) {
            throw IllegalArgumentException(
                "The type \"" +
                    targetType +
                    "\" is not a derived type of \"" +
                    type +
                    "\""
            )
        }
        return discriminatorPredicate(targetType)
    }

    fun exactType(targetType: ImmutableType): Predicate {
        val type = immutableType
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo == null || !type.isAssignableFrom(targetType)) {
            throw IllegalArgumentException(
                "The type \"" +
                    targetType +
                    "\" is not a derived type of \"" +
                    type +
                    "\""
            )
        }
        if (!targetType.isInstantiable) {
            throw ExecutionException(
                "Cannot check whether table \"" +
                    this +
                    "\" is exact type \"" +
                    targetType +
                    "\" because it is abstract"
            )
        }
        val value = inheritanceInfo.getDiscriminatorValue(targetType)
            ?: throw ExecutionException(
                "Cannot check whether table \"" +
                    this +
                    "\" is exact type \"" +
                    targetType +
                    "\" because it has no discriminator value"
            )
        return DiscriminatorPredicate(
            this,
            inheritanceInfo.discriminatorProp,
            value
        )
    }

    fun discriminatorPredicate(targetType: ImmutableType): Predicate {
        val type = immutableType
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo == null || !type.isAssignableFrom(targetType)) {
            throw IllegalArgumentException(
                "The type \"" +
                    targetType +
                    "\" is not a derived type of \"" +
                    type +
                    "\""
            )
        }
        val concreteTypes = inheritanceInfo.getConcreteTypes(targetType)
        if (concreteTypes.isEmpty()) {
            throw ExecutionException(
                "Cannot check whether table \"" +
                    this +
                    "\" is instance of \"" +
                    targetType +
                    "\" because it is abstract and has no instantiable type"
            )
        }
        return DiscriminatorPredicate(
            this,
            inheritanceInfo.discriminatorProp,
            DiscriminatorPredicate.values(inheritanceInfo, targetType)
        )
    }

    val polymorphicDiscriminatorProp: ImmutableProp?
        get() {
            if (parent != null) {
                return null
            }
            val type = immutableType
            val inheritanceInfo = type.inheritanceInfo ?: return null
            val concreteTypes = inheritanceInfo.getConcreteTypes(type)
            if (concreteTypes.isEmpty()) {
                throw ExecutionException(
                    "Cannot query inheritance entity type \"" +
                        type +
                        "\" because it is abstract and has no instantiable type"
                )
            }
            if (concreteTypes.size == 1 && concreteTypes.iterator().next() === type) {
                return null
            }
            return inheritanceInfo.discriminatorProp
        }

    fun isJoinedTypeBranchRoot(): Boolean {
        val type = immutableType
        val inheritanceInfo = type.inheritanceInfo
        return inheritanceInfo != null &&
            inheritanceInfo.strategy == InheritanceType.JOINED &&
            inheritanceInfo.rootType !== type
    }

    fun joinedTypeMainTableType(): ImmutableType? {
        if (isTreated) {
            return null
        }
        val type = immutableType
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo == null ||
            inheritanceInfo.strategy != InheritanceType.JOINED ||
            inheritanceInfo.rootType === type
        ) {
            return null
        }
        return if (parent == null) inheritanceInfo.rootType else type
    }

    fun joinedTypeTableType(prop: ImmutableProp?): ImmutableType? {
        val mainType = joinedTypeMainTableType()
        if (mainType == null || prop == null) {
            return null
        }
        val type = immutableType
        val inheritanceInfo = type.inheritanceInfo!!
        return if (prop.isId || prop.toOriginal().isId) {
            mainType
        } else {
            inheritanceInfo.getTableTypeForProp(prop, type)
        }
    }

    fun joinedTypeAdditionalTableType(prop: ImmutableProp?): ImmutableType? {
        val mainType = joinedTypeMainTableType()
        val stageType = joinedTypeTableType(prop)
        return if (stageType !== mainType) stageType else null
    }

    fun isRootTableProp(prop: ImmutableProp): Boolean {
        val inheritanceInfo = immutableType.inheritanceInfo ?: return true
        val type = immutableType
        if (inheritanceInfo.rootType === type) {
            return true
        }
        return inheritanceInfo.isPropAvailableInTable(prop.toOriginal(), inheritanceInfo.rootType)
    }

    fun setHasBaseTable()

    enum class RenderMode {
        NORMAL,
        FROM_ONLY,
        WHERE_ONLY,
        DEEPER_JOIN_ONLY
    }

    companion object {

        @JvmStatic
        fun joinedTypeBranchAlias(builder: SqlBuilder, table: TableImplementor<*>): String =
            builder.alias(table.realTableForRender(builder)) + "_sub"

        @JvmStatic
        fun joinedTypeStageAlias(
            builder: SqlBuilder,
            table: TableImplementor<*>,
            stageType: ImmutableType
        ): String {
            val type = table.immutableType
            val mainType = table.joinedTypeMainTableType()
            if (stageType === mainType) {
                return builder.alias(table.realTableForRender(builder))
            }
            if (table.parent == null && stageType === type) {
                return joinedTypeBranchAlias(builder, table)
            }
            val alias = builder.alias(table.realTableForRender(builder))
            return alias +
                (if (alias.endsWith("_")) "_" else "__") +
                stageType.javaClass.simpleName.lowercase(Locale.ROOT)
        }

        @JvmStatic
        fun isJoinedTypeBranchTableRendered(
            builder: AbstractSqlBuilder<*>,
            table: TableImplementor<*>,
            stageType: ImmutableType
        ): Boolean {
            val queryRenderContext = builder.queryRenderContext
            if (queryRenderContext != null) {
                return stageType === table.joinedTypeMainTableType() ||
                    queryRenderContext.isJoinedTypeBranchTableRequired(table, stageType)
            }
            val astContext = builder.astContext ?: return false
            return (stageType === table.immutableType &&
                astContext.isJoinedTypeBranchTableRendered(table)) ||
                astContext.getJoinedTypeStageTypes(table).contains(stageType)
        }

        /**
         * Resolves the alias of an additional physical JOINED-inheritance stage when
         * a join source foreign key does not live in the source table's main stage.
         *
         * @return the physical stage alias, or `null` when the main table alias
         * should be used.
         */
        @JvmStatic
        fun joinedTypeBranchForeignKeyAlias(
            builder: AbstractSqlBuilder<*>,
            table: TableImplementor<*>
        ): String? {
            if (table.isInverse) {
                return null
            }
            return joinedTypeBranchForeignKeyAlias(builder, table.parent, table.joinProp)
        }

        /**
         * The variant of [joinedTypeBranchForeignKeyAlias] for call sites where
         * the join source and the join property are already known and the
         * inverse case is excluded by the caller.
         */
        @JvmStatic
        fun joinedTypeBranchForeignKeyAlias(
            builder: AbstractSqlBuilder<*>,
            parent: TableImplementor<*>?,
            joinProp: ImmutableProp?
        ): String? {
            val astContext = builder.astContext ?: return null
            if (parent == null ||
                joinProp == null ||
                astContext.isJoinedTypeBranchUpdateTarget(parent)
            ) {
                return null
            }
            val stageType = parent.joinedTypeAdditionalTableType(joinProp)
            if (stageType == null ||
                !isJoinedTypeBranchTableRendered(builder, parent, stageType)
            ) {
                return null
            }
            return joinedTypeStageAlias(builder.assertSimple(), parent, stageType)
        }

        @JvmStatic
        fun create(
            statement: AbstractMutableStatementImpl?,
            immutableType: ImmutableType
        ): TableImplementor<*> {
            if (immutableType is AssociationType) {
                if (statement == null) {
                    throw AssertionError("Internal bug: Bad constructor arguments for TableImpl")
                }
                return AssociationTableImpl<Any, TableEx<Any>, Any, TableEx<Any>>(
                    statement,
                    immutableType
                )
            }
            return TableImpl<Any>(
                statement,
                immutableType,
                null,
                -1,
                false,
                null,
                null,
                JoinType.INNER,
                false
            )
        }
    }
}
