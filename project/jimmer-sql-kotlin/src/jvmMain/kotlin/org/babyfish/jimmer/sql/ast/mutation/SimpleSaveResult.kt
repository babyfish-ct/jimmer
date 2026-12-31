package org.babyfish.jimmer.sql.ast.mutation

import java.util.function.Function

/**
 * Result of saving one root entity and its supplied associations.
 *
 * The entity snapshots and logical acceptance are defined by [MutationResultItem].
 * Affected-row counts include associated entities and association tables, and are independent
 * of both [isAccepted] and [isModified].
 *
 * @param E The root entity type
 */
open class SimpleSaveResult<E : Any>(
    affectedRowCountMap: Map<@JvmSuppressWildcards AffectedTable, @JvmSuppressWildcards Int>,
    override val originalEntity: E,
    override val modifiedEntity: E,
    override val isAccepted: Boolean
) : AbstractMutationResult(affectedRowCountMap), MutationResultItem<E> {

    /** Creates an accepted result with the supplied row counts and entity snapshots. */
    constructor(
        affectedRowCountMap: Map<@JvmSuppressWildcards AffectedTable, @JvmSuppressWildcards Int>,
        originalEntity: E,
        modifiedEntity: E
    ) : this(affectedRowCountMap, originalEntity, modifiedEntity, true)

    override fun hashCode(): Int {
        var hash = affectedRowCountMap.hashCode()
        hash = hash * 31 + System.identityHashCode(originalEntity)
        hash = hash * 31 + System.identityHashCode(modifiedEntity)
        hash = hash * 31 + isAccepted.hashCode()
        return hash
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val that = other as SimpleSaveResult<*>
        return affectedRowCountMap == that.affectedRowCountMap &&
            originalEntity === that.originalEntity &&
            modifiedEntity === that.modifiedEntity &&
            isAccepted == that.isAccepted
    }

    override fun toString(): String =
        "SimpleSaveResult{" +
            "totalAffectedRowCount=" + totalAffectedRowCount +
            ", affectedRowCountMap=" + affectedRowCountMap +
            ", originalEntity=" + originalEntity +
            ", modifiedEntity=" + modifiedEntity +
            ", accepted=" + isAccepted +
            '}'

    /** Converts the resulting entity to a view, preserving row counts, snapshots, and acceptance. */
    open fun <V : org.babyfish.jimmer.View<E>> toView(
        converter: Function<E, V>
    ): View<E, V> =
        View(
            affectedRowCountMap,
            originalEntity,
            modifiedEntity,
            isAccepted,
            converter.apply(modifiedEntity)
        )

    /** A save result that also exposes the resulting entity as a view. */
    open class View<E : Any, V : org.babyfish.jimmer.View<E>>(
        affectedRowCountMap: Map<@JvmSuppressWildcards AffectedTable, @JvmSuppressWildcards Int>,
        originalEntity: E,
        modifiedEntity: E,
        accepted: Boolean,
        open val modifiedView: V
    ) : SimpleSaveResult<E>(
        affectedRowCountMap,
        originalEntity,
        modifiedEntity,
        accepted
    ) {

        /** Returns the view converted from [getModifiedEntity]. */
        override fun toString(): String =
            "SimpleSaveResult.View{" +
                "totalAffectedRowCount=" + totalAffectedRowCount +
                ", affectedRowCountMap=" + affectedRowCountMap +
                ", originalEntity=" + originalEntity +
                ", modifiedView=" + modifiedView +
                '}'
    }
}
