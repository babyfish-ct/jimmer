package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.table.FetcherSelectionImpl
import org.babyfish.jimmer.sql.ast.impl.table.TableSelection
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.KTable
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.impl.FetcherSelection
import org.babyfish.jimmer.sql.runtime.JdbcOptions
import org.babyfish.jimmer.sql.runtime.TupleCreator
import java.util.Collections

class TypedQueryData private constructor(
    @JvmField val selections: List<Selection<*>>,
    @JvmField val tupleCreator: TupleCreator<*>?,
    @JvmField val oldSelections: List<Selection<*>>?,
    @JvmField val oldTupleCreator: TupleCreator<*>?,
    @JvmField val distinct: Boolean,
    @JvmField val limit: Int,
    @JvmField val offset: Long,
    @JvmField val withoutSortingAndPaging: Boolean,
    @JvmField val reverseSorting: Boolean,
    @JvmField val reverseSortOptimizationEnabled: Boolean?,
    @JvmField val forUpdate: ForUpdate?,
    @JvmField val hint: String?,
    @JvmField val jdbcOptions: JdbcOptions
) {

    private var _idOnlyExpression: PropExpressionImplementor<*>? = null

    private var idOnlyExpressionResolved: Boolean = false

    constructor(
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<*>?
    ) : this(
        processSelections(selections),
        tupleCreator,
        null,
        null,
        false,
        Int.MAX_VALUE,
        0L,
        false,
        false,
        null,
        null,
        null,
        JdbcOptions.EMPTY
    )

    constructor(
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        jdbcOptions: JdbcOptions
    ) : this(
        processSelections(selections),
        tupleCreator,
        null,
        null,
        false,
        Int.MAX_VALUE,
        0L,
        false,
        false,
        null,
        null,
        null,
        jdbcOptions
    )

    fun reselect(
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<*>?
    ): TypedQueryData {
        return TypedQueryData(
            processSelections(selections),
            tupleCreator,
            this.selections,
            this.tupleCreator,
            distinct,
            limit,
            offset,
            withoutSortingAndPaging,
            reverseSorting,
            reverseSortOptimizationEnabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    fun hasVirtualPredicate(): Boolean {
        return hasVirtualPredicate(selections) || oldSelections != null && hasVirtualPredicate(oldSelections)
    }

    fun resolveVirtualPredicate(ctx: AstContext): TypedQueryData {
        val selections = ctx.resolveVirtualPredicates(this.selections)
        val oldSelections = this.oldSelections?.let { ctx.resolveVirtualPredicates(it) }
        if (selections === this.selections && oldSelections === this.oldSelections) {
            return this
        }
        return TypedQueryData(
            selections,
            tupleCreator,
            oldSelections,
            oldTupleCreator,
            distinct,
            limit,
            offset,
            withoutSortingAndPaging,
            reverseSorting,
            reverseSortOptimizationEnabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    fun distinct(): TypedQueryData {
        return TypedQueryData(
            selections,
            tupleCreator,
            oldSelections,
            oldTupleCreator,
            true,
            limit,
            offset,
            withoutSortingAndPaging,
            reverseSorting,
            reverseSortOptimizationEnabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    fun limit(limit: Int, offset: Long): TypedQueryData {
        return TypedQueryData(
            selections,
            tupleCreator,
            oldSelections,
            oldTupleCreator,
            distinct,
            limit,
            offset,
            withoutSortingAndPaging,
            reverseSorting,
            reverseSortOptimizationEnabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    fun withoutSortingAndPaging(): TypedQueryData {
        return TypedQueryData(
            selections,
            tupleCreator,
            oldSelections,
            oldTupleCreator,
            distinct,
            limit,
            offset,
            true,
            reverseSorting,
            reverseSortOptimizationEnabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    fun reverseSorting(): TypedQueryData {
        return TypedQueryData(
            selections,
            tupleCreator,
            oldSelections,
            oldTupleCreator,
            distinct,
            limit,
            offset,
            withoutSortingAndPaging,
            true,
            reverseSortOptimizationEnabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    fun reverseSortOptimizationEnabled(enabled: Boolean?): TypedQueryData {
        return TypedQueryData(
            selections,
            tupleCreator,
            oldSelections,
            oldTupleCreator,
            distinct,
            limit,
            offset,
            withoutSortingAndPaging,
            reverseSorting,
            enabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    fun forUpdate(forUpdate: ForUpdate?): TypedQueryData {
        return TypedQueryData(
            selections,
            tupleCreator,
            oldSelections,
            oldTupleCreator,
            distinct,
            limit,
            offset,
            withoutSortingAndPaging,
            reverseSorting,
            reverseSortOptimizationEnabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    fun hint(hint: String?): TypedQueryData {
        var hint = hint
        if (hint != null) {
            hint = hint.trim()
            if (hint.isEmpty()) {
                hint = null
            } else {
                if (!hint.startsWith("/*+")) {
                    hint = "/*+ $hint"
                }
                if (!hint.endsWith("*/")) {
                    hint = "$hint */"
                }
            }
        }
        return TypedQueryData(
            selections,
            tupleCreator,
            oldSelections,
            oldTupleCreator,
            distinct,
            limit,
            offset,
            withoutSortingAndPaging,
            reverseSorting,
            reverseSortOptimizationEnabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    fun jdbcOptions(jdbcOptions: JdbcOptions): TypedQueryData {
        return TypedQueryData(
            selections,
            tupleCreator,
            oldSelections,
            oldTupleCreator,
            distinct,
            limit,
            offset,
            withoutSortingAndPaging,
            reverseSorting,
            reverseSortOptimizationEnabled,
            forUpdate,
            hint,
            jdbcOptions
        )
    }

    val idOnlyExpression: PropExpressionImplementor<*>?
        get() {
            if (idOnlyExpressionResolved) {
                return _idOnlyExpression
            }
            val selections = this.selections
            if (selections.size == 1) {
                val selection = selections[0]
                var table: Table<*>? = null
                if (selection is FetcherSelection<*>) {
                    val fetcher = selection.fetcher
                    if (hasNonIdFieldOrTypeBranch(fetcher)) {
                        table = (selection as FetcherSelectionImpl<*>).table
                    }
                } else if (selection is Table<*>) {
                    table = selection
                } else if (selection is KTable<*>) {
                    table = selection.getImplementor()
                }
                if (table != null && table.immutableType.selectableProps.size > 1) {
                    _idOnlyExpression =
                        table.get<Any?>(table.immutableType.idProp!!) as PropExpressionImpl<*>
                }
            }
            idOnlyExpressionResolved = true
            return _idOnlyExpression
        }

    private companion object {

        private val TUPLE_PACKAGE = Tuple2::class.java.getPackage()

        private fun hasVirtualPredicate(selections: List<Selection<*>>): Boolean {
            for (selection in selections) {
                if (selection is Ast && selection.hasVirtualPredicate()) {
                    return true
                }
            }
            return false
        }

        private fun hasNonIdFieldOrTypeBranch(fetcher: Fetcher<*>): Boolean {
            if (fetcher.fieldMap.size > 1) {
                return true
            }
            return fetcher is org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor<*> &&
                fetcher.__getTypeBranchFetcherMap().isNotEmpty()
        }

        private fun processSelections(selections: List<Selection<*>>): List<Selection<*>> {
            for (selection in selections) {
                if (selection is ExpressionImplementor<*>) {
                    val type = selection.type
                    if (TUPLE_PACKAGE == type.getPackage()) {
                        throw IllegalArgumentException("Tuple expression cannot be selected")
                    }
                } else if (selection is TableSelection && selection.isRemote) {
                    throw IllegalArgumentException("Remote table cannot be selected")
                }
            }
            return Collections.unmodifiableList(selections)
        }
    }
}
