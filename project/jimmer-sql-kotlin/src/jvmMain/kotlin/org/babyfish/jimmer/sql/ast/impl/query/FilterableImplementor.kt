package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.query.ConfigurableSubQuery
import org.babyfish.jimmer.sql.ast.query.Filterable
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.query.SubQueryProvider
import org.babyfish.jimmer.sql.ast.table.AssociationTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import java.util.function.BiConsumer
import java.util.function.BiFunction
import java.util.function.Function

interface FilterableImplementor : Filterable, SubQueryProvider {

    fun <T : Table<*>, R> createSubQuery(
        tableType: Class<T>,
        block: BiFunction<MutableSubQuery, T, ConfigurableSubQuery<R>>
    ): ConfigurableSubQuery<R> =
        Queries.createSubQuery(this, tableType, block)

    fun <T : Table<*>> createWildSubQuery(
        tableType: Class<T>,
        block: BiConsumer<MutableSubQuery, T>
    ): MutableSubQuery =
        Queries.createWildSubQuery(this, tableType, block)

    fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>, R> createAssociationSubQuery(
        sourceTableType: Class<ST>,
        targetTableGetter: Function<ST, TT>,
        block: BiFunction<MutableSubQuery, AssociationTable<SE, ST, TE, TT>, ConfigurableSubQuery<R>>
    ): ConfigurableSubQuery<R> =
        Queries.createAssociationSubQuery(this, sourceTableType, targetTableGetter, block)

    fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>, R> createAssociationWildSubQuery(
        sourceTableType: Class<ST>,
        targetTableGetter: Function<ST, TT>,
        block: BiConsumer<MutableSubQuery, AssociationTable<SE, ST, TE, TT>>
    ): MutableSubQuery =
        Queries.createAssociationWildSubQuery<SE, ST, TE, TT, Any>(this, sourceTableType, targetTableGetter, block)
}
