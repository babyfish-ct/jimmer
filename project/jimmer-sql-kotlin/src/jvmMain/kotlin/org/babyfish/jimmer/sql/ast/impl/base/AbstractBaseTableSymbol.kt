package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.query.ConfigurableBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.TypedBaseQueryImplementor
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinHandle
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionLayout
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import java.util.ArrayList
import java.util.Collections
import java.util.Objects

abstract class AbstractBaseTableSymbol(
    private val queryImpl: TypedBaseQueryImplementor<*>,
    selections: List<Selection<*>>,
    override val selectionLayout: BaseTableSelectionLayout?,
    protected val kind: BaseTableKind,
    override val baseTableFactory: BaseTableFactory<*, *>?,
    override val parent: TableLike<*>?,
    override val weakJoinHandle: WeakJoinHandle?,
    override val joinType: JoinType,
    override val recursive: BaseTableSymbol?
) : BaseTableSymbol {

    override val selections: List<Selection<*>> = wrapSelections(selections, this)

    protected constructor(
        query: TypedBaseQueryImplementor<*>,
        selections: List<Selection<*>>,
        selectionLayout: BaseTableSelectionLayout?,
        kind: BaseTableKind,
        baseTableFactory: BaseTableFactory<*, *>?
    ) : this(
        query,
        selections,
        selectionLayout,
        kind,
        baseTableFactory,
        null,
        null,
        JoinType.INNER,
        null
    )

    protected constructor(
        base: BaseTableSymbol,
        parent: TableLike<*>?,
        handle: WeakJoinHandle?,
        joinType: JoinType,
        recursive: BaseTableSymbol?
    ) : this(
        base.query,
        base.selections,
        base.selectionLayout,
        if (base.isRecursiveCte) {
            BaseTableKind.RECURSIVE_CTE
        } else if (base.isCte) {
            BaseTableKind.CTE
        } else {
            BaseTableKind.DERIVED
        },
        base.baseTableFactory,
        Objects.requireNonNull(parent, "parent cannot be null"),
        Objects.requireNonNull(handle, "handle cannot be null"),
        joinType,
        recursive
    )

    override val query: ConfigurableBaseQueryImpl<*>
        get() = queryImpl.firstConfigurableQuery()

    override val isCte: Boolean
        get() = kind != BaseTableKind.DERIVED

    override val isRecursiveCte: Boolean
        get() = kind == BaseTableKind.RECURSIVE_CTE

    abstract fun query(query: TypedBaseQueryImplementor<*>): AbstractBaseTableSymbol

    protected fun suffix(): String =
        when (kind) {
            BaseTableKind.RECURSIVE_CTE -> "(RecursiveCTE)"
            BaseTableKind.CTE -> "(CTE)"
            else -> ""
        }

    companion object {

        @JvmStatic
        fun wrapSelections(
            selections: List<Selection<*>>,
            baseTable: BaseTable
        ): List<Selection<*>> {
            val size = selections.size
            val wrappedSelections = ArrayList<Selection<*>>(size)
            for (i in 0 until size) {
                val wrappedSelection = BaseTableSelections.of(
                    selections[i],
                    baseTable,
                    i
                )
                wrappedSelections.add(wrappedSelection)
            }
            return Collections.unmodifiableList(wrappedSelections)
        }

        @JvmStatic
        fun <T : TableLike<*>> validateCte(baseTable: T, cte: Boolean): T {
            val symbol = BaseTableProxies.resolve(baseTable) as BaseTableSymbol
            if (symbol.isCte != cte) {
                throw IllegalStateException(
                    "BaseQuery does not support calling " +
                        "`asBaseTable`/`asCteBaseTable` " +
                        "multiple times with different parameters."
                )
            }
            return baseTable
        }
    }
}
