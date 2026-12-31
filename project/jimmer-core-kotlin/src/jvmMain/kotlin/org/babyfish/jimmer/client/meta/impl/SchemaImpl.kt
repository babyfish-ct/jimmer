package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.ApiService
import org.babyfish.jimmer.client.meta.Schema
import org.babyfish.jimmer.client.meta.TypeDefinition
import org.babyfish.jimmer.client.meta.TypeName
import java.util.NavigableMap
import java.util.TreeMap

@Suppress("UNCHECKED_CAST")
open class SchemaImpl<S> : AstNode<S>, Schema {

    private var _apiServiceMap: MutableMap<TypeName, ApiServiceImpl<S>>

    private var _typeDefinitionMap: MutableMap<TypeName, TypeDefinitionImpl<S>>

    constructor() : this(null)

    constructor(apiServiceMap: Map<TypeName, @JvmSuppressWildcards ApiServiceImpl<S>>?) : super(null) {
        this._apiServiceMap = if (apiServiceMap == null) {
            TreeMap<TypeName, ApiServiceImpl<S>>()
        } else if (apiServiceMap is NavigableMap<*, *>) {
            apiServiceMap as MutableMap<TypeName, ApiServiceImpl<S>>
        } else {
            TreeMap<TypeName, ApiServiceImpl<S>>(apiServiceMap)
        }
        this._typeDefinitionMap = TreeMap<TypeName, TypeDefinitionImpl<S>>()
    }

    constructor(
        apiServiceMap: Map<TypeName, @JvmSuppressWildcards ApiServiceImpl<S>>,
        typeDefinitionMap: Map<TypeName, @JvmSuppressWildcards TypeDefinitionImpl<S>>
    ) : super(null) {
        this._apiServiceMap = apiServiceMap as MutableMap<TypeName, ApiServiceImpl<S>>
        this._typeDefinitionMap = typeDefinitionMap as MutableMap<TypeName, TypeDefinitionImpl<S>>
    }

    override val apiServiceMap: Map<TypeName, ApiService>
        get() = _apiServiceMap

    override val typeDefinitionMap: Map<TypeName, TypeDefinition>
        get() = _typeDefinitionMap

    open fun addApiService(apiService: ApiServiceImpl<S>) {
        _apiServiceMap[apiService.typeName] = apiService
    }

    open fun addTypeDefinition(typeDefinition: TypeDefinitionImpl<S>) {
        _typeDefinitionMap[typeDefinition.typeName] = typeDefinition
    }

    override fun accept(visitor: AstNodeVisitor<S>) {
        try {
            if (!visitor.visitAstNode(this)) {
                return
            }
            for (apiService in _apiServiceMap.values) {
                apiService.accept(visitor)
            }
            // Cannot visit type definitions because the current visitor is used create or mark definitions
        } finally {
            visitor.visitedAstNode(this)
        }
    }

    override fun toString(): String =
        "SchemaImpl{apiServiceMap=$_apiServiceMap, typeDefinitionMap=$_typeDefinitionMap}"
}
