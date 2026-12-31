package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.DraftConsumerUncheckedException
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.db.DbResultSet

internal class DynamicEmbeddedReader(
    private val type: ImmutableType,
    private val props: List<ImmutableProp>,
    private val readers: List<Reader<*>>,
    private val shownPropIds: List<PropId>?,
    private val hiddenPropIds: List<PropId>?
) : Reader<Any?> {

    override fun skip(ctx: Reader.Context) {
        readers.forEach { reader -> reader.skip(ctx) }
    }

    override fun read(rs: DbResultSet, ctx: Reader.Context): Any? {
        val factory = type.draftFactory
            ?: throw IllegalStateException("The type \"$type\" does not have a draft factory")
        val spi = factory(ctx.draftContext(), null) as DraftSpi
        var hasNoNull = false
        var hasRequiredNull = false
        try {
            val size = readers.size
            for (i in 0 until size) {
                val value = readers[i].read(rs, ctx)
                if (hasRequiredNull) {
                    continue
                }
                val prop = props[i]
                if (value == null) {
                    if (prop.isNullable) {
                        spi.__set(prop.id, null)
                    } else {
                        hasRequiredNull = true
                    }
                } else {
                    spi.__set(prop.id, value)
                    hasNoNull = true
                }
            }
        } catch (ex: Throwable) {
            throw DraftConsumerUncheckedException.rethrow(ex)
        }
        if (shownPropIds != null) {
            for (propId in shownPropIds) {
                spi.__show(propId, true)
            }
        }
        if (hiddenPropIds != null) {
            for (propId in hiddenPropIds) {
                spi.__show(propId, false)
            }
        }
        return if (hasNoNull && !hasRequiredNull) ctx.resolve(spi) else null
    }

    override fun toString(): String =
        "DynamicEmbeddedReader{type=$type, propIds=$props, rReaders=$readers}"
}
