package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.Collections
import java.util.ConcurrentModificationException
import java.util.NoSuchElementException
import java.util.function.Predicate

class ShapedEntityMap<E>(
    private val sqlClient: JSqlClientImplementor?,
    private val keyMatcher: KeyMatcher?,
    private val propFilter: Predicate<ImmutableProp>?,
    mode: SaveMode,
    originalMode: SaveMode?,
    private val matchByKey: Boolean
) : SemNode<E>(0, null, null, mode, originalMode ?: mode, null, null, null), Iterable<Batch<E>> {

    constructor(
        sqlClient: JSqlClientImplementor,
        keyMatcher: KeyMatcher,
        propFilter: Predicate<ImmutableProp>?,
        mode: SaveMode,
        originalMode: SaveMode?
    ) : this(sqlClient, keyMatcher, propFilter, mode, originalMode, false)

    private var tab: Array<SemNode<E>?>? = null

    private var modCount: Int = 0

    init {
        before = this
        after = this
    }

    fun add(entity: E) {
        add(entity, false)
    }

    @Suppress("UNCHECKED_CAST")
    fun add(entity: E, excludeKeysProps: Boolean) {
        if (this === EMPTY) {
            throw UnsupportedOperationException("The empty shaped entity map is readonly")
        }
        val client = sqlClient!!
        val matcher = keyMatcher!!
        if (tab == null) {
            tab = arrayOfNulls<SemNode<E>>(CAPACITY)
        }
        val keyProps = matcher.matchedKeyProps(entity)
        var mergedPredicate: Predicate<ImmutableProp>? = propFilter
        if (excludeKeysProps) {
            val filter = propFilter
            if (filter == null) {
                mergedPredicate = Predicate<ImmutableProp> { prop ->
                    !keyProps.contains(prop)
                }
            } else {
                mergedPredicate = Predicate<ImmutableProp> { prop ->
                    filter.test(prop) && !keyProps.contains(prop)
                }
            }
        }
        val key = Shape.of(client, entity as ImmutableSpi, mergedPredicate)
        var h = key.hashCode()
        h = h xor (h ushr 16)
        val index = (CAPACITY - 1) and h
        val startNode = tab!![index]
        var node = startNode
        while (node != null) {
            if (node.hash == h && node.key == key) {
                (node.entities as MutableCollection<E>).add(entity)
                modCount++
                return
            }
            node = node.next
        }
        val idPropId = key.type.idProp.id
        val entities: MutableCollection<E>
        if ((entity as ImmutableSpi).__isLoaded(idPropId) && (!matchByKey || excludeKeysProps)) {
            entities = EntitySet<E>(arrayOf(idPropId))
        } else if (keyProps.isEmpty()) {
            entities = EntityList<E>()
        } else {
            var matchingProps: Collection<ImmutableProp> = keyProps
            val activeStateProp = MutationKeys.activeStateKeyProp(key.type)
            if (activeStateProp != null && (entity as ImmutableSpi).__isLoaded(activeStateProp.id)) {
                matchingProps = MutationKeys.matchingKeyProps(key.type, keyProps)
            }
            val keyPropIds = Array<PropId>(matchingProps.size) { i ->
                matchingProps.elementAt(i).id
            }
            entities = EntitySet<E>(keyPropIds)
        }
        entities.add(entity)
        val last = before!!
        val newNode = SemNode(h, key, entities, mode, originalMode, startNode, last, this)
        last.after = newNode
        before = newNode
        tab!![index] = newNode
        modCount++
    }

    fun isEmpty(): Boolean = after === this

    override fun iterator(): Iterator<Batch<E>> {
        if (after === this) {
            return Collections.emptyIterator()
        }
        return Itr()
    }

    override fun toString(): String {
        if (after === this) {
            return "{}"
        }
        val builder = StringBuilder("{")
        var addComma = false
        var n: SemNode<E>? = after
        while (n !== this) {
            if (addComma) {
                builder.append(", ")
            } else {
                addComma = true
            }
            builder.append(n!!.key).append(": ").append(n.entities)
            n = n.after
        }
        builder.append('}')
        return builder.toString()
    }

    private inner class Itr : Iterator<Batch<E>> {

        private val modCount: Int = this@ShapedEntityMap.modCount

        private var current: SemNode<E>? = after

        override fun hasNext(): Boolean {
            if (this@ShapedEntityMap.modCount != modCount) {
                throw ConcurrentModificationException()
            }
            return current !== this@ShapedEntityMap
        }

        override fun next(): Batch<E> {
            if (this@ShapedEntityMap.modCount != modCount) {
                throw ConcurrentModificationException()
            }
            val current = current!!
            if (current === this@ShapedEntityMap) {
                throw NoSuchElementException()
            }
            this.current = current.after
            return current
        }
    }

    companion object {

        private val EMPTY: ShapedEntityMap<Any?> =
            ShapedEntityMap(null, null, null, SaveMode.UPSERT, SaveMode.UPSERT, false)

        private const val CAPACITY = 8

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <E> empty(): ShapedEntityMap<E> = EMPTY as ShapedEntityMap<E>
    }
}

interface Batch<E> {

    fun shape(): Shape

    fun entities(): EntityCollection<E>

    fun mode(): SaveMode = SaveMode.UPSERT

    fun originalMode(): SaveMode = mode()

    companion object {

        @JvmStatic
        fun <E> of(shape: Shape, entities: EntitySet<E>): Batch<E> =
            object : Batch<E> {
                override fun shape(): Shape = shape

                override fun entities(): EntityCollection<E> = entities
            }

        @JvmStatic
        fun <E> of(base: Batch<E>, mode: SaveMode): Batch<E> {
            if (base.mode() == mode) {
                return base
            }
            return object : Batch<E> {
                override fun shape(): Shape = base.shape()

                override fun entities(): EntityCollection<E> = base.entities()

                override fun mode(): SaveMode = mode

                override fun toString(): String = base.toString()
            }
        }
    }
}

open class SemNode<E>(
    @JvmField val hash: Int,
    @JvmField val key: Shape?,
    @JvmField val entities: EntityCollection<E>?,
    @JvmField val mode: SaveMode,
    @JvmField val originalMode: SaveMode,
    @JvmField var next: SemNode<E>?,
    @JvmField var before: SemNode<E>?,
    @JvmField var after: SemNode<E>?
) : Batch<E> {

    override fun shape(): Shape = key!!

    override fun entities(): EntityCollection<E> = entities!!

    override fun mode(): SaveMode = mode

    override fun originalMode(): SaveMode = originalMode

    override fun toString(): String =
        "SemNode{" +
            "key=" + key +
            ", entities=" + entities +
            ", mode=" + mode +
            '}'
}
