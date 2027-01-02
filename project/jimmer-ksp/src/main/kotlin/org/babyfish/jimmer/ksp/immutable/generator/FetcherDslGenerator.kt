package org.babyfish.jimmer.ksp.immutable.generator

import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import org.babyfish.jimmer.ksp.Context
import org.babyfish.jimmer.ksp.MetaException
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableProp
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableType
import org.babyfish.jimmer.ksp.util.generatedAnnotation
import org.babyfish.jimmer.sql.JoinTable

class FetcherDslGenerator(
    private val ctx: Context,
    private val type: ImmutableType,
    private val parent: FileSpec.Builder
) {

    fun generate() {
        parent.addType(
            TypeSpec
                .classBuilder("${type.simpleName}$FETCHER_DSL")
                .addAnnotation(DSL_SCOPE_CLASS_NAME)
                .addAnnotation(generatedAnnotation(type))
                .apply {
                    addField()
                    addConstructor()
                    addInternallyGetFetcher()
                    addDeleteFun("allScalarFields")
                    addDeleteFun("allTableFields")
                    addForType()
                    for (prop in type.properties.values) {
                        if (!prop.isId) {
                            addSimpleProp(prop)
                            addPropWithIdOnlyFetchType(prop)
                            for (enabled in BOOLEAN_VALUES) {
                                for (lambda in BOOLEAN_VALUES) {
                                    for (config in BOOLEAN_VALUES) {
                                        addPropWithCode(prop, enabled, lambda, config)
                                    }
                                }
                            }
                            addPropWithReferenceFetchType(prop, false)
                            addPropWithReferenceFetchType(prop, true)
                            addRecursiveProp(prop, false)
                            addRecursiveProp(prop, true)
                        }
                    }
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addField() {
        addProperty(
            PropertySpec
                .builder(
                    "_fetcher",
                    FETCHER_CLASS_NAME.parameterizedBy(
                        type.className
                    ),
                    KModifier.PRIVATE
                )
                .mutable()
                .initializer("fetcher")
                .build()
        )
    }

    private fun TypeSpec.Builder.addInternallyGetFetcher() {
        addFunction(
            FunSpec
                .builder("internallyGetFetcher")
                .returns(
                    FETCHER_CLASS_NAME.parameterizedBy(
                        type.className
                    )
                )
                .addStatement("return _fetcher")
                .build()
        )
    }

    private fun TypeSpec.Builder.addConstructor() {
        primaryConstructor(
            FunSpec
                .constructorBuilder()
                .addParameter(
                    ParameterSpec
                        .builder(
                            "fetcher",
                            FETCHER_CLASS_NAME.parameterizedBy(
                                type.className
                            )
                        )
                        .defaultValue("empty${type.simpleName}$FETCHER")
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addDeleteFun(funName: String) {
        addFunction(
            FunSpec
                .builder(funName)
                .addCode("_fetcher = _fetcher.%L()", funName)
                .build()
        )
    }

    private fun TypeSpec.Builder.addForType() {
        if (!isKnownNonLeaf()) {
            return
        }
        type.properties["forType"]?.let {
            throw MetaException(
                it.propDeclaration,
                "Illegal property name \"forType\", it conflicts with the generated fetcher method for inheritance type branches"
            )
        }
        val typeVariable = TypeVariableName("S", type.className)
        addFunction(
            FunSpec
                .builder("forType")
                .addTypeVariable(typeVariable)
                .addParameter(
                    "typeBranchFetcher",
                    FETCHER_CLASS_NAME.parameterizedBy(typeVariable)
                )
                .addStatement(
                    "_fetcher = (_fetcher as %T<%T>).__forType(typeBranchFetcher)",
                    FETCHER_IMPLEMENTOR_CLASS_NAME,
                    type.className
                )
                .build()
        )
        for (typeBranch in knownStrictTypeBranches()) {
            addFunction(
                FunSpec
                    .builder("forType")
                    .addAnnotation(
                        AnnotationSpec
                            .builder(ClassName("kotlin", "Suppress"))
                            .addMember("%S", "UNUSED_PARAMETER")
                            .build()
                    )
                    .apply {
                        if (!ctx.isNativeTarget) {
                            addAnnotation(
                                AnnotationSpec
                                    .builder(ClassName("kotlin.jvm", "JvmName"))
                                    .addMember("%S", "forType_${typeBranch.qualifiedName.replace('.', '_')}")
                                    .build()
                            )
                        }
                    }
                    .addParameter(
                        "type",
                        K_CLASS_CLASS_NAME.parameterizedBy(typeBranch.className)
                    )
                    .addParameter(
                        "block",
                        LambdaTypeName.get(
                            typeBranch.fetcherDslClassName,
                            emptyList(),
                            UNIT
                        )
                    )
                    .addStatement("val dsl = %T()", typeBranch.fetcherDslClassName)
                    .addStatement("dsl.block()")
                    .addStatement(
                        "_fetcher = (_fetcher as %T<%T>).__forType(dsl.internallyGetFetcher())",
                        FETCHER_IMPLEMENTOR_CLASS_NAME,
                        type.className
                    )
                    .build()
            )
        }
    }

    private fun TypeSpec.Builder.addSimpleProp(prop: ImmutableProp) {
        addFunction(
            FunSpec
                .builder(prop.name)
                .addParameter(
                    ParameterSpec
                        .builder("enabled", BOOLEAN)
                        .defaultValue("true")
                        .build()
                )
                .addCode(
                    CodeBlock
                        .builder()
                        .apply {
                            add("_fetcher = ")
                            beginControlFlow("if (enabled)")
                            addStatement("_fetcher.add(%S)", prop.name)
                            nextControlFlow("else")
                            addStatement("_fetcher.remove(%S)", prop.name)
                            endControlFlow()
                        }
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addPropWithIdOnlyFetchType(prop: ImmutableProp) {
        val associationProp = prop.idViewBaseProp ?: prop
        if (associationProp.isTransient || !associationProp.isAssociation(true)) {
            return
        }
        if (prop.isReverse || associationProp.isList || associationProp.annotation(JoinTable::class) !== null) {
            return
        }
        addFunction(
            FunSpec
                .builder(prop.name)
                .addParameter(
                    ParameterSpec
                        .builder("idOnlyFetchType", ID_ONLY_FETCH_TYPE_CLASS_NAME)
                        .build()
                )
                .addCode(
                    CodeBlock
                        .builder()
                        .add("_fetcher = _fetcher.add(%S, idOnlyFetchType)", prop.name)
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addPropWithReferenceFetchType(prop: ImmutableProp, lambda: Boolean) {

        if (prop.isRemote || prop.isList || !prop.isAssociation(true)) {
            return
        }

        addFunction(
            FunSpec
                .builder(prop.name)
                .addParameter(
                    ParameterSpec
                        .builder("fetchType", REFERENCE_FETCH_TYPE_CLASS_NAME)
                        .build()
                )
                .apply {
                    if (lambda) {
                        addParameter(
                            "childBlock",
                            LambdaTypeName.get(
                                prop.targetType!!.fetcherDslClassName,
                                emptyList(),
                                UNIT
                            )
                        )
                    } else {
                        addParameter(
                            "childFetcher",
                            FETCHER_CLASS_NAME.parameterizedBy(
                                prop.targetTypeName(overrideNullable = false)
                            )
                        )
                    }
                }
                .addCode(
                    CodeBlock
                        .builder()
                        .apply {
                            add("_fetcher = _fetcher.add(\n")
                            indent()
                            add("%S,\n", prop.name)
                            if (lambda) {
                                val tt = prop.targetType!!
                                add(
                                    "%T().apply { childBlock() }.internallyGetFetcher()",
                                    tt.fetcherDslClassName,
                                )
                            } else {
                                add("childFetcher")
                            }
                            add(
                                ",\n%T.reference<%T>(fetchType)",
                                fieldConfigUtilsClassName(ctx),
                                prop.targetType!!.className
                            )
                            unindent()
                            add("\n)\n")
                        }
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addPropWithCode(
        prop: ImmutableProp,
        enabled: Boolean,
        lambda: Boolean,
        config: Boolean
    ) {
        val targetType = prop.targetType ?: return
        if (!targetType.isEntity && !targetType.isEmbeddable) {
            return
        }
        val configurable = !prop.isRemote && targetType.isEntity
        if (!configurable && config) {
            return
        }

        val (cfgDslClassName, cfgTranName) =
            when {
                prop.isList -> K_LIST_FIELD_DSL to "list"
                prop.isAssociation(true) -> K_REFERENCE_FIELD_DSL to "reference"
                else -> K_FIELD_DSL to "simple"
            }
        val cfgBlockParameter = ParameterSpec
            .builder(
                "cfgBlock",
                LambdaTypeName.get(
                    cfgDslClassName
                        .parameterizedBy(
                            prop.targetTypeName(overrideNullable = false)
                        ),
                    emptyList(),
                    UNIT
                ).copy(nullable = true)
            )
            .build()
        addFunction(
            FunSpec
                .builder(prop.name)
                .apply {
                    if (enabled) {
                        addParameter(
                            ParameterSpec
                                .builder("enabled", BOOLEAN)
                                .build()
                        )
                    }
                    if (lambda) {
                        if (config) {
                            addParameter(cfgBlockParameter)
                        }
                        addParameter(
                            "childBlock",
                            LambdaTypeName.get(
                                prop.targetType!!.fetcherDslClassName,
                                emptyList(),
                                UNIT
                            )
                        )
                    } else {
                        addParameter(
                            "childFetcher",
                            FETCHER_CLASS_NAME.parameterizedBy(
                                prop.targetTypeName(overrideNullable = false)
                            )
                        )
                        if (config) {
                            addParameter(cfgBlockParameter)
                        }
                    }
                }
                .apply {
                    if (enabled) {
                        addCode(
                            CodeBlock
                                .builder()
                                .apply {
                                    beginControlFlow("if (!enabled)")
                                    addStatement("_fetcher = _fetcher.remove(%S)", prop.name)
                                    nextControlFlow("else")
                                    add("%N(", prop.name)
                                    if (lambda) {
                                        if (config) {
                                            add("cfgBlock, ")
                                        }
                                        add("childBlock)\n")
                                    } else {
                                        add("childFetcher")
                                        if (config) {
                                            add(", cfgBlock")
                                        }
                                        add(")\n")
                                    }
                                    endControlFlow()
                                }
                                .build()
                        )
                    } else {
                        addCode(
                            CodeBlock
                                .builder()
                                .apply {
                                    add("_fetcher = _fetcher.add(\n")
                                    indent()
                                    add("%S,\n", prop.name)
                                    if (lambda) {
                                        val tt = prop.targetType!!
                                        add(
                                            "%T().apply { childBlock() }.internallyGetFetcher()",
                                            tt.fetcherDslClassName,
                                        )
                                    } else {
                                        add("childFetcher")
                                    }
                                    if (config) {
                                        add(",\n%T.%L(cfgBlock)", fieldConfigUtilsClassName(ctx), cfgTranName)
                                    }
                                    unindent()
                                    add("\n)\n")
                                }
                                .build()
                        )
                    }
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addRecursiveProp(prop: ImmutableProp, config: Boolean) {
        if (!prop.isRecursive) {
            return
        }
        val (cfgDslClassName, cfgTranName) =
            if (prop.isList) {
                K_RECURSIVE_LIST_FIELD_DSL to "recursiveList"
            } else {
                K_RECURSIVE_REFERENCE_FIELD_DSL to "recursiveReference"
            }
        val cfgBlockParameter = ParameterSpec
            .builder(
                "cfgBlock",
                LambdaTypeName.get(
                    cfgDslClassName
                        .parameterizedBy(
                            prop.targetTypeName(overrideNullable = false)
                        ),
                    emptyList(),
                    UNIT
                ).copy(nullable = true)
            )
            .build()
        addFunction(
            FunSpec
                .builder(if (ctx.isNativeTarget) prop.name + "Recursive" else prop.name + '*')
                .apply {
                    if (config) {
                        addParameter(cfgBlockParameter)
                    }
                    addCode(
                        CodeBlock
                            .builder()
                            .apply {
                                add("_fetcher = _fetcher.addRecursion(\n")
                                indent()
                                add("%S,\n", prop.name)
                                if (config) {
                                    add("%T.%N(cfgBlock)\n", fieldConfigUtilsClassName(ctx), cfgTranName)
                                } else {
                                    add("null\n")
                                }
                                unindent()
                                add(")\n")
                            }
                            .build()
                    )
                }
                .build()
        )
    }

    companion object {

        val BOOLEAN_VALUES = booleanArrayOf(false, true)
    }

    private fun isKnownNonLeaf(): Boolean {
        return knownStrictTypeBranches().isNotEmpty()
    }

    private fun knownStrictTypeBranches(): List<ImmutableType> {
        if (!type.isEntity || type.inheritanceRoot == null) {
            return emptyList()
        }
        return ctx.types
            .filter { it !== type && type.isAssignableFrom(it) }
            .sortedBy { it.qualifiedName }
    }

    private fun ImmutableType.isAssignableFrom(type: ImmutableType): Boolean {
        var current: ImmutableType? = type
        while (current != null) {
            if (current === this) {
                return true
            }
            current = current.primarySuperType
        }
        return false
    }
}
