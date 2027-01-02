package org.babyfish.jimmer.sql.loader.graphql.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection

internal open class BatchCommand<S, T>(
    private val sqlClient: JSqlClientImplementor,
    private val con: Connection?,
    private val prop: ImmutableProp,
    private val filter: FieldFilter<Table<ImmutableSpi>>?,
    private val sources: Collection<ImmutableSpi>,
    private val defaultValue: T?
) : Executable<Map<S, T>> {

    override fun execute(con: Connection?): Map<S, T> =
        sqlClient.connectionManager.execute(con ?: this.con) { executeImpl(it) }

    @Suppress("UNCHECKED_CAST")
    private fun executeImpl(con: Connection): Map<S, T> {
        var resultMap: Map<S, T> = DataLoader(
            sqlClient,
            con,
            prop,
            filter
        ).load(sources) as Map<S, T>
        if (defaultValue == null || resultMap.size == sources.size) {
            return resultMap
        }
        if (resultMap !is HashMap<*, *>) {
            resultMap = LinkedHashMap(resultMap)
        }
        val mutable = resultMap as MutableMap<S, T>
        for (source in sources) {
            mutable.putIfAbsent(source as S, defaultValue as T)
        }
        return resultMap
    }
}
