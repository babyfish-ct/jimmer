package org.babyfish.jimmer.sql.collection

import org.babyfish.jimmer.meta.ImmutableType

class IdViewList<E, ID>(
    entityType: ImmutableType,
    entityList: List<@JvmSuppressWildcards E>
) : AbstractIdViewList<E, ID>(entityType, entityList) {

    override fun subList(fromIndex: Int, toIndex: Int): MutableList<ID> =
        IdViewList(entityType, entityList)

    override fun iterator(): MutableIterator<ID> =
        Itr(this, (entityList as MutableList<E>).listIterator(0))

    override fun listIterator(): MutableListIterator<ID> =
        Itr(this, (entityList as MutableList<E>).listIterator(0))

    override fun listIterator(index: Int): MutableListIterator<ID> =
        Itr(this, (entityList as MutableList<E>).listIterator(index))

    @java.lang.Deprecated
    override fun add(element: ID): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @java.lang.Deprecated
    override fun add(index: Int, element: ID) {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @java.lang.Deprecated
    override fun addAll(elements: Collection<ID>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @java.lang.Deprecated
    override fun addAll(index: Int, elements: Collection<ID>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @java.lang.Deprecated
    override fun clear() {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @java.lang.Deprecated
    override fun remove(element: ID): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @java.lang.Deprecated
    override fun removeAt(index: Int): ID {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @java.lang.Deprecated
    override fun removeAll(elements: Collection<ID>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @java.lang.Deprecated
    override fun retainAll(elements: Collection<ID>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @java.lang.Deprecated
    override fun set(index: Int, element: ID): ID {
        throw UnsupportedOperationException("The current list is immutable")
    }

    internal open class Itr<E, ID>(
        owner: AbstractIdViewList<E, ID>,
        itr: MutableListIterator<E>
    ) : AbstractIdViewList.Itr<E, ID>(owner, itr) {

        @java.lang.Deprecated
        open override fun remove() {
            throw UnsupportedOperationException("The current list is immutable")
        }

        @java.lang.Deprecated
        open override fun set(element: ID) {
            throw UnsupportedOperationException("The current list is immutable")
        }

        @java.lang.Deprecated
        open override fun add(element: ID) {
            throw UnsupportedOperationException("The current list is immutable")
        }
    }
}
