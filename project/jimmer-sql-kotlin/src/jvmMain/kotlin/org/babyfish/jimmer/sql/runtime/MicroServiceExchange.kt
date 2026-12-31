package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.fetcher.Fetcher

interface MicroServiceExchange {

    fun withJsonCodec(codec: JsonCodec): MicroServiceExchange = this

    @Throws(Exception::class)
    fun findByIds(
        microServiceName: String,
        ids: Collection<*>,
        fetcher: Fetcher<*>,
    ): List<ImmutableSpi>

    @Throws(Exception::class)
    fun findByAssociatedIds(
        microServiceName: String,
        prop: ImmutableProp,
        targetIds: Collection<*>,
        fetcher: Fetcher<*>,
    ): List<Tuple2<Any?, ImmutableSpi>>
}
