package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.Prop
import org.babyfish.jimmer.client.meta.TypeName
import org.babyfish.jimmer.client.meta.TypeRef
import java.util.IdentityHashMap

@Suppress("UNCHECKED_CAST")
open class TypeDefinitionVisitor<S>(
    private val builder: SchemaBuilder<S>
) : AstNodeVisitor<S> {

    private val typeDefinitionMap: MutableMap<TypeName, TypeDefinitionImpl<S>>

    init {
        val schema = builder.ancestor<SchemaImpl<S>>(SchemaImpl::class.java)!!
        typeDefinitionMap = schema.typeDefinitionMap as MutableMap<TypeName, TypeDefinitionImpl<S>>
    }

    @Suppress("UNCHECKED_CAST")
    override fun visitAstNode(astNode: AstNode<S>): Boolean {
        if (isContextNode(astNode)) {
            builder.push(astNode)
        } else if (astNode is TypeRefImpl<*>) {
            val typeName = astNode.typeName
            if (!typeName.isGenerationRequired) {
                return true
            }
            var groups = builder.ancestor<ApiOperationImpl<S>>(ApiOperationImpl::class.java)!!.groups
            if (groups == null) {
                groups = builder.ancestor<ApiServiceImpl<S>>(ApiServiceImpl::class.java)!!.groups
            }
            val existingDefinition = typeDefinitionMap[typeName]
            if (existingDefinition != null) {
                existingDefinition.accept(ApplyGroupsVisitor(typeDefinitionMap, groups))
                return true
            }
            val source = builder.resolveLoadSource(typeName.toString())
            if (source == null) {
                builder.resolveThrowException(
                    builder.ancestorSource(),
                    "Cannot resolve the type name \"$typeName\""
                )
            }
            val finalGroups = groups
            builder.definition(source, typeName) { definition ->
                typeDefinitionMap[typeName] = definition
                definition.mergeGroups(finalGroups)
                builder.resolveFillDefinition(source)
                for (prop in definition.propMap.values) {
                    (prop as PropImpl<S>).accept(this)
                }
                for (superType in definition.superTypes) {
                    (superType as TypeRefImpl<S>).accept(this)
                }
                for (branch in definition.polymorphicBranches) {
                    (branch as TypeRefImpl<S>).accept(this)
                }
            }
        }
        return true
    }

    override fun visitedAstNode(astNode: AstNode<S>) {
        if (isContextNode(astNode)) {
            builder.pop()
        }
    }

    private class ApplyGroupsVisitor<S>(
        private val typeDefinitionMap: Map<TypeName, TypeDefinitionImpl<S>>,
        private val groups: List<String>?
    ) : AstNodeVisitor<S> {

        private val map = IdentityHashMap<AstNode<S>, Any>()

        override fun visitAstNode(astNode: AstNode<S>): Boolean {
            if (astNode is TypeDefinitionImpl<*>) {
                val definition = astNode as TypeDefinitionImpl<S>
                if (map.put(definition, PRESENT) != null) {
                    return false
                }
                definition.mergeGroups(groups)
            } else if (astNode is TypeRefImpl<*>) {
                val definition = typeDefinitionMap[astNode.typeName]
                definition?.accept(this)
            }
            return true
        }

        companion object {
            private val PRESENT = Any()
        }
    }

    companion object {

        private fun isContextNode(astNode: AstNode<*>): Boolean =
            astNode is ApiServiceImpl<*> ||
                astNode is ApiOperationImpl<*> ||
                astNode is ApiParameterImpl<*>
    }
}
