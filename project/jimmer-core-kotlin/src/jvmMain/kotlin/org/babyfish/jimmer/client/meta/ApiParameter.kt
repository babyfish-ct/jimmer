package org.babyfish.jimmer.client.meta

interface ApiParameter {

    val name: String

    val type: TypeRef?

    val originalIndex: Int
}
