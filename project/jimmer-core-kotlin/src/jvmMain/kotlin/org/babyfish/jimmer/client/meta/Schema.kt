package org.babyfish.jimmer.client.meta

interface Schema {

    val apiServiceMap: Map<TypeName, ApiService>

    val typeDefinitionMap: Map<TypeName, TypeDefinition>
}
