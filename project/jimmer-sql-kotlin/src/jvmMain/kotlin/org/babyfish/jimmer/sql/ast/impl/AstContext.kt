package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.associated.VirtualPredicate
import org.babyfish.jimmer.sql.ast.impl.associated.VirtualPredicateMergedResult
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableProxies
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.query.MergedBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.MutableStatementImplementor
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderMode
import org.babyfish.jimmer.sql.ast.impl.table.BaseTableImpl
import org.babyfish.jimmer.sql.ast.impl.table.JoinTypeMergeScope
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.RootTableResolver
import org.babyfish.jimmer.sql.ast.impl.table.TableAliasScope
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.impl.util.AbstractDataManager
import org.babyfish.jimmer.sql.ast.impl.util.AbstractIdentityDataManager
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.AbstractTypedTable
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.TableUsedState
import java.util.Collections
import java.util.HashSet
import java.util.IdentityHashMap
import java.util.LinkedHashSet

open class AstContext(
    val sqlClient: JSqlClientImplementor,
    private val queryRenderMode: QueryRenderMode
) : AbstractIdentityDataManager<RealTable, TableUsedState>(), RootTableResolver {

    private var statementFrame: StatementFrame? = null

    private var joinTypeMergeFrame: JoinTypeMergeFrame? = null

    private var baseTableRenderFrame: BaseTableRenderFrame? = null

    private var joinedTypeBranchUpdateFrame: JoinedTypeBranchUpdateFrame? = null

    private var joinedTypeBranchTableFrame: JoinedTypeBranchTableFrame? = null

    private var joinedTypeStageTableMap: MutableMap<TableImplementor<*>, MutableSet<ImmutableType>>? = null

    private var _modCount: Int = 0

    private var _tableAliasScope: TableAliasScope? = null

    private var visitingRecursiveMergedQueries: MutableSet<MergedBaseQueryImpl<*>>? = null

    private var mutationExpressionFrame: MutationExpressionFrame? = null

    constructor(sqlClient: JSqlClientImplementor) : this(sqlClient, QueryRenderMode.NORMAL)

    val tableAliasScope: TableAliasScope?
        get() = _tableAliasScope

    val statement: AbstractMutableStatementImpl
        get() = statementFrame!!.statement

    val joinTypeMergeScope: JoinTypeMergeScope?
        get() = joinTypeMergeFrame?.scope

    val renderedRealBaseTable: RealTable
        get() {
            val frame = baseTableRenderFrame
            if (frame != null && frame.realTable != null) {
                return frame.realTable
            }
            throw IllegalStateException("No rendered real base table")
        }

    val isQueryWithoutSortingAndPaging: Boolean
        get() = queryRenderMode == QueryRenderMode.WITHOUT_SORTING_AND_PAGING ||
            queryRenderMode == QueryRenderMode.WITHOUT_NESTED_BASE_TABLE_SORTING_AND_PAGING &&
            baseTableRenderFrame != null

    override fun createValue(key: RealTable): TableUsedState =
        TableUsedState.ID_ONLY

    fun useTableId(table: RealTable) {
        getOrCreateValue(table)
    }

    fun useTable(table: RealTable) {
        putValue(table, TableUsedState.USED)
    }

    fun getTableUsedState(table: RealTable): TableUsedState =
        getValue(table) ?: TableUsedState.NONE

    fun beginTableAliasScope(expectedTableCount: Int): TableAliasScope {
        val scope = TableAliasScope(expectedTableCount)
        _tableAliasScope = scope
        return scope
    }

    fun beginTableAliasScope(expectedTableCount: Int, sequence: Int): TableAliasScope {
        val scope = TableAliasScope(expectedTableCount, sequence)
        _tableAliasScope = scope
        return scope
    }

    fun pushStatement(statement: AbstractMutableStatementImpl) {
        statementFrame = StatementFrame(statement, statementFrame)
    }

    fun popStatement() {
        statementFrame = statementFrame!!.parent
    }

    fun pushMutationExpressionMap(map: Map<*, *>) {
        mutationExpressionFrame = MutationExpressionFrame(map, mutationExpressionFrame)
    }

    fun popMutationExpressionMap() {
        mutationExpressionFrame = mutationExpressionFrame!!.parent
    }

    fun getMutationExpressionReplacement(expression: Any?): Any? {
        var frame = mutationExpressionFrame
        while (frame != null) {
            val replacement = frame.map[expression]
            if (replacement != null) {
                return replacement
            }
            frame = frame.parent
        }
        return null
    }

    fun pushRenderedBaseTable(realBaseTable: RealTable?) {
        baseTableRenderFrame = BaseTableRenderFrame(
            baseTableRenderFrame,
            realBaseTable
        )
    }

    fun popRenderedBaseTable() {
        baseTableRenderFrame = baseTableRenderFrame!!.parent
    }

    fun pushJoinedTypeBranchUpdate(
        table: TableImplementor<*>,
        stageType: ImmutableType,
        rootAlias: String?,
        stageAliasMap: Map<ImmutableType, String>
    ) {
        joinedTypeBranchUpdateFrame = JoinedTypeBranchUpdateFrame(
            joinedTypeBranchUpdateFrame,
            table,
            stageType,
            rootAlias,
            stageAliasMap
        )
    }

    fun popJoinedTypeBranchUpdate() {
        joinedTypeBranchUpdateFrame = joinedTypeBranchUpdateFrame!!.parent
    }

    fun isJoinedTypeBranchUpdateTarget(table: TableImplementor<*>): Boolean {
        var frame = joinedTypeBranchUpdateFrame
        while (frame != null) {
            if (frame.table === table && frame.stageType === table.immutableType) {
                return true
            }
            frame = frame.parent
        }
        return false
    }

    fun isJoinedTypeBranchUpdateTargetStage(table: TableImplementor<*>, prop: ImmutableProp): Boolean {
        var frame = joinedTypeBranchUpdateFrame
        while (frame != null) {
            if (frame.table === table) {
                val stageType = table.immutableType
                    .inheritanceInfo!!
                    .getTableTypeForProp(prop, table.immutableType)
                return stageType === frame.stageType
            }
            frame = frame.parent
        }
        return false
    }

    fun getJoinedTypeBranchUpdateRootAlias(table: TableImplementor<*>): String? {
        var frame = joinedTypeBranchUpdateFrame
        while (frame != null) {
            if (frame.table === table) {
                return frame.rootAlias
            }
            frame = frame.parent
        }
        return null
    }

    fun getJoinedTypeBranchUpdateAlias(table: TableImplementor<*>, prop: ImmutableProp): String? {
        var frame = joinedTypeBranchUpdateFrame
        while (frame != null) {
            if (frame.table === table) {
                val stageType = table.immutableType
                    .inheritanceInfo!!
                    .getTableTypeForProp(prop, table.immutableType)
                if (stageType === frame.stageType) {
                    return null
                }
                return frame.stageAliasMap[stageType]
            }
            frame = frame.parent
        }
        return null
    }

    fun getJoinedTypeBranchUpdateStageAliasMap(table: TableImplementor<*>): Map<ImmutableType, String>? {
        var frame = joinedTypeBranchUpdateFrame
        while (frame != null) {
            if (frame.table === table) {
                return frame.stageAliasMap
            }
            frame = frame.parent
        }
        return null
    }

    fun pushJoinedTypeBranchTable(table: TableImplementor<*>) {
        joinedTypeBranchTableFrame = JoinedTypeBranchTableFrame(
            joinedTypeBranchTableFrame,
            table
        )
    }

    fun popJoinedTypeBranchTable() {
        joinedTypeBranchTableFrame = joinedTypeBranchTableFrame!!.parent
    }

    fun isJoinedTypeBranchTableRendered(table: TableImplementor<*>): Boolean {
        var frame = joinedTypeBranchTableFrame
        while (frame != null) {
            if (frame.table === table) {
                return true
            }
            frame = frame.parent
        }
        return false
    }

    /**
     * Registers an additional JOINED-inheritance stage table that must be joined
     * to an associated table when a mutation statement is rendered without
     * query analysis.
     */
    fun useJoinedTypeStageTable(table: TableImplementor<*>, stageType: ImmutableType) {
        var map = joinedTypeStageTableMap
        if (map == null) {
            map = IdentityHashMap()
            joinedTypeStageTableMap = map
        }
        map.computeIfAbsent(table) { LinkedHashSet() }.add(stageType)
    }

    fun getJoinedTypeStageTypes(table: TableImplementor<*>): Set<ImmutableType> {
        val map = joinedTypeStageTableMap ?: return Collections.emptySet()
        val stageTypes = map[table]
        return stageTypes ?: Collections.emptySet()
    }

    @Suppress("UNCHECKED_CAST")
    override fun <E> resolveRootTable(table: Table<E>): TableImplementor<E> {
        if (table is TableImplementor<*>) {
            return table as TableImplementor<E>
        }
        var tableImplementor = (table as TableProxy<E>).__unwrap()
        if (tableImplementor != null) {
            return tableImplementor
        }
        var frame = statementFrame
        while (frame != null) {
            val statement = frame.statement
            val stmtTable = statement.getTable<TableLike<*>>()
            val stmtTableImplementor = statement.tableLikeImplementor
            val baseTableOwner = BaseTableOwner.of(table)
            if (stmtTableImplementor is BaseTableImplementor) {
                val resolved = resolve(
                    statement,
                    stmtTableImplementor.toSymbol(),
                    table
                )
                if (resolved != null) {
                    return resolved.baseTableOwner(baseTableOwner) as TableImplementor<E>
                }
            } else if (baseTableOwner != null && baseTableOwner.baseTable.parent != null) {
                val resolved = resolve(statement, baseTableOwner.baseTable, table)
                if (resolved != null) {
                    return resolved.baseTableOwner(baseTableOwner) as TableImplementor<E>
                }
            } else if (AbstractTypedTable.__refEquals(stmtTable, table)) {
                tableImplementor = statement.tableLikeImplementor as TableImplementor<E>
                return tableImplementor.baseTableOwner(baseTableOwner)
            }
            frame = frame.parent
        }
        val tableProxy = table as TableProxy<E>
        if (tableProxy.__parent() != null) {
            throw IllegalArgumentException(
                "\"" +
                    AstContext::class.java.name +
                    ".resolveRootTable\" only does not accept non-root table, you can use \"" +
                    TableProxies::class.java.name +
                    ".resolve\""
            )
        }
        throw IllegalArgumentException("Cannot resolve the root table $table")
    }

    private fun resolve(
        statement: AbstractMutableStatementImpl,
        rootBaseTableSymbol: BaseTableSymbol,
        table: Table<*>
    ): TableImplementor<*>? {
        val resolved = rootBaseTableSymbol.query.resolveRootTable(table)
        if (resolved != null) {
            return resolved
        }
        if (table !is TableProxy<*>) {
            return null
        }
        val baseTableOwner = table.__baseTableOwner() ?: return null
        val baseTableImplementor = resolveBaseTable(statement, baseTableOwner.baseTable) ?: return null
        return baseTableImplementor.query.resolveRootTable(table)
    }

    fun resolveBaseTable(baseTable: BaseTableSymbol): BaseTableImplementor? {
        var frame = statementFrame
        while (frame != null) {
            val baseTableImplementor = resolveBaseTable(frame.statement, baseTable)
            if (baseTableImplementor != null) {
                return baseTableImplementor
            }
            frame = frame.parent
        }
        return null
    }

    fun resolveBaseTableOwner(baseTableOwner: BaseTableOwner?): BaseTableOwner? {
        if (baseTableOwner == null) {
            return null
        }
        val baseTable = resolveBaseTable(baseTableOwner.baseTable)
        return if (baseTable != null) BaseTableOwner(baseTable, baseTableOwner.index) else baseTableOwner
    }

    private fun resolveBaseTable(
        statement: AbstractMutableStatementImpl,
        baseTable: BaseTableSymbol
    ): BaseTableImplementor? {
        val parent = baseTable.parent
        if (parent == null) {
            val implementor = statement.tableLikeImplementor
            if (implementor is BaseTableImplementor) {
                if (implementor.query === baseTable.query &&
                    implementor.isCte == baseTable.isCte
                ) {
                    return implementor
                }
            }
            return null
        }
        val parentImplementor: TableLikeImplementor<*>? =
            if (parent is BaseTableSymbol) {
                resolveBaseTable(statement, parent)
            } else {
                resolveTable(statement, parent as Table<*>)
            }
        if (parentImplementor == null) {
            return null
        }
        val recursive = baseTable.recursive
        val recursiveImplementor = if (recursive != null) {
            resolveBaseTable(recursive)
        } else {
            null
        }
        return BaseTableImpl.of(baseTable, parentImplementor, recursiveImplementor)
    }

    private fun resolveTable(
        statement: AbstractMutableStatementImpl,
        table: Table<*>
    ): TableImplementor<*>? {
        val stmtTable = statement.getTable<TableLike<*>>()
        val stmtTableImplementor = statement.tableLikeImplementor
        if (stmtTableImplementor is BaseTableImplementor) {
            val resolved = resolve(
                statement,
                stmtTableImplementor.toSymbol(),
                table
            )
            if (resolved != null) {
                return resolved
            }
        }
        val baseTableOwner = BaseTableOwner.of(table)
        if (baseTableOwner != null && baseTableOwner.baseTable.parent != null) {
            val resolved = resolve(statement, baseTableOwner.baseTable, table)
            if (resolved != null) {
                return resolved.baseTableOwner(baseTableOwner)
            }
        }
        return if (AbstractTypedTable.__refEquals(stmtTable, table)) {
            stmtTableImplementor as TableImplementor<*>
        } else {
            null
        }
    }

    fun pushJoinTypeMergeScope(scope: JoinTypeMergeScope) {
        joinTypeMergeFrame = JoinTypeMergeFrame(scope, joinTypeMergeFrame)
    }

    fun popJoinTypeMergeScope() {
        joinTypeMergeFrame = joinTypeMergeFrame!!.parent
    }

    fun pushVirtualPredicateContext(op: VirtualPredicate.Op) {
        statementFrame!!.pushVpf(op)
    }

    fun popVirtualPredicateContext() {
        statementFrame!!.popVpf()
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> resolveVirtualPredicate(expression: T): T {
        if (expression == null) {
            return null as T
        }
        val unwrapped = Unwrapped.of(expression)
        if (unwrapped.value is VirtualPredicate) {
            val resolved = statementFrame!!.peekVpf().add(unwrapped.value) as T?
            return (unwrapped.wrapAgain(resolved) as T?) as T
        }
        if (expression is Ast && expression.hasVirtualPredicate()) {
            return (expression.resolveVirtualPredicate(this) as T?) as T
        }
        if (expression is MutableStatementImplementor && expression.hasVirtualPredicate()) {
            expression.resolveVirtualPredicate(this)
            return expression
        }
        return expression
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> resolveVirtualPredicates(expressions: List<@JvmSuppressWildcards T>): List<T> {
        var changed = false
        for (expression in expressions) {
            if (expression is Ast && expression.hasVirtualPredicate()) {
                changed = true
                break
            }
        }
        if (!changed) {
            return expressions
        }
        val newExpressions = ArrayList<T>(expressions.size)
        for (expression in expressions) {
            val newExpression = resolveVirtualPredicate(expression)
            if (newExpression != null) {
                newExpressions.add(newExpression)
            }
        }
        VirtualPredicateMergedResult.removeEmptyResult(newExpressions)
        return newExpressions
    }

    fun resolveVirtualPredicates(predicates: Array<Predicate>): Array<Predicate> {
        var changed = false
        for (predicate in predicates) {
            if ((predicate as Ast).hasVirtualPredicate()) {
                changed = true
                break
            }
        }
        if (!changed) {
            return predicates
        }
        val newPredicates = ArrayList<Predicate>(predicates.size)
        for (predicate in predicates) {
            val newPredicate = resolveVirtualPredicate(predicate)
            if (newPredicate != null) {
                newPredicates.add(newPredicate)
            }
        }
        VirtualPredicateMergedResult.removeEmptyResult(newPredicates)
        return newPredicates.toTypedArray()
    }

    fun modCount(): Int = _modCount

    fun visitRecursiveQuery(query: MergedBaseQueryImpl<*>, runnable: Runnable) {
        if (!query.isRecursive()) {
            runnable.run()
            return
        }
        var set = visitingRecursiveMergedQueries
        if (set == null) {
            set = HashSet()
            visitingRecursiveMergedQueries = set
        }
        if (set.add(query)) {
            try {
                runnable.run()
            } finally {
                set.remove(query)
            }
        }
    }

    override fun toString(): String {
        val builder = StringBuilder()
        var addSp = false
        var frame = statementFrame
        while (frame != null) {
            if (addSp) {
                builder.append("->")
            } else {
                addSp = true
            }
            builder.append(frame.statement)
            frame = frame.parent
        }
        return builder.toString()
    }

    private class Unwrapped<T>(
        val value: T,
        private val wrapper: PredicateWrapper?
    ) {

        fun wrapAgain(value: T?): T? {
            val wrapper = this.wrapper
            if (wrapper != null && value != null) {
                return wrapper.wrap(value as Any) as T
            }
            return value
        }

        companion object {

            @Suppress("UNCHECKED_CAST")
            fun <T> of(value: T): Unwrapped<T> {
                if (value !is PredicateWrapper) {
                    return Unwrapped(value, null)
                }
                return Unwrapped(value.unwrap() as T, value)
            }
        }
    }

    private inner class StatementFrame(
        val statement: AbstractMutableStatementImpl,
        val parent: StatementFrame?
    ) {

        val usingBaseQuery: Boolean

        private var vpFrame: VirtualPredicateFrame? = null

        init {
            val usingBaseQuery: Boolean
            if (parent != null && parent.usingBaseQuery) {
                usingBaseQuery = true
            } else {
                val tableLikeImplementor = statement.tableLikeImplementor
                usingBaseQuery = tableLikeImplementor != null &&
                    TableUtils.hasBaseTable(tableLikeImplementor)
            }
            this.usingBaseQuery = usingBaseQuery
        }

        fun peekVpf(): VirtualPredicateFrame {
            var vpFrame = this.vpFrame
            if (vpFrame == null) {
                vpFrame = VirtualPredicateFrame(VirtualPredicate.Op.AND, null)
                this.vpFrame = vpFrame
            }
            return vpFrame
        }

        fun pushVpf(op: VirtualPredicate.Op) {
            vpFrame = VirtualPredicateFrame(op, peekVpf())
        }

        fun popVpf() {
            vpFrame = vpFrame!!.parent
        }
    }

    private inner class VirtualPredicateFrame(
        private val op: VirtualPredicate.Op,
        val parent: VirtualPredicateFrame?
    ) : AbstractDataManager<VirtualPredicate, VirtualPredicateMergedResult>() {

        override fun hashCode(key: VirtualPredicate): Int =
            System.identityHashCode(key.getTableImplementor(this@AstContext)) xor key.getSubKey().hashCode()

        override fun equals(key1: VirtualPredicate, key2: VirtualPredicate): Boolean =
            key1.getSubKey() == key2.getSubKey() &&
                key1.getTableImplementor(this@AstContext) === key2.getTableImplementor(this@AstContext)

        fun add(virtualPredicate: VirtualPredicate): Predicate? {
            var result = getValue(virtualPredicate)
            if (result != null) {
                result.merge(virtualPredicate)
                return null
            }
            result = VirtualPredicateMergedResult(this@AstContext.statement, op)
            putValue(virtualPredicate, result)
            result.merge(virtualPredicate)
            this@AstContext._modCount++
            return result
        }
    }

    private class JoinTypeMergeFrame(
        val scope: JoinTypeMergeScope,
        val parent: JoinTypeMergeFrame?
    )

    private class BaseTableRenderFrame(
        val parent: BaseTableRenderFrame?,
        val realTable: RealTable?
    ) {

        override fun toString(): String =
            "BaseTableRenderFrame{" +
                "parent=" + parent +
                ", realTable=" + realTable +
                '}'
    }

    private class JoinedTypeBranchUpdateFrame(
        val parent: JoinedTypeBranchUpdateFrame?,
        val table: TableImplementor<*>,
        val stageType: ImmutableType,
        val rootAlias: String?,
        val stageAliasMap: Map<ImmutableType, String>
    )

    private class MutationExpressionFrame(
        val map: Map<*, *>,
        val parent: MutationExpressionFrame?
    )

    private class JoinedTypeBranchTableFrame(
        val parent: JoinedTypeBranchTableFrame?,
        val table: TableImplementor<*>
    )
}
