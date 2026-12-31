package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.fetcher.Field
import java.util.HashMap
import java.util.Objects

open class FetchingCache {

    private val map = HashMap<FieldKey, MutableMap<Any?, Any?>>()

    fun createKey(field: Field, owner: ImmutableSpi): Any? {
        val prop = field.prop
        if (prop.isColumnDefinition) {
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
        val subMap = map.getOrPut(FieldKey(field)) { HashMap<Any?, Any?>() }
        subMap[key] = if (value != null) value else NULL
    }

    private class FieldKey(field: Field) {

        private val field: Field = field.resolveRecursion()

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as FieldKey
            return field == other.field
        }

        override fun hashCode(): Int = field.hashCode()

        override fun toString(): String = "FieldKey{field=$field}"
    }

    private class ForeignKey(private val raw: Any?, private val ctx: DraftContext?) {

        override fun hashCode(): Int = Objects.hash(raw, ctx)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as ForeignKey
            return Objects.equals(raw, other.raw) && ctx === other.ctx
        }

        override fun toString(): String = "ForeignKey{raw=${raw}ctx=${ctx}}"
    }

    companion object {

        private val NULL = Any()

        @JvmStatic
        fun unwrap(value: Any?): Any? = if (value === NULL) null else value
    }
}
