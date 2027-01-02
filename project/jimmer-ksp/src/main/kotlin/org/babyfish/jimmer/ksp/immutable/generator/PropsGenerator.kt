package org.babyfish.jimmer.ksp.immutable.generator

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import org.babyfish.jimmer.impl.util.StringUtil
import org.babyfish.jimmer.impl.util.StringUtil.SnakeCase
import org.babyfish.jimmer.ksp.Context
import org.babyfish.jimmer.ksp.annotation
import org.babyfish.jimmer.ksp.className
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableProp
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableType
import org.babyfish.jimmer.ksp.util.generatedAnnotation
import org.babyfish.jimmer.ksp.util.suppressAllAnnotation
import org.babyfish.jimmer.sql.Embeddable
import java.io.OutputStreamWriter

class PropsGenerator(
    private val codeGenerator: CodeGenerator,
    private val ctx: Context,
    private val file: KSFile,
    private val modelClassDeclaration: KSClassDeclaration
) {
    fun generate() {
        val outputFileName =
            file.fileName.let {
                var lastDotIndex = it.lastIndexOf('.')
                if (lastDotIndex == -1) {
                    "${it}$PROPS"
                } else {
                    "${it.substring(0, lastDotIndex)}$PROPS"
                }
            }
        codeGenerator.createNewFile(
            Dependencies(false, file),
            file.packageName.asString(),
            outputFileName
        ).use {
            val fileSpec = FileSpec
                .builder(
                    file.packageName.asString(),
                    outputFileName
                ).apply {
                    indent("    ")
                    addAnnotation(suppressAllAnnotation())
                    val type = ctx.typeOf(modelClassDeclaration)
                    addAnnotation(generatedAnnotation(type))
                    if (modelClassDeclaration.annotation(Embeddable::class) != null) {
                        for (prop in type.properties.values) {
                            addEmbeddableProp(type, prop, false)
                            addEmbeddableProp(type, prop, true)
                        }
                    } else {
                        for (prop in type.properties.values) {
                            addProp(type, prop, nonNullTable = true, outerJoin = false, isTableEx = false)
                            addProp(type, prop, nonNullTable = false, outerJoin = false, isTableEx = false)
                            if (!ctx.isNativeTarget) {
                                addProp(type, prop, nonNullTable = true, outerJoin = true, isTableEx = false)
                                addProp(type, prop, nonNullTable = false, outerJoin = true, isTableEx = false)
                            }
                            addProp(type, prop, nonNullTable = true, outerJoin = false, isTableEx = true)
                            addProp(type, prop, nonNullTable = false, outerJoin = false, isTableEx = true)
                            if (!ctx.isNativeTarget) {
                                addProp(type, prop, nonNullTable = true, outerJoin = true, isTableEx = true)
                                addProp(type, prop, nonNullTable = false, outerJoin = true, isTableEx = true)
                            }
                            addIdProp(type, prop, type.getIdPropName(prop.name), nonNullTable = true, isTableEx = false)
                            addIdProp(
                                type,
                                prop,
                                type.getIdPropName(prop.name),
                                nonNullTable = false,
                                isTableEx = false
                            )
                            addIdProp(type, prop, type.getIdPropName(prop.name), nonNullTable = true, isTableEx = true)
                            addIdProp(type, prop, type.getIdPropName(prop.name), nonNullTable = false, isTableEx = true)
                        }
                    }
                    if (type.isEntity) {
                        addRemoteId(type, false)
                        addRemoteId(type, true)
                    }
                    if (type.isEntity || type.isEmbeddable) {
                        addFetchByFun(type, false)
                        addFetchByFun(type, true)
                    }
                    addPolymorphicFunctions(type)
                    addObjectMeta(type)
                }.build()
            val writer = OutputStreamWriter(it, Charsets.UTF_8)
            fileSpec.writeTo(writer)
            writer.flush()
        }
    }

    private fun FileSpec.Builder.addProp(
        type: ImmutableType,
        prop: ImmutableProp,
        nonNullTable: Boolean,
        outerJoin: Boolean,
        isTableEx: Boolean
    ) {
        if (!prop.isDsl(isTableEx)) {
            return
        }
        if (outerJoin && !prop.isAssociation(true)) {
            return
        }
        if (nonNullTable && (prop.isAssociation(true) || prop.isNullable)) {
            return
        }
        if (isTableEx && !prop.isAssociation(true)) {
            return
        }
        if (prop.isList && prop.isAssociation(true) && !isTableEx) {
            if (!outerJoin) {
                addPropLambda(type, prop)
            }
            return
        }
        val receiverClassName = when {
            isTableEx -> K_TABLE_EX_CLASS_NAME
            prop.isAssociation(true) || prop.isNullable -> K_PROPS_CLASS_NAME
            nonNullTable -> K_NON_NULL_PROPS_CLASS_NAME
            else -> K_NULLABLE_PROPS_CLASS_NAME
        }.parameterizedBy(
            type.className
        )

        val propName = if (outerJoin) "${prop.name}?" else prop.name
        val innerFunName = when {
            outerJoin -> "outerJoin"
            prop.isAssociation(true) -> "join"
            else -> "get"
        }
        val returnTypeName =
            when {
                prop.isRemote ->
                    if (outerJoin) {
                        K_NULLABLE_REMOTE_REF
                    } else {
                        K_NON_NULL_REMOTE_REF
                    }

                prop.isAssociation(true) && isTableEx ->
                    if (outerJoin) {
                        K_NULLABLE_TABLE_EX_CLASS_NAME
                    } else {
                        K_NON_NULL_TABLE_EX_CLASS_NAME
                    }

                !prop.isList && prop.isAssociation(true) && !isTableEx ->
                    if (outerJoin) {
                        K_NULLABLE_TABLE_CLASS_NAME
                    } else {
                        K_NON_NULL_TABLE_CLASS_NAME
                    }

                prop.isEmbedded ->
                    if (nonNullTable) {
                        K_NON_NULL_EMBEDDED_PROP_EXPRESSION
                    } else {
                        K_NULLABLE_EMBEDDED_PROP_EXPRESSION
                    }

                else ->
                    if (nonNullTable) {
                        K_NON_NULL_PROP_EXPRESSION
                    } else {
                        K_NULLABLE_PROP_EXPRESSION
                    }
            }.parameterizedBy(
                prop.targetTypeName(overrideNullable = false).let {
                    if (prop.isList && !prop.isAssociation(true)) {
                        LIST.parameterizedBy(it)
                    } else {
                        it
                    }
                }
            )

        addProperty(
            PropertySpec
                .builder(propName, returnTypeName)
                .receiver(receiverClassName)
                .getter(
                    FunSpec
                        .getterBuilder()
                        .addAnnotation(generatedAnnotation(type))
                        .apply {
                            if (prop.isRemote) {
                                addCode(
                                    "return %L.protect(%L(%T.%L.unwrap()))",
                                    K_REMOTE_REF,
                                    innerFunName,
                                    type.propsClassName,
                                    StringUtil.snake(prop.name, StringUtil.SnakeCase.UPPER)
                                )
                            } else if (innerFunName == "get") {
                                addCode(
                                    "return get<%T>(%T.%L.unwrap()) as %T",
                                    prop.targetTypeName(overrideNullable = false),
                                    type.propsClassName,
                                    StringUtil.snake(prop.name, StringUtil.SnakeCase.UPPER),
                                    returnTypeName
                                )
                            } else {
                                addCode(
                                    "return %L(%T.%L.unwrap())",
                                    innerFunName,
                                    type.propsClassName,
                                    StringUtil.snake(prop.name, StringUtil.SnakeCase.UPPER)
                                )
                            }
                        }
                        .build()
                )
                .build()
        )
    }

    private fun FileSpec.Builder.addPropLambda(
        type: ImmutableType,
        prop: ImmutableProp
    ) {
        addFunction(
            FunSpec
                .builder(prop.name)
                .receiver(K_PROPS_CLASS_NAME.parameterizedBy(type.className))
                .addParameter(
                    "block",
                    LambdaTypeName.get(
                        receiver = K_IMPLICIT_SUB_QUERY_TABLE_CLASS_NAME.parameterizedBy(prop.targetClassName),
                        returnType = K_NONNULL_EXPRESSION.parameterizedBy(BOOLEAN).copy(nullable = true)
                    )
                )
                .returns(K_NONNULL_EXPRESSION.parameterizedBy(BOOLEAN).copy(nullable = true))
                .addStatement(
                    "return exists(%T.%L.unwrap(), block)",
                    type.propsClassName,
                    StringUtil.snake(prop.name, SnakeCase.UPPER)
                )
                .build()
        )
    }

    private fun FileSpec.Builder.addIdProp(
        type: ImmutableType,
        prop: ImmutableProp,
        idPropName: String?,
        nonNullTable: Boolean,
        isTableEx: Boolean
    ) {
        idPropName ?: return
        if (nonNullTable && prop.isNullable) {
            return
        }
        if (prop.isTransient || !prop.isAssociation(true) || prop.isList != isTableEx) {
            return
        }
        val receiverClassName = when {
            prop.isNullable -> K_PROPS_CLASS_NAME
            isTableEx && nonNullTable -> K_NON_NULL_TABLE_EX_CLASS_NAME
            isTableEx && !nonNullTable -> K_NULLABLE_TABLE_EX_CLASS_NAME
            !isTableEx && nonNullTable -> K_NON_NULL_TABLE_CLASS_NAME
            else -> K_NULLABLE_PROPS_CLASS_NAME
        }.parameterizedBy(
            type.className
        )
        val returnClassName = if (prop.targetType!!.idProp!!.isEmbedded) {
            if (nonNullTable) {
                K_NON_NULL_EMBEDDED_PROP_EXPRESSION
            } else {
                K_NULLABLE_EMBEDDED_PROP_EXPRESSION
            }
        } else {
            if (nonNullTable) {
                K_NON_NULL_PROP_EXPRESSION
            } else {
                K_NULLABLE_PROP_EXPRESSION
            }
        }.parameterizedBy(
            prop.targetType!!.idProp!!.typeName()
        )
        addProperty(
            PropertySpec
                .builder(idPropName, returnClassName)
                .receiver(receiverClassName)
                .getter(
                    FunSpec
                        .getterBuilder()
                        .addAnnotation(generatedAnnotation(type))
                        .addStatement(
                            "return getAssociatedId<%T>(%T.%L.unwrap()) as %T",
                            prop.targetType!!.idProp!!.targetTypeName(overrideNullable = false),
                            type.propsClassName,
                            StringUtil.snake(prop.name, StringUtil.SnakeCase.UPPER),
                            returnClassName
                        )
                        .build()
                )
                .build()
        )
    }

    private fun FileSpec.Builder.addEmbeddableProp(type: ImmutableType, prop: ImmutableProp, nullable: Boolean) {
        if (!nullable && prop.isNullable) {
            return
        }
        val receiverTypeName = if (prop.isNullable) {
            K_EMBEDDED_PROP_EXPRESSION.parameterizedBy(
                modelClassDeclaration.className()
            )
        } else {
            (if (nullable) K_NULLABLE_EMBEDDED_PROP_EXPRESSION else K_NON_NULL_EMBEDDED_PROP_EXPRESSION).parameterizedBy(
                modelClassDeclaration.className()
            )
        }
        val returnTypeName = if (prop.isEmbedded) {
            if (nullable) {
                K_NULLABLE_EMBEDDED_PROP_EXPRESSION.parameterizedBy(
                    prop.typeName(overrideNullable = false)
                )
            } else {
                K_NON_NULL_EMBEDDED_PROP_EXPRESSION.parameterizedBy(
                    prop.typeName(overrideNullable = false)
                )
            }
        } else {
            if (nullable) {
                K_NULLABLE_PROP_EXPRESSION.parameterizedBy(
                    prop.typeName(overrideNullable = false)
                )
            } else {
                K_NON_NULL_PROP_EXPRESSION.parameterizedBy(
                    prop.typeName(overrideNullable = false)
                )
            }
        }
        addProperty(
            PropertySpec
                .builder(prop.name, returnTypeName)
                .receiver(receiverTypeName)
                .getter(
                    FunSpec
                        .getterBuilder()
                        .addAnnotation(generatedAnnotation(type))
                        .apply {
                            if (prop.isEmbedded || !nullable || prop.isNullable) {
                                addStatement(
                                    "return get<%T>(%T.%L.unwrap()) as %T",
                                    prop.typeName(overrideNullable = false),
                                    type.propsClassName,
                                    StringUtil.snake(prop.name, SnakeCase.UPPER),
                                    returnTypeName
                                )
                            } else {
                                addStatement(
                                    "return get(%T.%L.unwrap())",
                                    type.propsClassName,
                                    StringUtil.snake(prop.name, SnakeCase.UPPER)
                                )
                            }
                        }
                        .build()
                )
                .build()
        )
    }

    private fun FileSpec.Builder.addRemoteId(type: ImmutableType, nullable: Boolean) {
        val returnTypeName =
            if (nullable) {
                K_NULLABLE_PROP_EXPRESSION
            } else {
                K_NON_NULL_PROP_EXPRESSION
            }.parameterizedBy(
                type.idProp!!.typeName()
            )
        addProperty(
            PropertySpec
                .builder(type.idProp!!.name, returnTypeName)
                .receiver(
                    if (nullable) {
                        K_NULLABLE_REMOTE_REF
                    } else {
                        K_NON_NULL_REMOTE_REF
                    }.parameterizedBy(
                        type.className
                    )
                )
                .getter(
                    FunSpec
                        .getterBuilder()
                        .addAnnotation(generatedAnnotation(type))
                        .addCode(
                            "return (this as %T<*>).id<%T>() as %T",
                            K_REMOTE_REF_IMPLEMENTOR,
                            type.idProp!!.targetTypeName(),
                            returnTypeName
                        )
                        .build()
                )
                .build()
        )
    }

    private fun FileSpec.Builder.addFetchByFun(type: ImmutableType, nullable: Boolean) {
        addFunction(
            FunSpec
                .builder("fetchBy")
                .addAnnotation(generatedAnnotation(type))
                .receiver(
                    if (type.isEmbeddable) {
                        if (nullable) {
                            K_NULLABLE_EMBEDDED_PROP_EXPRESSION
                        } else {
                            K_NON_NULL_EMBEDDED_PROP_EXPRESSION
                        }
                    } else {
                        if (nullable) {
                            K_NULLABLE_TABLE_CLASS_NAME
                        } else {
                            K_NON_NULL_TABLE_CLASS_NAME
                        }
                    }.parameterizedBy(type.className)
                )
                .addParameter(
                    "block",
                    LambdaTypeName.get(
                        type.fetcherDslClassName,
                        emptyList(),
                        UNIT
                    )
                )
                .returns(
                    SELECTION_CLASS_NAME.parameterizedBy(
                        type.className.copy(nullable = nullable)
                    )
                )
                .addCode(
                    "return fetch(%T(%T::class).%M(block))",
                    NEW_FETCHER_FUN_CLASS_NAME,
                    type.className,
                    MemberName(type.className.packageName, "by")
                )
                .build()
        )
    }

    private fun FileSpec.Builder.addPolymorphicFunctions(type: ImmutableType) {
        if (!isKnownNonLeaf(type)) {
            return
        }
        addTreatAsFun(type, receiverNullable = false, optional = false)
        if (!ctx.isNativeTarget) addTreatAsFun(type, receiverNullable = true, optional = false)
        addTreatAsFun(type, receiverNullable = false, optional = true)
        if (!ctx.isNativeTarget) addTreatAsFun(type, receiverNullable = true, optional = true)
        addReifiedTreatAsFun(type, receiverNullable = false, optional = false)
        if (!ctx.isNativeTarget) addReifiedTreatAsFun(type, receiverNullable = true, optional = false)
        addReifiedTreatAsFun(type, receiverNullable = false, optional = true)
        if (!ctx.isNativeTarget) addReifiedTreatAsFun(type, receiverNullable = true, optional = true)
        addInstanceOfFun(type)
        addReifiedInstanceOfFun(type)
        addExactTypeFun(type)
        addReifiedExactTypeFun(type)
    }

    private fun FileSpec.Builder.addTreatAsFun(
        type: ImmutableType,
        receiverNullable: Boolean,
        optional: Boolean
    ) {
        val typeVariable = TypeVariableName("S", type.className)
        addFunction(
            FunSpec
                .builder(if (optional) "tryTreatAs" else "treatAs")
                .addAnnotation(generatedAnnotation(type))
                .addTypeVariable(typeVariable)
                .receiver(
                    (if (ctx.isNativeTarget) {
                        K_TABLE_EX_CLASS_NAME
                    } else if (receiverNullable) {
                        K_NULLABLE_TABLE_EX_CLASS_NAME
                    } else {
                        K_NON_NULL_TABLE_EX_CLASS_NAME
                    }).parameterizedBy(type.className)
                )
                .addParameter("type", K_CLASS_CLASS_NAME.parameterizedBy(typeVariable))
                .returns(
                    (if (optional) {
                        K_NULLABLE_TABLE_EX_CLASS_NAME
                    } else {
                        K_NON_NULL_TABLE_EX_CLASS_NAME
                    }).parameterizedBy(typeVariable)
                )
                .addStatement(
                    "return %T.%L(this, type)",
                    K_POLYMORPHIC_TABLES_CLASS_NAME,
                    if (optional) "tryTreatAs" else "treatAs"
                )
                .build()
        )
    }

    private fun FileSpec.Builder.addReifiedTreatAsFun(
        type: ImmutableType,
        receiverNullable: Boolean,
        optional: Boolean
    ) {
        val typeVariable = TypeVariableName("S", type.className).copy(reified = true)
        addFunction(
            FunSpec
                .builder(if (optional) "tryTreatAs" else "treatAs")
                .addAnnotation(generatedAnnotation(type))
                .addModifiers(KModifier.INLINE)
                .addTypeVariable(typeVariable)
                .receiver(
                    (if (ctx.isNativeTarget) {
                        K_TABLE_EX_CLASS_NAME
                    } else if (receiverNullable) {
                        K_NULLABLE_TABLE_EX_CLASS_NAME
                    } else {
                        K_NON_NULL_TABLE_EX_CLASS_NAME
                    }).parameterizedBy(type.className)
                )
                .returns(
                    (if (optional) {
                        K_NULLABLE_TABLE_EX_CLASS_NAME
                    } else {
                        K_NON_NULL_TABLE_EX_CLASS_NAME
                    }).parameterizedBy(typeVariable)
                )
                .addStatement("return %L(S::class)", if (optional) "tryTreatAs" else "treatAs")
                .build()
        )
    }

    private fun FileSpec.Builder.addInstanceOfFun(type: ImmutableType) {
        addFunction(
            FunSpec
                .builder("instanceOf")
                .addAnnotation(generatedAnnotation(type))
                .receiver(K_TABLE_EX_CLASS_NAME.parameterizedBy(type.className))
                .addParameter(
                    "type",
                    K_CLASS_CLASS_NAME.parameterizedBy(WildcardTypeName.producerOf(type.className))
                )
                .returns(K_NONNULL_EXPRESSION.parameterizedBy(BOOLEAN))
                .addStatement("return %T.instanceOf(this, type)", K_POLYMORPHIC_TABLES_CLASS_NAME)
                .build()
        )
    }

    private fun FileSpec.Builder.addReifiedInstanceOfFun(type: ImmutableType) {
        val typeVariable = TypeVariableName("S", type.className).copy(reified = true)
        addFunction(
            FunSpec
                .builder("instanceOf")
                .addAnnotation(generatedAnnotation(type))
                .addModifiers(KModifier.INLINE)
                .addTypeVariable(typeVariable)
                .receiver(K_TABLE_EX_CLASS_NAME.parameterizedBy(type.className))
                .returns(K_NONNULL_EXPRESSION.parameterizedBy(BOOLEAN))
                .addStatement("return instanceOf(S::class)")
                .build()
        )
    }

    private fun FileSpec.Builder.addExactTypeFun(type: ImmutableType) {
        addFunction(
            FunSpec
                .builder("exactType")
                .addAnnotation(generatedAnnotation(type))
                .receiver(K_TABLE_EX_CLASS_NAME.parameterizedBy(type.className))
                .addParameter(
                    "type",
                    K_CLASS_CLASS_NAME.parameterizedBy(WildcardTypeName.producerOf(type.className))
                )
                .returns(K_NONNULL_EXPRESSION.parameterizedBy(BOOLEAN))
                .addStatement("return %T.exactType(this, type)", K_POLYMORPHIC_TABLES_CLASS_NAME)
                .build()
        )
    }

    private fun FileSpec.Builder.addReifiedExactTypeFun(type: ImmutableType) {
        val typeVariable = TypeVariableName("S", type.className).copy(reified = true)
        addFunction(
            FunSpec
                .builder("exactType")
                .addAnnotation(generatedAnnotation(type))
                .addModifiers(KModifier.INLINE)
                .addTypeVariable(typeVariable)
                .receiver(K_TABLE_EX_CLASS_NAME.parameterizedBy(type.className))
                .returns(K_NONNULL_EXPRESSION.parameterizedBy(BOOLEAN))
                .addStatement("return exactType(S::class)")
                .build()
        )
    }

    private fun isKnownNonLeaf(type: ImmutableType): Boolean {
        if (!type.isEntity || type.inheritanceRoot == null) {
            return false
        }
        return ctx.types.any { it !== type && type.isAssignableFrom(it) }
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

    private fun FileSpec.Builder.addObjectMeta(type: ImmutableType) {
        addType(
            TypeSpec
                .objectBuilder(type.propsClassName)
                .addAnnotation(generatedAnnotation(type))
                .apply {
                    for (prop in type.properties.values) {
                        addPropMeta(type, prop)
                    }
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addPropMeta(type: ImmutableType, prop: ImmutableProp) {
        val reference = prop.isReference && (
            !ctx.isNativeTarget || (!prop.isEmbedded && !prop.isFormula && !prop.isTransient)
        )
        val referenceList = prop.isReferenceList && (!ctx.isNativeTarget || !prop.isEmbedded)
        addProperty(
            PropertySpec
                .builder(
                    StringUtil.snake(prop.name, StringUtil.SnakeCase.UPPER),
                    when {
                        referenceList -> TYPED_PROP_REFERENCE_LIST_CLASS_NAME
                        reference -> TYPED_PROP_REFERENCE_CLASS_NAME
                        prop.isScalarList -> TYPED_PROP_SCALAR_LIST_CLASS_NAME
                        else -> TYPED_PROP_SCALAR_CLASS_NAME
                    }.parameterizedBy(
                        type.className,
                        prop.targetTypeName()
                    )
                )
                .initializer(
                    if (ctx.isNativeTarget) {
                        CodeBlock.of(
                            "%T.%L(%T.type.getProp(%S))",
                            TYPED_PROP_CLASS_NAME,
                            when {
                                referenceList -> "referenceList"
                                reference -> "reference"
                                prop.isScalarList -> "scalarList"
                                else -> "scalar"
                            },
                            type.draftClassName(producerName(ctx)),
                            prop.name
                        )
                    } else {
                        CodeBlock.of(
                            "%T.%L(%T::%N.%M())",
                            TYPED_PROP_CLASS_NAME,
                            when {
                                referenceList -> "referenceList"
                                reference -> "reference"
                                prop.isScalarList -> "scalarList"
                                else -> "scalar"
                            },
                            type.className,
                            prop.name,
                            MemberName("org.babyfish.jimmer.kt", "toImmutableProp")
                        )
                    }
                )
                .build()
        )
    }
}
