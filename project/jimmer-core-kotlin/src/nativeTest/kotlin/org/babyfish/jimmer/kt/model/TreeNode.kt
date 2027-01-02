package org.babyfish.jimmer.kt.model

import org.babyfish.jimmer.Immutable

@Immutable
interface TreeNode {
    val name: String
    val childNodes: List<TreeNode>
}
