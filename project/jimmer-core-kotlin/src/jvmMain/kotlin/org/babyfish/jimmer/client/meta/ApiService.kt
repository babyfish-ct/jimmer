package org.babyfish.jimmer.client.meta

import java.lang.reflect.Parameter

interface ApiService {

    val typeName: TypeName

    val groups: List<String>?

    val operations: List<ApiOperation>

    val doc: Doc?

    fun findOperation(name: String, vararg parameters: Parameter): ApiOperation?
}
