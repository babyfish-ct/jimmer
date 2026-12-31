package org.babyfish.jimmer.kt.common.model

import org.babyfish.jimmer.Immutable

@Immutable
interface CommonTreeNode {
    val name: String
    val childNodes: List<CommonTreeNode>
}
