package org.babyfish.jimmer.sql.ast.mutation

import java.util.Collections
import java.util.Objects
import java.util.function.Function

open class BatchSaveResult<E : Any>(
    affectedRowMap: Map<@JvmSuppressWildcards AffectedTable, @JvmSuppressWildcards Int>,
    items: List<@JvmSuppressWildcards Item<E>>
) : AbstractMutationResult(affectedRowMap) {

    open val items: List<@JvmSuppressWildcards Item<E>> = Collections.unmodifiableList(items)

    override fun hashCode(): Int =
        Objects.hash(affectedRowCountMap, items)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val that = other as BatchSaveResult<*>
        return affectedRowCountMap == that.affectedRowCountMap &&
            items == that.items
    }

    override fun toString(): String =
        "BatchSaveResult{" +
            "totalAffectedRowCount=" + totalAffectedRowCount +
            ", affectedRowCountMap=" + affectedRowCountMap +
            ", items=" + items +
            '}'

    open fun <V : org.babyfish.jimmer.View<E>> toView(
        converter: Function<E, V>
    ): View<E, V> {
        val viewItems = ArrayList<View.ViewItem<E, V>>(items.size)
        for (item in items) {
            val viewItem = View.ViewItem(
                item.originalEntity,
                item.modifiedEntity,
                item.isAccepted,
                converter.apply(item.modifiedEntity)
            )
            viewItems.add(viewItem)
        }
        return View(affectedRowCountMap, viewItems)
    }

    open class Item<E : Any>(
        override val originalEntity: E,
        override val modifiedEntity: E,
        override val isAccepted: Boolean
    ) : MutationResultItem<E> {

        constructor(originalEntity: E, modifiedEntity: E) :
            this(originalEntity, modifiedEntity, true)

        override fun toString(): String =
            "Item{" +
                "originalEntity=" + originalEntity +
                ", modifiedEntity=" + modifiedEntity +
                ", accepted=" + isAccepted +
                '}'
    }

    open class View<E : Any, V : org.babyfish.jimmer.View<E>> @Suppress("UNCHECKED_CAST") constructor(
        affectedRowMap: Map<@JvmSuppressWildcards AffectedTable, @JvmSuppressWildcards Int>,
        items: List<@JvmSuppressWildcards ViewItem<E, V>>
    ) : BatchSaveResult<E>(affectedRowMap, items as List<Item<E>>) {

        @Suppress("UNCHECKED_CAST")
        open val viewItems: List<ViewItem<E, V>>
            get() = items as List<ViewItem<E, V>>

        override fun toString(): String =
            "BatchSaveResult.View{" +
                ", affectedRowCountMap=" + affectedRowCountMap +
                ", totalAffectedRowCount=" + totalAffectedRowCount +
                ", items=" + items +
                '}'

        open class ViewItem<E : Any, V>(
            originalEntity: E,
            modifiedEntity: E,
            accepted: Boolean,
            open val modifiedView: V
        ) : Item<E>(originalEntity, modifiedEntity, accepted) {

            constructor(originalEntity: E, modifiedEntity: E, modifiedView: V) :
                this(originalEntity, modifiedEntity, true, modifiedView)

            override fun toString(): String =
                "Item{" +
                    "originalEntity=" + originalEntity +
                    ", modifiedView=" + modifiedView +
                    '}'
        }
    }
}
