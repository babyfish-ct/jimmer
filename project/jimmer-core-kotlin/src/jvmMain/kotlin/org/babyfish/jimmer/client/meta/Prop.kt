package org.babyfish.jimmer.client.meta

interface Prop {

    val name: String

    val type: TypeRef

    val doc: Doc?
}
