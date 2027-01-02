package org.babyfish.jimmer.sql.ast.impl.table

import org.objectweb.asm.tree.InsnList

open class WeakJoinLambda(
    private val instructions: InsnList,
    val sourceType: Class<*>,
    val targetType: Class<*>
) {

    private var hashCache: Int = 0

    override fun hashCode(): Int {
        var h = hashCache
        if (h == 0) {
            h = hashCode0()
            if (h == 0) {
                h = -1
            }
            hashCache = h
        }
        return h
    }

    private fun hashCode0(): Int {
        var result = sourceType.hashCode()
        result = 31 * result + targetType.hashCode()
        result = 31 * result + InsnListUtils.hashCode(instructions)
        return result
    }

    final override fun equals(other: Any?): Boolean {
        if (other !is WeakJoinLambda) {
            return false
        }
        return sourceType == other.sourceType &&
            targetType == other.targetType &&
            InsnListUtils.equals(instructions, other.instructions)
    }

    override fun toString(): String =
        "WeakJoinMetadata{" +
            "instructions=$instructions" +
            ", sourceType=$sourceType" +
            ", targetType=$targetType" +
            "}"
}
