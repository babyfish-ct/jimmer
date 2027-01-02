package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.immutablePropIsColumnDefinition
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.fetcher.Field
import kotlin.jvm.JvmStatic

open class FetchingCache {

    private val map = mutableMapOf<FieldKey, MutableMap<Any?, Any?>>()

    fun createKey(field: Field, owner: ImmutableSpi): Any? {
        val prop = field.prop
        if (immutablePropIsColumnDefinition(prop)) {
            val fk = Ids.idOf(owner.__get(prop.id) as ImmutableSpi?)
            val ctx = if (owner is DraftSpi) owner.__draftContext() else null
            return ForeignKey(fk, ctx)
        }
        return Ids.idOf(owner)
    }

    fun get(field: Field, key: Any?): Any? {
        val subMap = map[FieldKey(field)]
        if (subMap == null) {
            return null
        }
        val value = subMap[key]
        return if (value !== NULL) value else null
    }

    fun put(field: Field, key: Any?, value: Any?) {
        val subMap = map.getOrPut(FieldKey(field)) { mutableMapOf<Any?, Any?>() }
        subMap[key] = if (value != null) value else NULL
    }

    private class FieldKey(field: Field) {

        private val field: Field = field.resolveRecursion()

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            other as FieldKey
            return field == other.field
        }

        override fun hashCode(): Int = field.hashCode()

        override fun toString(): String = "FieldKey{field=$field}"
    }

    private class ForeignKey(private val raw: Any?, private val ctx: DraftContext?) {

        override fun hashCode(): Int = (raw?.hashCode() ?: 0) * 31 + (ctx?.hashCode() ?: 0)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            other as ForeignKey
            return raw == other.raw && ctx === other.ctx
        }

        override fun toString(): String = "ForeignKey{raw=${raw}ctx=${ctx}}"
    }

    companion object {

        private val NULL = Any()

        @JvmStatic
        fun unwrap(value: Any?): Any? = if (value === NULL) null else value
    }
}
