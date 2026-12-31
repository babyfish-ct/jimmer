package org.babyfish.jimmer.kt.model

import org.babyfish.jimmer.Immutable

@Immutable
interface AssociationInput {
    val parentId: Long
    val childIds: List<Long>
}
