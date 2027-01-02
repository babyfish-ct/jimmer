package org.babyfish.jimmer.ksp.immutable.generator

import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.ksp.toClassName
import com.google.devtools.ksp.symbol.KSClassDeclaration
import org.babyfish.jimmer.Formula
import org.babyfish.jimmer.currentVersion
import org.babyfish.jimmer.ksp.Context
import org.babyfish.jimmer.ksp.annotation
import org.babyfish.jimmer.ksp.annotations
import org.babyfish.jimmer.ksp.get
import org.babyfish.jimmer.ksp.getClassArgument
import org.babyfish.jimmer.ksp.getEnumArgument
import org.babyfish.jimmer.ksp.getListArgument
import org.babyfish.jimmer.ksp.fullName
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableProp
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableType
import org.babyfish.jimmer.ksp.util.generatedAnnotation
import org.babyfish.jimmer.sql.*

private fun tableName(type: ImmutableType): String {
    val annotation = type.classDeclaration.annotation(Table::class)
    val name = annotation?.get(Table::name) ?: ""
    return if (name.isNotEmpty()) name else {
        val simple = type.simpleName
        val sb = StringBuilder()
        for (i in simple.indices) {
            val ch = simple[i]
            if (ch.isUpperCase() && i > 0 && !simple[i - 1].isUpperCase()) sb.append('_')
            sb.append(ch.uppercaseChar())
        }
        sb.toString()
    }
}

