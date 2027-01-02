package org.babyfish.jimmer.ksp.immutable.generator

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import org.babyfish.jimmer.ksp.Context
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableProp
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableType
import org.babyfish.jimmer.ksp.util.generatedAnnotation
import org.babyfish.jimmer.ksp.util.suppressAllAnnotation
import java.io.OutputStreamWriter

class DraftGenerator(
    private val codeGenerator: CodeGenerator,
    private val ctx: Context,
    private val file: KSFile,
    private val modelClassDeclarations: List<KSClassDeclaration>,
    private val excludedUserTypePrefixes: List<String>
) {
    fun generate() {
        val draftFileName =
            file.fileName.let {
                var lastDotIndex = it.lastIndexOf('.')
                if (lastDotIndex == -1) {
                    "${it}$DRAFT"
                } else {
                    "${it.substring(0, lastDotIndex)}$DRAFT"
                }
            }
        codeGenerator.createNewFile(
            Dependencies(false, file),
            file.packageName.asString(),
            draftFileName
        ).use {
            val fileSpec = FileSpec
                .builder(
                    file.packageName.asString(),
                    draftFileName
                ).apply {
                    indent("    ")
                    if (ctx.isNativeTarget) {
                        addImport("org.babyfish.jimmer.runtime", "java")
                    }
                    addAnnotation(suppressAllAnnotation())
                    for (classDeclaration in modelClassDeclarations) {
                        val type = ctx.typeOf(classDeclaration)
                        if (ctx.isNativeTarget && !type.isMappedSuperclass) {
                            // Kotlin/Native has no class-based registry bootstrap, so eagerly
                            // initialize each generated producer to register its ImmutableType.
                            addProperty(
                                PropertySpec
                                    .builder("__jimmerInit${type.simpleName}", type.draftClassName(producerName(ctx)), KModifier.PRIVATE)
                                    .addAnnotation(ClassName("kotlin.native", "EagerInitialization"))
                                    .addAnnotation(
                                        AnnotationSpec.builder(ClassName("kotlin", "OptIn"))
                                            .addMember("%T::class", ClassName("kotlin", "ExperimentalStdlibApi"))
                                            .build()
                                    )
                                    .initializer("%T", type.draftClassName(producerName(ctx)))
                                    .build()
                            )
                        }
                        addType(type)
                        if (!type.isMappedSuperclass) {
                            addNewByFun(type = type, withCreator = true, withBase = false, withBlock = true)
                            addNewByFun(type = type, withCreator = true, withBase = true, withBlock = false)
                            addNewByFun(type = type, withCreator = true, withBase = true, withBlock = true)

                            addNewByFun(type = type, withCreator = false, withBase = false, withBlock = true)
                            addNewByFun(type = type, withCreator = false, withBase = true, withBlock = true)

                            addAddFun(type = type, withBase = false, withBlock = true)
                            addAddFun(type = type, withBase = true, withBlock = false)
                            addAddFun(type = type, withBase = true, withBlock = true)

                            addCopyFun(type)
                        }
                    }
                }.build()
            val writer = OutputStreamWriter(it, Charsets.UTF_8)
            fileSpec.writeTo(writer)
            writer.flush()
        }
    }

    private fun FileSpec.Builder.addType(type: ImmutableType) {
        addType(
            TypeSpec
                .interfaceBuilder("${type.simpleName}$DRAFT")
                .addTypeVariables(type.typeVariableNames)
                .addAnnotation(DSL_SCOPE_CLASS_NAME)
                .addSuperinterface(type.typeName)
                .addAnnotation(generatedAnnotation(type))
                .apply {
                    type.classDeclaration.docString
                        ?.takeIf { it.isNotBlank() }
                        ?.let {
                            addAnnotation(
                                AnnotationSpec
                                    .builder(DESCRIPTION_CLASS_NAME)
                                    .addMember("value = %S", it)
                                    .build()
                            )
                        }
                }
                .apply {
                    if (type.superTypes.isEmpty()) {
                        addSuperinterface(DRAFT_CLASS_NAME)
                    } else {
                        for (superType in type.superTypes) {
                            addSuperinterface(type.draftSuperTypeName(superType))
                        }
                    }
                }
                .apply {
                    val props = type.declaredProperties.values +
                            type.redefinedProps.values.filter { it.isGenericSourceTarget }
                    for (prop in props) {
                        if (prop.manyToManyViewBaseProp === null) {
                            addProp(prop)
                            addFun(prop)
                            addRefFun(prop)
                            addAssociatedIdProp(prop)
                        }
                    }
                    ProducerGenerator(ctx, type, this).generate()
                    if (!type.isMappedSuperclass) {
                        BuilderGenerator(ctx, type, this, excludedUserTypePrefixes).generate()
                    }
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addProp(prop: ImmutableProp) {
        addProperty(
            PropertySpec
                .builder(
                    prop.name,
                    prop.typeName()
                )
                .addModifiers(KModifier.OVERRIDE)
                .apply {
                    mutable(!prop.isKotlinFormula && !prop.isDiscriminator && prop.manyToManyViewBaseProp === null)
                    prop.propDeclaration.docString
                        ?.takeIf { it.isNotBlank() }
                        ?.let {
                            addAnnotation(
                                AnnotationSpec
                                    .builder(DESCRIPTION_CLASS_NAME)
                                    .addMember("value = %S", it)
                                    .build()
                            )
                        }
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addFun(prop: ImmutableProp) {
        if ((prop.isAssociation(false) || prop.isList) && !prop.isGenericTarget && prop.manyToManyViewBaseProp == null && !prop.isFormula && !prop.isDiscriminator) {
            addFunction(
                FunSpec
                    .builder(prop.name)
                    .addModifiers(KModifier.ABSTRACT)
                    .returns(prop.typeName(draft = true, overrideNullable = false))
                    .build()
            )
        }
    }

    private fun TypeSpec.Builder.addRefFun(prop: ImmutableProp) {
        if (!prop.isAssociation(false) || prop.isGenericTarget || prop.isList || prop.isFormula || prop.isDiscriminator) {
            return
        }
        addFunction(
            FunSpec
                .builder(prop.name)
                .addParameter(
                    ParameterSpec
                        .builder(
                            "block",
                            LambdaTypeName.get(
                                prop.typeName(draft = true, overrideNullable = false),
                                emptyList(),
                                UNIT
                            )
                        )
                        .build()
                )
                .addModifiers(KModifier.ABSTRACT)
                .build()
        )
    }

    private fun TypeSpec.Builder.addAssociatedIdProp(prop: ImmutableProp) {
        AssociatedIdGenerator(ctx, this, false).generate(prop)
    }

    private fun FileSpec.Builder.addAddFun(type: ImmutableType, withBase: Boolean, withBlock: Boolean) {
        val receiverTypeName = MUTABLE_LIST.parameterizedBy(
            type.draftClassName
        )
        addFunction(
            FunSpec
                .builder("addBy")
                .addAnnotation(generatedAnnotation(type))
                .receiver(receiverTypeName)
                .apply {
                    if (withBase) {
                        addParameter(
                            ParameterSpec
                                .builder(
                                    "base",
                                    type.className.copy(nullable = true)
                                )
                                .build()
                        )
                    }
                    addParameter(
                        ParameterSpec
                            .builder("resolveImmediately", BOOLEAN)
                            .defaultValue("false")
                            .build()
                    )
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
                .returns(receiverTypeName)
                .addStatement(
                    "add(%T.produce(${produceParams(withBase, withBlock)}) as %T)",
                    type.draftClassName(producerName(ctx)),
                    type.draftClassName
                )
                .addStatement("return this")
                .build()
        )
    }

    private fun FileSpec.Builder.addNewByFun(
        type: ImmutableType,
        withCreator: Boolean,
        withBase: Boolean,
        withBlock: Boolean
    ) {
        addFunction(
            FunSpec
                .builder(if (withCreator) "by" else type.simpleName)
                .addAnnotation(generatedAnnotation(type))
                .apply {
                    if (withCreator) {
                        receiver(IMMUTABLE_CREATOR_CLASS_NAME.parameterizedBy(type.className))
                    }
                    if (withBase) {
                        addParameter(
                            ParameterSpec
                                .builder("base", type.className.copy(nullable = true))
                                .build()
                        )
                    }
                    addParameter(
                        ParameterSpec
                            .builder("resolveImmediately", BOOLEAN)
                            .defaultValue("false")
                            .build()
                    )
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
                .addStatement(
                    "return %T.produce(${produceParams(withBase, withBlock)})",
                    type.draftClassName(producerName(ctx))
                )
                .build()
        )
    }

    private fun FileSpec.Builder.addCopyFun(type: ImmutableType) {
        addFunction(
            FunSpec
                .builder("copy")
                .addAnnotation(generatedAnnotation(type))
                .receiver(type.className)
                .addParameter(
                    ParameterSpec
                        .builder("resolveImmediately", BOOLEAN)
                        .defaultValue("false")
                        .build()
                )
                .addParameter(
                    "block",
                    LambdaTypeName.get(
                        type.draftClassName,
                        emptyList(),
                        UNIT
                    )
                )
                .returns(type.className)
                .addCode(
                    if (ctx.isNativeTarget) {
                        "return %T.%L.produce(this, resolveImmediately, block)"
                    } else {
                        "return %T.`$`.produce(this, resolveImmediately, block)"
                    },
                    type.draftClassName,
                    *if (ctx.isNativeTarget) arrayOf(producerName(ctx)) else emptyArray<Any>()
                )
                .build()
        )
    }

    private fun produceParams(withBase: Boolean, withBlock: Boolean) = buildString {
        append(if (withBase) "base" else "null")
        append(", resolveImmediately")
        if (withBlock) append(", block")
    }
}
