package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.Doc
import org.babyfish.jimmer.client.meta.EnumConstant
import org.babyfish.jimmer.client.meta.Prop
import org.babyfish.jimmer.client.meta.TypeDefinition
import org.babyfish.jimmer.client.meta.TypeName
import org.babyfish.jimmer.client.meta.TypeRef
import java.util.ArrayList
import java.util.LinkedHashMap
import java.util.Properties

open class TypeDefinitionImpl<S>(
    source: S?,
    override val typeName: TypeName
) : AstNode<S>(source), TypeDefinition {

    private var kindValue: TypeDefinition.Kind? = null

    private var apiIgnore: Boolean = false

    private var _groups: List<String>? = emptyList()

    private val _propMap: LinkedHashMap<String, PropImpl<S>> = LinkedHashMap()

    private val _superTypes: ArrayList<TypeRefImpl<S>> = ArrayList()

    private val _polymorphicBranches: ArrayList<TypeRefImpl<S>> = ArrayList()

    private val _enumConstantMap: LinkedHashMap<String, EnumConstantImpl<S>> = LinkedHashMap()

    override var kind: TypeDefinition.Kind
        get() = kindValue!!
        set(value) {
            kindValue = value
        }

    override var error: TypeDefinition.Error? = null

    override var isApiIgnore: Boolean
        get() = apiIgnore
        set(value) {
            apiIgnore = value
        }

    override var doc: Doc? = null

    override val groups: List<String>?
        get() {
            val l = _groups
            return if (l == null || l.isEmpty()) null else l
        }

    override val propMap: Map<String, Prop>
        get() = _propMap

    override val superTypes: List<TypeRef>
        get() = _superTypes

    override val polymorphicBranches: List<TypeRef>
        get() = _polymorphicBranches

    override val enumConstantMap: Map<String, EnumConstant>
        get() = _enumConstantMap

    open fun mergeGroups(groups: List<String>?) {
        val current = _groups ?: return
        if (groups == null || groups.isEmpty()) {
            _groups = null
            return
        }
        val merged = ArrayList(current)
        merged.addAll(groups)
        _groups = merged.distinct()
    }

    open fun addProp(prop: PropImpl<S>) {
        _propMap[prop.name] = prop
    }

    open fun addSuperType(superType: TypeRefImpl<S>) {
        _superTypes.add(superType)
    }

    open fun addPolymorphicBranch(branch: TypeRefImpl<S>) {
        _polymorphicBranches.add(branch)
    }

    open fun addEnumConstant(constant: EnumConstantImpl<S>) {
        _enumConstantMap[constant.name] = constant
    }

    override fun accept(visitor: AstNodeVisitor<S>) {
        try {
            if (!visitor.visitAstNode(this)) {
                return
            }
            for (prop in _propMap.values) {
                prop.accept(visitor)
            }
            for (superType in _superTypes) {
                superType.accept(visitor)
            }
            for (branch in _polymorphicBranches) {
                branch.accept(visitor)
            }
        } finally {
            visitor.visitedAstNode(this)
        }
    }

    override fun toString(): String =
        "TypeDefinitionImpl{typeName='$typeName', propMap=$_propMap, superTypes=$_superTypes, " +
            "polymorphicBranches=$_polymorphicBranches}"

    open fun loadExportDoc(properties: Properties) {
        val builder = StringBuilder()
        var addDot = false
        val packageName = typeName.packageName
        if (packageName != null) {
            builder.append(packageName)
            addDot = true
        }
        for (simpleName in typeName.simpleNames) {
            if (addDot) {
                builder.append('.')
            } else {
                addDot = true
            }
            builder.append(simpleName)
        }
        val qualifiedName = builder.toString()
        if (doc == null) {
            val docString = properties.getProperty(qualifiedName)
            if (docString != null) {
                doc = Doc.parse(docString)
            }
        }
        for (prop in _propMap.values) {
            prop.loadExportDoc(qualifiedName, properties)
        }
    }
}
