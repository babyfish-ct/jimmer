package org.babyfish.jimmer.sql.ast.mutation

open class DeleteResult(affectedRowCountMap: Map<AffectedTable, Int>) :
    AbstractMutationResult(affectedRowCountMap) {

    override fun hashCode(): Int =
        affectedRowCountMap.hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        val that = other as DeleteResult
        return affectedRowCountMap == that.affectedRowCountMap
    }

    override fun toString(): String =
        "DeleteResult{" +
            "totalAffectedRowCount=" + totalAffectedRowCount +
            ", tableAffectedRowCountMap=" + affectedRowCountMap +
            '}'
}
