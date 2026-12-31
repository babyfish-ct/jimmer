package org.babyfish.jimmer.sql.collection

import org.babyfish.jimmer.meta.ImmutableType

class IdViewList<E, ID>(
    entityType: ImmutableType,
    entityList: List<E>
) : AbstractIdViewList<E, ID>(entityType, entityList) {

    override fun subList(fromIndex: Int, toIndex: Int): MutableList<ID> =
        IdViewList(entityType, entityList.subList(fromIndex, toIndex))

    override fun iterator(): MutableIterator<ID> =
        Itr(this, (entityList as MutableList<E>).listIterator(0))

    override fun listIterator(): MutableListIterator<ID> =
        Itr(this, (entityList as MutableList<E>).listIterator(0))

    override fun listIterator(index: Int): MutableListIterator<ID> =
        Itr(this, (entityList as MutableList<E>).listIterator(index))

    @Deprecated("Unsupported operation")
    override fun add(element: ID): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    override fun add(index: Int, element: ID) {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    override fun addAll(elements: Collection<ID>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    override fun addAll(index: Int, elements: Collection<ID>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    override fun clear() {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    override fun remove(element: ID): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    override fun removeAt(index: Int): ID {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    override fun removeAll(elements: Collection<ID>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    override fun retainAll(elements: Collection<ID>): Boolean {
        throw UnsupportedOperationException("The current list is immutable")
    }

    @Deprecated("Unsupported operation")
    override fun set(index: Int, element: ID): ID {
        throw UnsupportedOperationException("The current list is immutable")
    }

    internal open class Itr<E, ID>(
        owner: AbstractIdViewList<E, ID>,
        itr: MutableListIterator<E>
    ) : AbstractIdViewList.Itr<E, ID>(owner, itr) {

        @Deprecated("Unsupported operation")
        open override fun remove() {
            throw UnsupportedOperationException("The current list is immutable")
        }

        @Deprecated("Unsupported operation")
        open override fun set(element: ID) {
            throw UnsupportedOperationException("The current list is immutable")
        }

        @Deprecated("Unsupported operation")
        open override fun add(element: ID) {
            throw UnsupportedOperationException("The current list is immutable")
        }
    }
}
