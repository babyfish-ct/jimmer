package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.compat.PlatformObjects

open class ExportedSavePath(
    val rootTypeName: String,
    val nodes: List<Node>
) {

    override fun toString(): String {
        val builder = StringBuilder("<root>")
        for (node in nodes) {
            builder.append('.').append(node.prop)
        }
        return builder.toString()
    }

    class Node(
        prop: String?,
        targetTypeName: String?
    ) {

        val prop: String = PlatformObjects.requireNonNull(prop, "prop")

        val targetTypeName: String = PlatformObjects.requireNonNull(targetTypeName, "targetTypeName")

        override fun toString(): String =
            "JsonPathNode{prop='$prop', targetTypeName='$targetTypeName'}"
    }
}
