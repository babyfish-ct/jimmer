package org.babyfish.jimmer.sql.collection

import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.runtime.ListDraft

class MutableIdViewList<E, ID> : AbstractIdViewList<E, ID> {

    @Suppress("UNCHECKED_CAST")
    constructor(
        entityType: ImmutableType,
        entityList: List<@JvmSuppressWildcards E>?
    ) : super(
        entityType,
        if (entityList is ListDraft<*>) {
            entityList as List<E>
        } else {
            throw IllegalArgumentException("base list of mutable id view list must be list draft")
        }
    )

    override fun subList(fromIndex: Int, toIndex: Int): MutableList<ID> =
        IdViewList(entityType, entityList)

    override fun iterator(): MutableIterator<ID> =
        Itr(this, (entityList as MutableList<E>).listIterator(0))

    override fun listIterator(): MutableListIterator<ID> =
        Itr(this, (entityList as MutableList<E>).listIterator(0))

    override fun listIterator(index: Int): MutableListIterator<ID> =
        Itr(this, (entityList as MutableList<E>).listIterator(index))

    @java.lang.Deprecated
    override fun add(element: ID): Boolean =
        (entityList as MutableList<E>).add(toEntity(element))

    @java.lang.Deprecated
    override fun add(index: Int, element: ID) {
        (entityList as MutableList<E>).add(index, toEntity(element))
    }

    @java.lang.Deprecated
    override fun addAll(elements: Collection<ID>): Boolean =
        (entityList as MutableList<E>).addAll(toEntities(elements))

    @java.lang.Deprecated
    override fun addAll(index: Int, elements: Collection<ID>): Boolean =
        (entityList as MutableList<E>).addAll(index, toEntities(elements))

    @java.lang.Deprecated
    override fun clear() {
        (entityList as MutableList<E>).clear()
    }

    @java.lang.Deprecated
    override fun remove(element: ID): Boolean {
        val itr = (entityList as MutableList<E>).iterator()
        while (itr.hasNext()) {
            val entity = itr.next()
            if (toId(entity)!!.equals(element)) {
                itr.remove()
                return true
            }
        }
        return false
    }

    @java.lang.Deprecated
    override fun removeAt(index: Int): ID =
        toId((entityList as MutableList<E>).removeAt(index))

    @java.lang.Deprecated
    override fun removeAll(elements: Collection<ID>): Boolean {
        var removed = false
        val itr = (entityList as MutableList<E>).iterator()
        while (itr.hasNext()) {
            val entity = itr.next()
            if (elements.contains(toId(entity))) {
                itr.remove()
                removed = true
            }
        }
        return removed
    }

    @java.lang.Deprecated
    override fun retainAll(elements: Collection<ID>): Boolean {
        var removed = false
        val itr = (entityList as MutableList<E>).iterator()
        while (itr.hasNext()) {
            val entity = itr.next()
            if (!elements.contains(toId(entity))) {
                itr.remove()
                removed = true
            }
        }
        return removed
    }

    @java.lang.Deprecated
    override fun set(index: Int, element: ID): ID =
        toId((entityList as MutableList<E>).set(index, toEntity(element)))

    @Suppress("UNCHECKED_CAST")
    private fun toEntity(id: ID): E =
        Internal.produce(entityType, null, DraftConsumer<Any> { draft ->
            (draft as DraftSpi).__set(idPropId, id)
        }) as E

    private fun toEntities(ids: Collection<ID>): Collection<E> {
        if (ids.isEmpty()) {
            return emptyList()
        }
        val entities = ArrayList<E>(ids.size)
        for (id in ids) {
            entities.add(toEntity(id))
        }
        return entities
    }

    internal open class Itr<E, ID>(
        owner: AbstractIdViewList<E, ID>,
        itr: MutableListIterator<E>
    ) : AbstractIdViewList.Itr<E, ID>(owner, itr) {

        @java.lang.Deprecated
        open override fun remove() {
            itr.remove()
        }

        @java.lang.Deprecated
        open override fun set(element: ID) {
            itr.set((owner as MutableIdViewList<E, ID>).toEntity(element))
        }

        @java.lang.Deprecated
        open override fun add(element: ID) {
            itr.add((owner as MutableIdViewList<E, ID>).toEntity(element))
        }
    }
}
