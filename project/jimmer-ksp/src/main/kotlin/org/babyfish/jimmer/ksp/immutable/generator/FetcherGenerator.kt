package org.babyfish.jimmer.ksp.immutable.generator

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import org.babyfish.jimmer.ksp.Context
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableType
import org.babyfish.jimmer.ksp.util.generatedAnnotation
import org.babyfish.jimmer.ksp.util.suppressAllAnnotation
import java.io.OutputStreamWriter

class FetcherGenerator(
    private val codeGenerator: CodeGenerator,
    private val ctx: Context,
    private val file: KSFile,
    private val modelClassDeclaration: KSClassDeclaration
) {
    fun generate() {
        val draftFileName =
            file.fileName.let {
                var lastDotIndex = it.lastIndexOf('.')
                if (lastDotIndex == -1) {
                    "${it}$FETCHER"
                } else {
                    "${it.substring(0, lastDotIndex)}$FETCHER"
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
                    addAnnotation(suppressAllAnnotation())
                    val type = ctx.typeOf(modelClassDeclaration)
                    addAnnotation(generatedAnnotation(type))
                    for (prop in type.properties.values) {
                        if (prop.isAssociation(true) &&
                            prop.targetType!!.isEntity &&
                            prop.targetType!!.className.packageName != type.className.packageName
                        ) {
                            addImport(prop.targetClassName.packageName, "by")
                        }
                    }
                    addCreateFun(type, false)
                    addCreateFun(type, true)
                    FetcherDslGenerator(ctx, type, this).generate()
                    addEmptyFetcher(type)
                }.build()
            val writer = OutputStreamWriter(it, Charsets.UTF_8)
            fileSpec.writeTo(writer)
            writer.flush()
        }
    }

    private fun FileSpec.Builder.addCreateFun(type: ImmutableType, withBase: Boolean) {
        addFunction(
            FunSpec
                .builder("by")
                .addAnnotation(generatedAnnotation(type))
                .receiver(
                    FETCHER_CREATOR_CLASS_NAME.parameterizedBy(
                        type.className
                    )
                )
                .apply {
                    if (withBase) {
                        addParameter(
                            "base",
                            FETCHER_CLASS_NAME.parameterizedBy(
                                type.className
                            ).copy(nullable = true)
                        )
                    }
                }
                .addParameter(
                    "block",
                    LambdaTypeName.get(
                        type.fetcherDslClassName,
                        emptyList(),
                        UNIT
                    )
                )
                .returns(
                    FETCHER_CLASS_NAME.parameterizedBy(
                        type.className
                    )
                )
                .addStatement(
                    "val dsl = %T(%Lempty${type.simpleName}$FETCHER)",
                    type.fetcherDslClassName,
                    if (withBase) "base ?: " else ""
                )
                .addStatement("dsl.block()")
                .addStatement("return dsl.internallyGetFetcher()")
                .build()
        )
    }

    private fun FileSpec.Builder.addEmptyFetcher(type: ImmutableType) {
        addProperty(
            PropertySpec
                .builder(
                    "empty${type.simpleName}$FETCHER",
                    FETCHER_CLASS_NAME.parameterizedBy(
                        type.className
                    ),
                    KModifier.PRIVATE
                )
                .initializer(
                    if (ctx.isNativeTarget) {
                        "run { %T; %T(%T::class) }"
                    } else {
                        "%T(%T::class.java)"
                    },
                    *(if (ctx.isNativeTarget) {
                        arrayOf<Any>(
                            type.draftClassName(producerName(ctx)),
                            FETCHER_IMPL_CLASS_NAME,
                            type.className
                        )
                    } else {
                        arrayOf<Any>(FETCHER_IMPL_CLASS_NAME, type.className)
                    })
                )
                .build()
        )
    }
}
