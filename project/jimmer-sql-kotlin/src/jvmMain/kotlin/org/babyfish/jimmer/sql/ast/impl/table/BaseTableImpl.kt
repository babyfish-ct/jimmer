package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.query.ConfigurableBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.MergedBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.TypedBaseQueryImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.util.AbstractDataManager
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

class BaseTableImpl private constructor(
    private val symbol: BaseTableSymbol,
    override val parent: TableLikeImplementor<*>?,
    override val recursive: BaseTableImplementor?
) : AbstractDataManager<BaseTableImpl.Key, BaseTableImpl>(), BaseTableImplementor {

    override val order: Long = parent?.size?.toLong() ?: 0L

    private var rootSymbol: BaseTableSymbol? = null

    // Only uses when parent is null
    private var rootRealTable: RealTable? = null

    override val size: Int
        get() = size()

    override val weakJoinHandle: WeakJoinHandle?
        get() = symbol.weakJoinHandle

    override val selections: List<Selection<*>>
        get() = symbol.selections

    override val joinType: JoinType
        get() = symbol.joinType

    override val query: TypedBaseQueryImplementor<*>
        get() = symbol.query

    override fun toSymbol(): BaseTableSymbol = symbol

    override val isCte: Boolean
        get() = toSymbol().isCte

    override val isRecursiveCte: Boolean
        get() = toSymbol().isRecursiveCte

    override fun realTable(scope: JoinTypeMergeScope?): RealTable {
        val p = parent
        if (p == null) {
            var rrt = rootRealTable
            if (rrt == null) {
                rrt = RealTableImpl(this)
                rootRealTable = rrt
            }
            return rrt
        }
        val parentRealTable = p.realTable(scope) as RealTableImpl
        return parentRealTable.child(scope, this)
    }

    override fun accept(visitor: AstVisitor) {
        visitor.visitTableReference(realTable(visitor.astContext), null, false)
        actualQuery(symbol).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql(" from ")
        realTable(builder.assertSimple().astContext!!).renderTo(builder, false)
    }

    fun renderBaseQueryCore(builder: AbstractSqlBuilder<*>) {
        actualQuery(symbol).renderTo(builder)
    }

    override val statement: AbstractMutableStatementImpl
        get() = getRootSymbol().query.mutableQuery

    private fun getRootSymbol(): BaseTableSymbol {
        var rs = rootSymbol
        if (rs == null) {
            rs = createRootSymbol()
            rootSymbol = rs
        }
        return rs
    }

    private fun createRootSymbol(): BaseTableSymbol {
        val p = parent
        if (p is BaseTableImpl) {
            return p.createRootSymbol()
        }
        return symbol
    }

    private fun getChild(key: Key): BaseTableImpl? = getValue(key)

    private fun putChild(key: Key, child: BaseTableImpl) {
        putValue(key, child)
    }

    override fun toString(): String {
        val builder = StringBuilder()
        builder.append("BaseTableImpl")
        toString(true, true, builder)
        return builder.toString()
    }

    private fun toString(up: Boolean, down: Boolean, builder: StringBuilder) {
        builder.append("{")
        builder.append("symbol=").append(symbol)
        val p = parent
        if (up && p != null) {
            builder.append(",parent=")
            if (p is BaseTableImpl) {
                p.toString(true, false, builder)
            } else {
                builder.append(p)
            }
        }
        if (down && !isEmpty()) {
            builder.append(",children=[")
            var addComma = false
            for (child in this) {
                if (addComma) {
                    builder.append(",")
                } else {
                    addComma = true
                }
                child.toString(false, true, builder)
            }
            builder.append(']')
        }
        builder.append("}")
    }

    override fun hasBaseTable(): Boolean = true

    class Key(
        val handle: WeakJoinHandle?,
        val joinType: JoinType
    ) {

        override fun equals(other: Any?): Boolean {
            if (other == null || javaClass != other.javaClass) return false
            other as Key
            return handle!!.equals(other.handle) && joinType == other.joinType
        }

        override fun hashCode(): Int {
            var result = handle!!.hashCode()
            result = 31 * result + joinType.hashCode()
            return result
        }

        override fun toString(): String =
            "Key{handle=$handle, joinType=$joinType}"
    }

    companion object {

        @JvmStatic
        fun of(
            symbol: BaseTableSymbol,
            parent: TableLikeImplementor<*>?,
            recursive: BaseTableImplementor?
        ): BaseTableImplementor {
            if (parent == null) {
                return BaseTableImpl(symbol, null, null)
            }
            if (parent is TableImplementor<*>) {
                parent.setHasBaseTable()
            }
            val child: BaseTableImpl
            if (parent is BaseTableImplementor) {
                val parentImpl = parent as BaseTableImpl
                val key = Key(symbol.weakJoinHandle, symbol.joinType)
                child = parentImpl.getChild(key) ?: BaseTableImpl(
                    symbol,
                    parentImpl,
                    recursive
                ).also { parentImpl.putChild(key, it) }
            } else {
                val parentImpl = parent as TableImpl<*>
                parentImpl.setHasBaseTable()
                child = parentImpl.computedIfAbsent(
                    TableImpl.Key("", symbol.joinType, symbol.weakJoinHandle, false)
                ) {
                    BaseTableImpl(symbol, parent, recursive)
                }
            }
            return child
        }

        private fun actualQuery(symbol: BaseTableSymbol): TypedBaseQueryImplementor<*> {
            val query = symbol.query
            val mergedBy = MergedBaseQueryImpl.from(query)
            return mergedBy ?: query
        }
    }
}
