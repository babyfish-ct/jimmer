package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.compat.platformClassMatches
import org.babyfish.jimmer.meta.immutablePropReturnClass
import org.babyfish.jimmer.compat.platformClassOf

interface CacheTracker {

    fun addInvalidateListener(listener: InvalidationListener?)

    fun removeInvalidateListener(listener: InvalidationListener?)

    fun addReconnectListener(listener: ReconnectListener?)

    fun removeReconnectListener(listener: ReconnectListener?)

    fun firer(): Firer

    fun publisher(): Publisher

    fun interface InvalidationListener {
        fun onInvalidate(event: InvalidateEvent)
    }

    interface ReconnectListener {
        fun onReconnect()
    }

    interface Firer {

        fun invalidate(event: InvalidateEvent)

        fun reconnect()
    }

    interface Publisher {

        fun invalidate(event: InvalidateEvent)
    }

    open class InvalidateEvent {

        private val _type: ImmutableType

        private val _prop: ImmutableProp?

        private val _ids: Collection<*>

        constructor(type: ImmutableType, ids: Collection<*>) {
            val expectedIdType = immutablePropReturnClass(type.idProp)
            for (id in ids) {
                if (id == null || !platformClassMatches(expectedIdType, platformClassOf(id::class))) {
                    throw IllegalArgumentException(
                        "The type of id \"" +
                            id +
                            "\" does not match the id property \"" +
                            type.idProp +
                            "\""
                    )
                }
            }
            _type = type
            _prop = null
            _ids = ids
        }

        constructor(prop: ImmutableProp, ids: Collection<*>) {
            val type = prop.declaringType
            val idProp = type.idProp
            val expectedIdType = immutablePropReturnClass(idProp)
            for (id in ids) {
                if (id == null || !platformClassMatches(expectedIdType, platformClassOf(id::class))) {
                    throw IllegalArgumentException(
                        "The id \"" +
                            id +
                            "\" does not match the id property \"" +
                            idProp +
                            "\" of declaring type"
                    )
                }
            }
            _type = type
            _prop = prop
            _ids = ids
        }

        val type: ImmutableType
            get() = _type

        val prop: ImmutableProp?
            get() = _prop

        val ids: Collection<*>
            get() = _ids

        override fun toString(): String {
            val builder = StringBuilder()
            if (_prop != null) {
                builder.append(_prop)
            } else {
                builder.append(_type)
            }
            builder.append('[')
            var addComma = false
            for (id in _ids) {
                if (addComma) {
                    builder.append(", ")
                } else {
                    addComma = true
                }
                builder.append(id)
            }
            builder.append(']')
            return builder.toString()
        }
    }
}