class ProducerGenerator(
    private val ctx: Context,
    private val type: ImmutableType,
    private val parent: TypeSpec.Builder
) {
    fun generate() {
        parent.addType(
            TypeSpec
                .objectBuilder(producerName(ctx))
                .addAnnotation(generatedAnnotation(type))
                .apply {
                    if (!type.isMappedSuperclass) {
                        addSlots()
                    }
                    addTypeProp()
                    if (!type.isMappedSuperclass) {
                        addProduceFun(withBlock = false)
                        addProduceFun(withBlock = true)
                        ImplementorGenerator(ctx, type, this).generate()
                        ImplGenerator(ctx, type, this).generate()
                        DraftImplGenerator(ctx, type, this).generate()
                    }
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addTypeProp() {
        addProperty(
            PropertySpec
                .builder(
                    "type",
                    IMMUTABLE_TYPE_CLASS_NAME
                )
                .initializer(
                    CodeBlock
                        .builder()
                        .apply { initializeType() }
                        .build()
                )
                .build()
        )
        if (ctx.isNativeTarget && !type.isMappedSuperclass) {
            val block = CodeBlock.builder()
            block.add("run {\n")
            block.indent()
            for (prop in type.properties.values) {
                block.addStatement(
                    "%T.registerPropReference(%T::%N, type.getProp(%S))",
                    IMMUTABLE_TYPE_CLASS_NAME,
                    type.className,
                    prop.name,
                    prop.name
                )
            }
            block.add("Unit\n")
            block.unindent()
            block.add("}")
            addProperty(
                PropertySpec.builder("__jimmerPropReferences", UNIT).initializer(block.build()).build()
            )
        }
    }

    private fun CodeBlock.Builder.initializeType() {
        add("%T\n", IMMUTABLE_TYPE_CLASS_NAME)
        indent()
        add(".newBuilder(\n")
        indent()
        add("%S,\n", currentVersion())
        add("%T::class,\n", type.className)
        refSuperType()
        add(",\n")
        if (type.isMappedSuperclass) {
            add("null")
            unindent()
            add("\n)")
        } else {
            unindent()
            add(") { ctx, base ->\n")
            indent()
            addStatement("%T(ctx, base as %T?)", type.draftClassName(producerName(ctx), DRAFT_IMPL), type.className)
            unindent()
            add("}")
        }
        add("\n")
        if (ctx.isNativeTarget) {
            val tableName = type.classDeclaration.annotation(Table::class)?.get(Table::name) ?: ""
            if (tableName.isNotEmpty()) {
                add(".table(%S)\n", tableName)
            }
            if (type.microServiceName.isNotEmpty()) {
                add(".microServiceName(%S)\n", type.microServiceName)
            }
            if (type.isEmbeddable) {
                add(".embeddable()\n")
            }
            if (type.isMappedSuperclass) {
                add(".mappedSuperclass()\n")
            }
            if (type.isEntity) {
                add(".instantiable(%L)\n", type.isInstantiable)
            }
            type.discriminatorValue?.let {
                add(".discriminatorValue(%S)\n", it)
            }
            type.inheritanceStrategy?.let {
                add(
                    ".inheritance(%T.%L)\n",
                    ClassName("org.babyfish.jimmer.sql", "InheritanceType"),
                    it.name
                )
            }
        }
        if (!type.isMappedSuperclass) {
            for (prop in type.redefinedProps.values) {
                add(".redefine(%S, %L)\n", prop.name, prop.slotName)
            }
        }
        if (ctx.isNativeTarget) {
            for (prop in type.redefinedProps.values) {
                addProp(prop)
            }
        }
        for (prop in type.declaredProperties.values) {
            addProp(prop)
        }
        add(".build()")
        unindent()
    }

    private fun CodeBlock.Builder.refSuperType() {
        add("listOf(\n")
        indent()
        for (index in type.superTypes.indices) {
            if (index != 0) {
                add(",\n")
            }
            add("%T.type", type.superTypes[index].draftClassName(producerName(ctx)))
        }
        unindent()
        add("\n)")
    }

    private fun CodeBlock.Builder.addProp(prop: ImmutableProp) {
        val propId = if (type.isMappedSuperclass) "-1" else prop.slotName
        when {
            prop.primaryAnnotationType == Id::class.java ->
                add(
                    ".id(%L, %S, %T::class.java)\n",
                    propId,
                    prop.name,
                    prop.targetClassName
                )
            prop.primaryAnnotationType == Version::class.java ->
                add(
                    ".version(%L, %S)\n",
                    propId,
                    prop.name
                )
            prop.primaryAnnotationType == LogicalDeleted::class.java ->
                add(
                    ".logicalDeleted(%L, %S, %T::class.java, %L)\n",
                    propId,
                    prop.name,
                    prop.targetClassName,
                    prop.isNullable
                )
            prop.isKey && prop.isAssociation(false) ->
                add(
                    ".keyReference(%L, %S, %T::class.java, %T::class.java, %L)\n",
                    propId,
                    prop.name,
                    if (prop.annotation(OneToOne::class) !== null) {
                        OneToOne::class
                    } else {
                        ManyToOne::class
                    },
                    prop.targetClassName,
                    prop.isNullable
                )
            prop.isKey && !prop.isAssociation(false) ->
                add(
                    ".key(%L, %S, %T::class.java, %L)\n",
                    propId,
                    prop.name,
                    prop.targetClassName,
                    prop.isNullable
                )
            prop.primaryAnnotationType == IdView::class.java ->
                add(
                    ".add(%L, %S, %T.%L, %T::class.java, %L)",
                    propId,
                    prop.name,
                    IMMUTABLE_PROP_CATEGORY_CLASS_NAME,
                    if (prop.isList) "SCALAR_LIST" else "SCALAR",
                    prop.targetClassName,
                    prop.isNullable
                )
            prop.primaryAnnotationType != null &&
                prop.primaryAnnotationType != Formula::class.java &&
                prop.primaryAnnotationType != Transient::class.java &&
                prop.primaryAnnotationType != Discriminator::class.java ->
                add(
                    ".add(%L, %S, %T::class.java, %T::class.java, %L)\n",
                    propId,
                    prop.name,
                    when {
                        prop.primaryAnnotationType == OneToOne::class.java -> ONE_TO_ONE_CLASS_NAME
                        prop.primaryAnnotationType == ManyToOne::class.java -> MANY_TO_ONE_CLASS_NAME
                        prop.primaryAnnotationType == OneToMany::class.java -> ONE_TO_MANY_CLASS_NAME
                        prop.primaryAnnotationType == ManyToMany::class.java -> MANY_TO_MANY_CLASS_NAME
                        prop.primaryAnnotationType == ManyToManyView::class.java -> MANY_TO_MANY_VIEW_CLASS_NAME
                        else -> error("Internal bug: $prop has wrong sql annotation @${prop.primaryAnnotationType.name}")
                    },
                    prop.targetClassName,
                    prop.isNullable
                )
            else ->
                add(
                    ".add(%L, %S, %T.%L, %T::class.java, %L)\n",
                    propId,
                    prop.name,
                    IMMUTABLE_PROP_CATEGORY_CLASS_NAME,
                    when {
                        prop.isEmbedded && ctx.isNativeTarget -> if (prop.isList) "SCALAR_LIST" else "SCALAR"
                        prop.isList && prop.isAssociation(false) -> "REFERENCE_LIST"
                        prop.isList && !prop.isAssociation(false) -> "SCALAR_LIST"
                        prop.isAssociation(false) -> "REFERENCE"
                        else -> "SCALAR"
                    },
                    prop.targetClassName,
                    prop.isNullable
                )
        }
        if (ctx.isNativeTarget) {
            if (prop.isFormula) {
                val formula = prop.annotation(Formula::class)
                val sql = formula?.get(Formula::sql)?.toString() ?: ""
                val dependencies = formula?.getListArgument(Formula::dependencies) ?: emptyList()
                add(".formula(%L, ", propId)
                if (sql.isEmpty()) add("null") else add("%S", sql)
                add(", listOf(")
                for (dependency in dependencies) {
                    add("listOf(")
                    for (part in dependency.split('.')) {
                        add("%S, ", part)
                    }
                    add("), ")
                }
                add("))\n")
            }
            if (prop.isTransient) {
                val transientAnnotation = prop.annotation(Transient::class)
                val resolverFactory = transientResolverFactory(
                    transientAnnotation?.getClassArgument(Transient::value)
                )
                if (resolverFactory != null) {
                    add(".transient(%L, true, %L)\n", propId, resolverFactory)
                } else {
                    add(".transient(%L, %L)\n", propId, prop.hasTransientResolver())
                }
            }
            if (prop.annotation(Serialized::class) != null) {
                add(".serialized(%L)\n", propId)
            }
            if (prop.isDiscriminator) {
                add(".discriminator(%L)\n", propId)
            }
            val converterTypeName = prop.converterMetadata?.converterTypeName
            if (converterTypeName != null) {
                add(".converter(%L, %T())\n", propId, converterTypeName)
            }
            var columnName = prop.annotation(Column::class)?.get(Column::name) ?: ""
            if (columnName.isEmpty() && prop.isAssociation(false)) {
                columnName = prop.annotation(org.babyfish.jimmer.sql.JoinColumn::class)?.get(org.babyfish.jimmer.sql.JoinColumn::name) ?: ""
            }
            if (columnName.isNotEmpty()) {
                add(".column(%L, %S)\n", propId, columnName)
            }
            val mappedBy = when {
                prop.annotation(ManyToMany::class) != null -> prop.annotation(ManyToMany::class)?.get(ManyToMany::mappedBy)
                prop.annotation(OneToMany::class) != null -> prop.annotation(OneToMany::class)?.get(OneToMany::mappedBy)
                prop.annotation(OneToOne::class) != null -> prop.annotation(OneToOne::class)?.get(OneToOne::mappedBy)
                else -> null
            } ?: ""
            if (mappedBy.isNotEmpty()) {
                add(".mappedBy(%L, %S)\n", propId, mappedBy)
            }
            val onDissociate = prop.annotation(OnDissociate::class)?.getEnumArgument(OnDissociate::value)
            if (onDissociate != null) {
                add(".dissociateAction(%L, %T.%L)\n", propId, DissociateAction::class, onDissociate.name)
            }
            val joinTable = prop.annotation(org.babyfish.jimmer.sql.JoinTable::class)
            val manyToMany = prop.annotation(ManyToMany::class)
            if (joinTable != null || manyToMany != null) {
                val srcTable = tableName(type)
                val tgtTable = tableName(prop.targetType!!)
                val midName = joinTable?.get(org.babyfish.jimmer.sql.JoinTable::name)?.takeIf { it.isNotEmpty() }
                    ?: "${srcTable}_${tgtTable}_MAPPING"
                if (mappedBy.isEmpty()) {
                    add(".middleTable(%L, %S)\n", propId, midName)
                    val joinCol = joinTable?.get(org.babyfish.jimmer.sql.JoinTable::joinColumnName)?.takeIf { it.isNotEmpty() }
                        ?: "${srcTable}_ID"
                    val invJoinCol = joinTable?.get(org.babyfish.jimmer.sql.JoinTable::inverseJoinColumnName)?.takeIf { it.isNotEmpty() }
                        ?: "${tgtTable}_ID"
                    add(".joinColumn(%L, %S)\n", propId, joinCol)
                    add(".inverseJoinColumn(%L, %S)\n", propId, invJoinCol)
                }
            }
            for ((path, columnName) in nativePropOverrides(prop)) {
                add(".propOverride(%L, %S, %S)\n", propId, path, columnName)
            }
            val declaration = prop.resolvedType.declaration
            if (declaration is com.google.devtools.ksp.symbol.KSClassDeclaration &&
                declaration.classKind == com.google.devtools.ksp.symbol.ClassKind.ENUM_CLASS
            ) {
                add(".enumValues(%L, %T.values().toList())\n", propId, prop.targetClassName)
                val enumNames = declaration.declarations
                    .filterIsInstance<com.google.devtools.ksp.symbol.KSClassDeclaration>()
                    .filter { it.classKind == com.google.devtools.ksp.symbol.ClassKind.ENUM_ENTRY }
                    .map { entry ->
                        entry.annotation(EnumItem::class)?.get(EnumItem::name)?.takeIf { it.isNotEmpty() }
                            ?: entry.simpleName.asString()
                    }
                    .toList()
                if (enumNames.isNotEmpty()) {
                    add(".enumNames(%L, listOf(", propId)
                    enumNames.forEachIndexed { index, name ->
                        if (index != 0) add(", ")
                        add("%S", name)
                    }
                    add("))\n")
                }
            }
        }
    }

    private fun nativePropOverrides(prop: ImmutableProp): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val declaration = prop.propDeclaration
        for (annotation in declaration.annotations {
            it.fullName == PropOverride::class.qualifiedName ||
                it.fullName == PropOverrides::class.qualifiedName
        }) {
            if (annotation.fullName == PropOverride::class.qualifiedName) {
                val path = annotation.get(PropOverride::prop) ?: continue
                val columnName = annotation.get(PropOverride::columnName) ?: continue
                result.add(path to columnName)
            } else {
                val overrides = annotation.get(PropOverrides::value) as? List<*> ?: continue
                for (override in overrides) {
                    val ksOverride = override as? com.google.devtools.ksp.symbol.KSAnnotation ?: continue
                    val path = ksOverride.get(PropOverride::prop) ?: continue
                    val columnName = ksOverride.get(PropOverride::columnName) ?: continue
                    result.add(path to columnName)
                }
            }
        }
        return result
    }

    private fun TypeSpec.Builder.addProduceFun(withBlock: Boolean) {
        addFunction(
            FunSpec
                .builder("produce")
                .addParameter(
                    ParameterSpec
                        .builder(
                            "base",
                            type.className.copy(nullable = true)
                        )
                        .defaultValue("null")
                        .build()
                )
                .addParameter(
                    ParameterSpec
                        .builder(
                            "resolveImmediately",
                            BOOLEAN
                        )
                        .defaultValue("false")
                        .build()
                )
                .apply {
                    if (withBlock) {
                        addParameter(
                            ParameterSpec
                                .builder(
                                    "block",
                                    LambdaTypeName.get(
                                        type.draftClassName,
                                        emptyList(),
                                        UNIT
                                    )
                                )
                                .build()
                        )
                    }
                }
                .returns(type.className)
                .apply {
                    val consumerBody = if (withBlock) "{ block(it) }" else "{}"
                    addStatement(
                        "val consumer = %T $consumerBody",
                        DRAFT_CONSUMER_CLASS_NAME.parameterizedBy(
                            type.draftClassName
                        )
                    )
                }
                .addStatement(
                    "return %T.produce(type, base, resolveImmediately, consumer) as %T",
                    INTERNAL_TYPE_CLASS_NAME,
                    type.className
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addSlots() {
        for (prop in type.properties.values) {
            addProperty(
                PropertySpec
                    .builder(
                        prop.slotName,
                        INT,
                        KModifier.CONST
                    )
                    .apply {
                        if (prop.declaringType == type || prop.declaringType.isMappedSuperclass) {
                            initializer(prop.id.toString())
                        } else {
                            initializer("%T.%L", prop.declaringType.draftClassName(producerName(ctx)), prop.slotName)
                        }
                    }
                    .build()
            )
        }
    }

    private fun transientResolverFactory(resolverClass: KSClassDeclaration?): CodeBlock? {
        if (resolverClass == null) return null
        val qualifiedName = resolverClass.qualifiedName?.asString()
        if (qualifiedName == null || qualifiedName == "kotlin.Unit") return null
        val className = resolverClass.toClassName()
        val parameters = resolverClass.primaryConstructor?.parameters ?: emptyList()
        return when (parameters.size) {
            0 -> CodeBlock.of("{ %T() }", className)
            1 -> {
                val parameterType = parameters[0].type.resolve().declaration.qualifiedName?.asString()
                if (parameterType == "org.babyfish.jimmer.sql.kt.KSqlClient") {
                    CodeBlock.of(
                        "{ client -> %T(client as %T) }",
                        className,
                        ClassName("org.babyfish.jimmer.sql.kt", "KSqlClient")
                    )
                } else {
                    null
                }
            }
            else -> null
        }
    }
}
