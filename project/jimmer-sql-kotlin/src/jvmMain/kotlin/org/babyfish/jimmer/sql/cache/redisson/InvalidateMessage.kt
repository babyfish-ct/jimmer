package org.babyfish.jimmer.sql.cache.redisson

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.JsonTypeFactory
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import java.beans.ConstructorProperties
import java.io.Serializable
import java.util.UUID

class InvalidateMessage : Serializable {

    @JvmField
    var trackerId: UUID

    @JvmField
    var typeName: String

    @JvmField
    var propName: String?

    @JvmField
    var ids: Collection<*> = nullValue()

    @JvmField
    @Transient
    protected var type: ImmutableType? = null

    constructor(
        trackerId: UUID,
        event: CacheTracker.InvalidateEvent
    ) {
        this.trackerId = trackerId
        this.type = event.type
        this.typeName = event.type.toString()
        this.propName = event.prop?.name
        this.ids = event.ids
    }

    constructor(
        trackerId: UUID,
        typeName: String,
        propName: String?
    ) {
        this.trackerId = trackerId
        this.typeName = typeName
        this.propName = propName
    }

    @ConstructorProperties("trackerId", "typeName", "propName", "ids")
    constructor(
        trackerId: UUID,
        typeName: String,
        propName: String?,
        ids: Collection<*>
    ) : this(trackerId, typeName, propName) {
        val idClass = Classes.boxTypeOf(resolveType().idProp.elementClass)
        if (ids.all { idClass.isInstance(it) }) {
            this.ids = ids
        } else {
            try {
                this.ids = JsonCodec.jsonCodec().converter()
                    .convert<Collection<*>>(
                        ids,
                        JsonTypeFactory.constructListType(idClass)
                    )
            } catch (ex: Exception) {
                throw IllegalArgumentException("Cannot read cache IDs for $typeName", ex)
            }
        }
    }

    fun getTrackerId(): UUID = trackerId

    fun getTypeName(): String = typeName

    fun getPropName(): String? = propName

    fun getIds(): Collection<*> = ids

    internal fun resolveType(): ImmutableType {
        var type = this.type
        if (type == null) {
            val javaType: Class<*>
            try {
                javaType = Class.forName(
                    typeName,
                    true,
                    Thread.currentThread().contextClassLoader
                )
            } catch (e: ClassNotFoundException) {
                throw IllegalStateException(
                    "Cannot resolve the type name \"$typeName\""
                )
            }
            type = ImmutableType.get(javaType)
            this.type = type
        }
        return type ?: throw AssertionError("Internal bug")
    }

    fun toEvent(): CacheTracker.InvalidateEvent {
        val propName = this.propName
        if (propName != null) {
            val prop: ImmutableProp = resolveType().getProp(propName)
            return CacheTracker.InvalidateEvent(prop, ids)
        }
        return CacheTracker.InvalidateEvent(resolveType(), ids)
    }

    companion object {
        private const val serialVersionUID = -2287205502201925856L
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> nullValue(): T = null as T
