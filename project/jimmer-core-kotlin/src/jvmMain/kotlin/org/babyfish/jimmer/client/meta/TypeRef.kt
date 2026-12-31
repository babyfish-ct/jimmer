package org.babyfish.jimmer.client.meta

interface TypeRef {

    val typeName: TypeName

    val isNullable: Boolean

    val arguments: List<TypeRef>

    val fetchBy: String?

    val fetcherOwner: TypeName?

    val fetcherDoc: Doc?
}
