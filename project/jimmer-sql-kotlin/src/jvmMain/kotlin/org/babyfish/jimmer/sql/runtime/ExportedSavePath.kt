package org.babyfish.jimmer.sql.runtime

import java.beans.ConstructorProperties
import java.util.Objects

open class ExportedSavePath @ConstructorProperties("rootTypeName", "nodes") constructor(
    val rootTypeName: String,
    val nodes: List<@JvmSuppressWildcards Node>
) {

    override fun toString(): String {
        val builder = StringBuilder("<root>")
        for (node in nodes) {
            builder.append('.').append(node.prop)
        }
        return builder.toString()
    }

    class Node @ConstructorProperties("prop", "targetTypeName") constructor(
        prop: String?,
        targetTypeName: String?
    ) {

        val prop: String = Objects.requireNonNull(prop, "prop")!!

        val targetTypeName: String = Objects.requireNonNull(targetTypeName, "targetTypeName")!!

        override fun toString(): String =
            "JsonPathNode{prop='$prop', targetTypeName='$targetTypeName'}"
    }
}
