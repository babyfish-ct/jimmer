package org.babyfish.jimmer.sql.kt.ast.mutation

import org.babyfish.jimmer.View
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.reflect.KClass

interface KBatchEntitySaveCommand<E: Any> {

    fun execute(): KBatchSaveResult<E>

    fun execute(fetcher: Fetcher<E>?): KBatchSaveResult<E>

    fun <V: View<E>> execute(viewType: KClass<V>): KBatchSaveResult.View<E, V>

    fun execute(con: SqlConnection?): KBatchSaveResult<E>

    fun execute(con: SqlConnection?, fetcher: Fetcher<E>?): KBatchSaveResult<E>

    fun <V: View<E>> execute(con: SqlConnection?, viewType: KClass<V>): KBatchSaveResult.View<E, V>
}