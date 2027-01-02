package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.TupleCreator
import java.sql.Connection
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.LinkedHashMap
import java.util.function.Function
import java.util.function.IntFunction
import java.util.function.Supplier

class FetcherUtil private constructor() {

    companion object {

        @JvmStatic
        fun <T> withoutFetcherContext(supplier: Supplier<T>): T =
            FetcherContext.withoutContext(supplier)

        private fun visitFetchColumns(
            sqlClient: JSqlClientImplementor,
            selections: List<@JvmSuppressWildcards Selection<*>>,
            block: IntFunction<Boolean>
        ) {
            for (i in selections.indices) {
                val selection = selections[i]
                if (selection is FetcherSelection<*>) {
                    val fetcher = selection.fetcher
                    if (requiresPostFetch(sqlClient, fetcher) ||
                        selection.converter != null
                    ) {
                        if (block.apply(i) == true) {
                            break
                        }
                    }
                }
            }
        }

        @JvmStatic
        fun hasFetchColumns(
            sqlClient: JSqlClientImplementor,
            selections: List<@JvmSuppressWildcards Selection<*>>
        ): Boolean {
            val hasRef = booleanArrayOf(false)
            visitFetchColumns(sqlClient, selections) {
                hasRef[0] = true
                true
            }
            return hasRef[0]
        }

        @JvmStatic
        fun hasPostFetchColumns(
            sqlClient: JSqlClientImplementor,
            selections: List<@JvmSuppressWildcards Selection<*>>
        ): Boolean {
            for (selection in selections) {
                if (selection is FetcherSelection<*>) {
                    val fetcher = selection.fetcher
                    if (requiresPostFetch(sqlClient, fetcher)) {
                        return true
                    }
                }
            }
            return false
        }

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun convert(
            selections: List<@JvmSuppressWildcards Selection<*>>,
            tupleCreator: TupleCreator<*>?,
            row: Any?
        ): Any? {
            var indexValueMap: MutableMap<Int, Any?>? = null
            for (i in selections.indices) {
                val selection = selections[i]
                if (selection is FetcherSelection<*>) {
                    val converter = selection.converter as Function<Any?, Any?>?
                    if (converter != null) {
                        if (indexValueMap == null) {
                            indexValueMap = HashMap()
                        }
                        val value = ColumnAccessors.get(row, i, tupleCreator)
                        indexValueMap[i] = if (value != null) converter.apply(value) else null
                    }
                }
            }
            return if (indexValueMap != null) {
                ColumnAccessors.set(row, indexValueMap, tupleCreator)
            } else {
                row
            }
        }

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun fetch(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            selections: List<@JvmSuppressWildcards Selection<*>>,
            tupleCreator: TupleCreator<*>?,
            rows: List<*>
        ) {
            if (rows.isEmpty()) {
                return
            }
            val columnMap = LinkedHashMap<Int, MutableList<Any?>>()
            visitFetchColumns(sqlClient, selections) { i ->
                columnMap[i] = ArrayList<Any?>()
                false
            }
            if (columnMap.isEmpty()) {
                return
            }
            for (row in rows) {
                for (e in columnMap.entries) {
                    val columnIndex = e.key
                    val columnValues = e.value
                    columnValues.add(ColumnAccessors.get(row, columnIndex, tupleCreator))
                }
            }
            for (e in columnMap.entries) {
                val columnIndex = e.key
                val selection = selections[columnIndex] as FetcherSelection<*>
                e.setValue(
                    fetchColumn(
                        sqlClient,
                        con,
                        selection.path,
                        selection.fetcher,
                        selection.converter as Function<Any?, Any?>?,
                        e.value
                    )
                )
            }
            val indexValueMap = HashMap<Int, Any?>()
            val itr = rows.listIterator() as MutableListIterator<Any?>
            var rowIndex = 0
            while (itr.hasNext()) {
                for (e in columnMap.entries) {
                    val colIndex = e.key
                    val value = e.value[rowIndex]
                    indexValueMap[colIndex] = value
                }
                itr.set(ColumnAccessors.set(itr.next(), indexValueMap, tupleCreator))
                rowIndex++
            }
        }

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <E> fetch(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            fetcher: Fetcher<*>,
            converter: Function<*, E>?,
            entities: MutableList<E>
        ) {
            val fetchedList = fetchColumn(
                sqlClient,
                con,
                null,
                fetcher,
                converter as Function<Any?, Any?>?,
                entities as MutableList<Any?>
            )
            if ((fetchedList as Any) !== (entities as Any)) {
                Collections.copy(entities, fetchedList as List<E>)
            }
        }

        private fun fetchColumn(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            path: FetchPath?,
            fetcher: Fetcher<*>,
            converter: Function<Any?, Any?>?,
            fetchedList: MutableList<Any?>
        ): MutableList<Any?> {
            var list = fetchedList
            if (requiresPostFetch(sqlClient, fetcher)) {
                list = produceList(sqlClient, con, path, fetcher, list) as MutableList<Any?>
            }
            if (converter != null) {
                val convertedList = ArrayList<Any?>(list.size)
                for (fetched in list) {
                    convertedList.add(if (fetched != null) converter.apply(fetched) else null)
                }
                return convertedList
            }
            return list
        }

        private fun fetch(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            path: FetchPath?,
            fetcher: Fetcher<*>,
            drafts: List<DraftSpi?>
        ) {
            FetcherContext.using(sqlClient, con) { ctx, isRoot ->
                ctx.addAll(path, fetcher, drafts)
                if (isRoot) {
                    ctx.execute()
                }
            }
        }

        @Suppress("UNCHECKED_CAST")
        private fun produceList(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            path: FetchPath?,
            fetcher: Fetcher<*>,
            fetchedList: List<Any?>
        ): List<Any?> =
            Internal.produceList(
                fetchedList,
                Function<Any, ImmutableType> { fetched ->
                    (fetched as ImmutableSpi).__type()
                },
                DraftConsumer<List<Draft>> { values ->
                    fetch(
                        sqlClient,
                        con,
                        path,
                        fetcher,
                        values as List<DraftSpi?>
                    )
                },
                null
            )

        @JvmStatic
        fun requiresPostFetch(
            sqlClient: JSqlClientImplementor,
            fetcher: Fetcher<*>
        ): Boolean = requiresPostFetch(sqlClient, fetcher, 0)

        private fun requiresPostFetch(
            sqlClient: JSqlClientImplementor,
            fetcher: Fetcher<*>,
            joinFetchDepth: Int
        ): Boolean {
            if (hasReferenceFilter(fetcher.immutableType, sqlClient)) {
                return true
            }
            if (fetcher is FetcherImplementor<*> && fetcher.__isSimpleFetcher()) {
                return false
            }
            for (field in fetcher.fieldMap.values) {
                if (field.isSimpleField) {
                    continue
                }
                if (joinFetchDepth < sqlClient.maxJoinFetchDepth &&
                    JoinFetchFieldVisitor.isJoinField(field, sqlClient) &&
                    !requiresPostFetch(sqlClient, field.childFetcher!!, joinFetchDepth + 1)
                ) {
                    continue
                }
                if (!field.prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                    return true
                }
            }
            if (fetcher is FetcherImplementor<*>) {
                for (typeBranchFetcher in fetcher.__getTypeBranchFetcherMap().values) {
                    if (requiresPostFetch(sqlClient, typeBranchFetcher, joinFetchDepth)) {
                        return true
                    }
                }
            }
            return false
        }

        private fun hasReferenceFilter(
            type: ImmutableType,
            sqlClient: JSqlClientImplementor
        ): Boolean {
            for (prop in type.selectableReferenceProps.values) {
                if (sqlClient.filters.getTargetFilter(prop) != null) {
                    return true
                }
            }
            return false
        }
    }
}
