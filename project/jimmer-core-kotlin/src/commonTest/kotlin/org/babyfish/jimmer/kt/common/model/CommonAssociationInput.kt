package org.babyfish.jimmer.kt.common.model

import org.babyfish.jimmer.Immutable

@Immutable
interface CommonAssociationInput {
    val parentId: Long
    val childIds: List<Long>
}
