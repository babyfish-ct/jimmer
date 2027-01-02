package org.babyfish.jimmer.ksp.immutable.generator

import com.google.devtools.ksp.symbol.KSAnnotation
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import org.babyfish.jimmer.ksp.Context
import org.babyfish.jimmer.ksp.get
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableProp
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableType
import org.babyfish.jimmer.ksp.util.generatedAnnotation
import org.babyfish.jimmer.meta.PropId
import kotlin.reflect.KClass

class DraftImplGenerator(
    private val ctx: Context,
    private val type: ImmutableType,
    private val parent: TypeSpec.Builder
) {
    fun generate() {
        parent.addType(
            TypeSpec
                .classBuilder(DRAFT_IMPL)
                .addAnnotation(generatedAnnotation(type))
                .addSuperinterface(type.draftClassName(producerName(ctx), IMPLEMENTOR))
                .addSuperinterface(type.draftClassName)
                .addSuperinterface(DRAFT_SPI_CLASS_NAME)
                .addModifiers(KModifier.INTERNAL)
                .primaryConstructor(
                    FunSpec
                        .constructorBuilder()
                        .addParameter("ctx", DRAFT_CONTEXT_CLASS_NAME.copy(nullable = true))
                        .addParameter("base", type.className.copy(nullable = true))
                        .build()
                )
                .apply {
                    addFields()
                    addListDraftAccessors()
                    addIsLoadedProp(PropId::class)
                    addIsLoadedProp(String::class)
                    addIsVisibleProp(PropId::class)
                    addIsVisibleProp(String::class)
                    addHashCodeFuns()
                    addEqualsFuns()
                    addToStringFun()
                    for (prop in type.properties.values) {
                        addProp(prop)
                        addPropFun(prop)
                        addPropRefFun(prop)
                        addAssociatedIdProp(prop)
                    }
                    addUnloadFun(PropId::class)
                    addUnloadFun(String::class)
                    addSetFun(PropId::class)
                    addSetFun(String::class)
                    addShowFun(PropId::class)
                    addShowFun(String::class)
                    addDraftContextFun()
                    addResolveFun()
                    addIsResolveFun()
                    addCtxFun()
                    addUnwrapFun()
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addFields() {
        addProperty(
            PropertySpec
                .builder("__ctx", DRAFT_CONTEXT_CLASS_NAME.copy(nullable = true))
                .addModifiers(KModifier.PRIVATE)
                .initializer("ctx")
                .build()
        )
        addProperty(
            PropertySpec
                .builder(
                    "__base",
                    type.draftClassName(producerName(ctx), IMPL).copy(nullable = true)
                )
                .addModifiers(KModifier.PRIVATE)
                .initializer(
                    "base as %T?",
                    type.draftClassName(producerName(ctx), IMPL)
                )
                .build()
        )
        addProperty(
            PropertySpec
                .builder(
                    "__modified",
                    type.draftClassName(producerName(ctx), IMPL).copy(nullable = true)
                )
                .addModifiers(KModifier.PRIVATE)
                .mutable()
                .initializer(
                    "if (base === null) Impl() else null"
                )
                .build()
        )
        addProperty(
            PropertySpec
                .builder("__resolving", BOOLEAN)
                .addModifiers(KModifier.PRIVATE)
                .mutable()
                .initializer("false")
                .build()
        )
        addProperty(
            PropertySpec
                .builder("__resolved", type.className.copy(nullable = true))
                .addModifiers(KModifier.PRIVATE)
                .mutable()
                .initializer("null")
                .build()
        )
        addCompanionObject()
        val draftType = LIST_DRAFT_CLASS_NAME.parameterizedBy(STAR).copy(nullable = true)
        for (prop in type.propsOrderById) {
            if (prop.isList && prop.valueFieldName !== null) {
                addProperty(
                    PropertySpec.builder("__${prop.name}ListDraft", draftType)
                        .addModifiers(KModifier.PRIVATE).mutable().initializer("null").build()
                )
            }
        }
    }

    private fun TypeSpec.Builder.addIsLoadedProp(argType: KClass<*>) {
        addFunction(
            FunSpec
                .builder("__isLoaded")
                .addParameter("prop", argType)
                .returns(BOOLEAN)
                .addModifiers(KModifier.OVERRIDE)
                .addCode("return %L.__isLoaded(prop)", UNMODIFIED)
                .build()
        )
    }

    private fun TypeSpec.Builder.addListDraftAccessors() {
        addListDraftGetter()
        addListDraftSetter()
    }

    private fun TypeSpec.Builder.addListDraftGetter() {
        val draftType = LIST_DRAFT_CLASS_NAME.parameterizedBy(STAR).copy(nullable = true)
        val builder = FunSpec.builder("__getListDraft")
            .addModifiers(KModifier.OVERRIDE).addParameter("prop", PROP_ID_CLASS_NAME).returns(draftType)
        builder.beginControlFlow("return when (prop.asIndex())")
        for (prop in type.propsOrderById) {
            if (prop.isList && prop.valueFieldName !== null) {
                builder.addStatement("%L -> %N", prop.slotName, "__${prop.name}ListDraft")
            }
        }
        builder.addStatement("else -> __getListDraftByName(prop)")
        builder.endControlFlow()
        addFunction(builder.build())
        val namedBuilder = FunSpec.builder("__getListDraftByName")
            .addModifiers(KModifier.PRIVATE).addParameter("prop", PROP_ID_CLASS_NAME).returns(draftType)
        addNamedListDraftAccess(namedBuilder, false)
        addFunction(namedBuilder.build())
    }

    private fun TypeSpec.Builder.addListDraftSetter() {
        val draftType = LIST_DRAFT_CLASS_NAME.parameterizedBy(STAR).copy(nullable = true)
        val builder = FunSpec.builder("__setListDraft")
            .addModifiers(KModifier.OVERRIDE).addParameter("prop", PROP_ID_CLASS_NAME).addParameter("draft", draftType)
        builder.beginControlFlow("when (prop.asIndex())")
        for (prop in type.propsOrderById) {
            if (prop.isList && prop.valueFieldName !== null) {
                builder.addStatement("%L -> %N = draft", prop.slotName, "__${prop.name}ListDraft")
            }
        }
        builder.addStatement("else -> __setListDraftByName(prop, draft)")
        builder.endControlFlow()
        addFunction(builder.build())
        val namedBuilder = FunSpec.builder("__setListDraftByName")
            .addModifiers(KModifier.PRIVATE).addParameter("prop", PROP_ID_CLASS_NAME).addParameter("draft", draftType)
        addNamedListDraftAccess(namedBuilder, true)
        addFunction(namedBuilder.build())
    }

    private fun addNamedListDraftAccess(builder: FunSpec.Builder, setter: Boolean) {
        builder.addStatement("val name = prop.asName()")
        builder.addStatement("val namedProp = if (name !== null) __type().props[name] else null")
        if (!setter) {
            builder.addCode("return ")
        }
        builder.beginControlFlow("if (namedProp !== null)")
        if (setter) {
            builder.addStatement("__setListDraft(namedProp.id, draft)")
        } else {
            builder.addStatement("__getListDraft(namedProp.id)")
        }
        builder.nextControlFlow("else")
        if (setter) {
            builder.addStatement("throw IllegalArgumentException(%S + prop)", "Illegal list property: ")
        } else {
            builder.addStatement("null")
        }
        builder.endControlFlow()
    }

    private fun TypeSpec.Builder.addIsVisibleProp(argType: KClass<*>) {
        addFunction(
            FunSpec
                .builder("__isVisible")
                .addParameter("prop", argType)
                .returns(BOOLEAN)
                .addModifiers(KModifier.OVERRIDE)
                .addCode("return %L.__isVisible(prop)", UNMODIFIED)
                .build()
        )
    }

    private fun TypeSpec.Builder.addHashCodeFuns() {
        addFunction(
            FunSpec
                .builder("hashCode")
                .returns(INT)
                .addModifiers(KModifier.OVERRIDE)
                .addStatement("return %L.hashCode()", UNMODIFIED)
                .build()
        )
        addFunction(
            FunSpec
                .builder("__hashCode")
                .addParameter("shallow", BOOLEAN)
                .returns(INT)
                .addModifiers(KModifier.OVERRIDE)
                .addStatement("return %L.__hashCode(shallow)", UNMODIFIED)
                .build()
        )
    }

    private fun TypeSpec.Builder.addEqualsFuns() {
        addFunction(
            FunSpec
                .builder("equals")
                .addParameter("other", ANY.copy(nullable = true))
                .returns(BOOLEAN)
                .addModifiers(KModifier.OVERRIDE)
                .addStatement("return %L.equals(other)", UNMODIFIED)
                .build()
        )
        addFunction(
            FunSpec
                .builder("__equals")
                .addParameter("other", ANY.copy(nullable = true))
                .addParameter("shallow", BOOLEAN)
                .returns(BOOLEAN)
                .addModifiers(KModifier.OVERRIDE)
                .addStatement("return %L.__equals(other, shallow)", UNMODIFIED)
                .build()
        )
    }

    private fun TypeSpec.Builder.addToStringFun() {
        addFunction(
            FunSpec
                .builder("toString")
                .addModifiers(KModifier.OVERRIDE)
                .returns(STRING)
                .addCode("return %T.toString(this)", IMMUTABLE_OBJECTS_CLASS_NAME)
                .build()
        )
    }

    private fun TypeSpec.Builder.addProp(prop: ImmutableProp) {
        val mutable = prop.manyToManyViewBaseProp === null && !prop.isKotlinFormula
        addProperty(
            PropertySpec
                .builder(prop.name, prop.typeName(), KModifier.OVERRIDE)
                .mutable(mutable)
                .getter(
                    FunSpec
                        .getterBuilder()
                        .apply {
                            val idViewBaseProp = prop.idViewBaseProp
                            when {
                                idViewBaseProp !== null && prop.isList ->
                                    addCode(
                                        "return %T(%T.type, %L)",
                                        MUTABLE_ID_VIEW_CLASS_NAME,
                                        idViewBaseProp.targetType!!.draftClassName(producerName(ctx)),
                                        idViewBaseProp.name
                                    )
                                prop.isList || prop.isScalarList ->
                                    addCode(
                                        "return __ctx().toDraftList(this, %T.byIndex(%L), %L.%L, %T::class.java, %L)",
                                        PROP_ID_CLASS_NAME,
                                        prop.slotName,
                                        UNMODIFIED,
                                        prop.name,
                                        prop.targetTypeName(),
                                        prop.isAssociation(false)
                                    )
                                prop.isReference ->
                                    addCode("return __ctx().toDraftObject(%L.%L)", UNMODIFIED, prop.name)
                                else ->
                                    addCode("return %L.%L", UNMODIFIED, prop.name)
                            }
                        }
                        .build()
                )
                .apply {
                    if (mutable) {
                        setter(
                            FunSpec
                                .setterBuilder()
                                .addParameter(prop.name, prop.typeName())
                                .addCode(
                                    CodeBlock
                                        .builder()
                                        .apply {
                                            beginControlFlow("if (__resolved != null)")
                                            addStatement(
                                                "throw %T(%S)",
                                                illegalStateExceptionClass(),
                                                FROZEN_EXCEPTION_MESSAGE
                                            )
                                            endControlFlow()
                                            val idViewBaseProp = prop.idViewBaseProp
                                            if (idViewBaseProp !== null) {
                                                if (idViewBaseProp.isList || idViewBaseProp.isNullable) {
                                                    addStatement(
                                                        "%N = %L%L",
                                                        idViewBaseProp.name,
                                                        prop.name,
                                                        if (idViewBaseProp.isNullable) "?." else ".",
                                                    )
                                                    add(
                                                        CodeBlock.builder().add(
                                                            "%N { %M(it) }",
                                                            if (idViewBaseProp.isList) "map" else "let",
                                                            MAKE_ID_ONLY
                                                        ).build()
                                                    )
                                                } else {
                                                    addStatement(
                                                        "%N = %M(%L)",
                                                        idViewBaseProp.name,
                                                        MAKE_ID_ONLY,
                                                        prop.name
                                                    )
                                                }
                                            } else {
                                                if (ctx.isJvmTarget) {
                                                    ValidationGenerator(prop, this).generate()
                                                }
                                                addStatement("val __tmpModified = %L", MODIFIED)
                                                if (prop.isList || prop.isScalarList) {
                                                    addStatement(
                                                        "val __tmpList = %T.prepareListForAssignment(__ctx, %L)",
                                                        INTERNAL_TYPE_CLASS_NAME,
                                                        prop.name
                                                    )
                                                    beginControlFlow("if (__tmpModified.%L !== __tmpList)", prop.valueFieldName)
                                                    addStatement("%N = null", "__${prop.name}ListDraft")
                                                    endControlFlow()
                                                    addStatement("__tmpModified.%L = __tmpList", prop.valueFieldName)
                                                } else {
                                                    addStatement(
                                                        "__tmpModified.%L = %L",
                                                        prop.valueFieldName,
                                                        prop.name
                                                    )
                                                }
                                                prop.loadedFieldName?.let {
                                                    addStatement("__tmpModified.%L = true", it)
                                                }
                                            }
                                        }
                                        .build()
                                )
                                .build()
                        )
                    }
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addPropFun(prop: ImmutableProp) {
        if ((!prop.isAssociation(false) && !prop.isList) || prop.manyToManyViewBaseProp != null || prop.isFormula) {
            return
        }
        addFunction(
            FunSpec
                .builder(prop.name)
                .returns(prop.typeName(draft = true, overrideNullable = false))
                .addModifiers(KModifier.OVERRIDE)
                .apply {
                    addCode(
                        CodeBlock
                            .builder()
                            .apply {
                                if (prop.isNullable) {
                                    beginControlFlow(
                                        "if (!__isLoaded(%T.byIndex(%L)) || %L === null)",
                                        PROP_ID_CLASS_NAME,
                                        prop.slotName,
                                        prop.name
                                    )
                                } else {
                                    beginControlFlow(
                                        "if (!__isLoaded(%T.byIndex(%L)))",
                                        PROP_ID_CLASS_NAME,
                                        prop.slotName
                                    )
                                }
                                if (prop.isList) {
                                    addStatement("%L = mutableListOf()", prop.name)
                                } else {
                                    addStatement(
                                        "%L = %T.produce()",
                                        prop.name,
                                        prop.targetType!!.draftClassName(producerName(ctx))
                                    )
                                }
                                endControlFlow()
                                addStatement(
                                    "return %L as %T",
                                    prop.name,
                                    prop.typeName(true, overrideNullable = false)
                                )
                            }
                            .build()
                    )
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addPropRefFun(prop: ImmutableProp) {
        if (!prop.isAssociation(false) || prop.isList || prop.isFormula) {
            return
        }
        addFunction(
            FunSpec
                .builder(prop.name)
                .addModifiers(KModifier.OVERRIDE)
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
                .addStatement("%L().apply(block)", prop.name)
                .build()
        )
    }

    private fun TypeSpec.Builder.addAssociatedIdProp(prop: ImmutableProp) {
        AssociatedIdGenerator(ctx, this, true).generate(prop)
    }

    private fun TypeSpec.Builder.addUnloadFun(argType: KClass<*>) {
        addFunction(
            FunSpec
                .builder("__unload")
                .addParameter("prop", argType)
                .addModifiers(KModifier.OVERRIDE)
                .addCode(
                    CodeBlock
                        .builder()
                        .apply {
                            beginControlFlow("if (__resolved != null)")
                            addStatement(
                                "throw %T(%S)",
                                illegalStateExceptionClass(),
                                FROZEN_EXCEPTION_MESSAGE
                            )
                            endControlFlow()
                            val appender = CaseAppender(this, type, argType)
                            if (argType == PropId::class) {
                                beginControlFlow("when (prop.asIndex())")
                                appender.addIllegalCase()
                                addStatement("__unload(prop.asName())")
                            } else {
                                beginControlFlow("when (prop)")
                            }
                            for (prop in type.propsOrderById) {
                                appender.addCase(prop)
                                indent()
                                val unloadList = prop.isList && prop.baseProp === null && prop.valueFieldName !== null
                                if (unloadList) {
                                    beginControlFlow("")
                                }
                                when {
                                    prop.baseProp !== null ->
                                        addStatement(
                                            "__unload(%T.byIndex(%L))",
                                            PROP_ID_CLASS_NAME,
                                            prop.baseProp!!.slotName
                                        )
                                    prop.isKotlinFormula ->
                                        addStatement("{}")
                                    prop.loadedFieldName !== null -> {
                                        beginControlFlow("")
                                        addStatement(
                                            "%L\n.%L = %L",
                                            MODIFIED,
                                            prop.valueFieldName,
                                            if (prop.isPrimitive) {
                                                when (prop.typeName()) {
                                                    BOOLEAN -> "false"
                                                    CHAR -> "Char.MIN_VALUE"
                                                    FLOAT -> "0F"
                                                    DOUBLE -> "0.0"
                                                    else -> "0"
                                                }
                                            } else {
                                                "null"
                                            }
                                        )
                                        addStatement("%L\n.%L = false", MODIFIED, prop.loadedFieldName)
                                        endControlFlow()
                                    }
                                    else ->
                                        addStatement("%L\n.%L = null", MODIFIED, prop.valueFieldName)
                                }
                                if (unloadList) {
                                    addStatement("%N = null", "__${prop.name}ListDraft")
                                    endControlFlow()
                                }
                                unindent()
                            }
                            addElseForNonExistingProp(type, argType)
                            endControlFlow()
                        }
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addSetFun(argType: KClass<*>) {
        addFunction(
            FunSpec
                .builder("__set")
                .addParameter("prop", argType)
                .addParameter("value", ANY.copy(nullable = true))
                .addModifiers(KModifier.OVERRIDE)
                .addCode(
                    CodeBlock
                        .builder()
                        .apply {
                            val appender = CaseAppender(this, type, argType)
                            if (argType == PropId::class) {
                                beginControlFlow("when (prop.asIndex())")
                                appender.addIllegalCase()
                                addStatement("__set(prop.asName(), value)")
                            } else {
                                beginControlFlow("when (prop)")
                            }
                            for (prop in type.propsOrderById) {
                                appender.addCase(prop)
                                if (prop.isKotlinFormula || prop.manyToManyViewBaseProp != null) {
                                    add("return //%L is readonly, ignore\n", prop.name)
                                } else {
                                    add(
                                        "this.%L = value as %T?",
                                        prop.name,
                                        prop.typeName(overrideNullable = false)
                                    )
                                    if (!prop.isNullable) {
                                        add(
                                            "\n\t?: throw IllegalArgumentException(%S)",
                                            "'${prop.name} cannot be null"
                                        )
                                    }
                                    add("\n")
                                }
                            }
                            addElseForNonExistingProp(type, argType)
                            endControlFlow()
                        }
                        .build()
                )
                .build()
        )
    }

    private fun illegalStateExceptionClass(): ClassName =
        if (ctx.isNativeTarget) ClassName("kotlin", "IllegalStateException")
        else ClassName("java.lang", "IllegalStateException")

    private fun TypeSpec.Builder.addShowFun(argType: KClass<*>) {
        addFunction(
            FunSpec
                .builder("__show")
                .addParameter("prop", argType)
                .addParameter("visible", BOOLEAN)
                .addModifiers(KModifier.OVERRIDE)
                .addCode(
                    CodeBlock
                        .builder()
                        .apply {
                            beginControlFlow("if (__resolved != null)")
                            addStatement(
                                "throw %T(%S)",
                                illegalStateExceptionClass(),
                                FROZEN_EXCEPTION_MESSAGE
                            )
                            endControlFlow()
                            beginControlFlow("if (__isVisible(prop) == visible)")
                            addStatement("return")
                            endControlFlow()
                            add("val __visibility = %L.__visibility\n", MODIFIED)
                            indent()
                            add("?: %T.of(%L).also {\n", VISIBILITY_CLASS_NAME, type.properties.size)
                            indent()
                            addStatement("%L.__visibility = it", MODIFIED)
                            unindent()
                            add("}\n")
                            unindent()
                            val appender = CaseAppender(this, type, argType)
                            if (argType == PropId::class) {
                                beginControlFlow("when (prop.asIndex())")
                                appender.addIllegalCase()
                                addStatement("__show(prop.asName(), visible)")
                            } else {
                                beginControlFlow("when (prop)")
                            }
                            for (prop in type.propsOrderById) {
                                appender.addCase(prop)
                                addStatement("__visibility.show(%L, visible)", prop.slotName)
                            }
                            add("else -> throw IllegalArgumentException(\n")
                            indent()
                            add(
                                "%S + \nprop + \n%S",
                                "Illegal property " +
                                    (if (argType == String::class) "name" else "id") +
                                    ": \"",
                                "\",it does not exists"
                            )
                            unindent()
                            add("\n)\n")
                            endControlFlow()
                        }
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addDraftContextFun() {
        addFunction(
            FunSpec
                .builder("__draftContext")
                .returns(DRAFT_CONTEXT_CLASS_NAME.copy(nullable = true))
                .addModifiers(KModifier.OVERRIDE)
                .addCode("return __ctx")
                .build()
        )
    }

    private fun TypeSpec.Builder.addResolveFun() {
        addFunction(
            FunSpec
                .builder("__resolve")
                .returns(ANY)
                .addModifiers(KModifier.OVERRIDE)
                .addCode(
                    CodeBlock
                        .builder()
                        .apply {
                            addStatement("val __resolved = this.__resolved")
                            beginControlFlow("if (__resolved != null)")
                            addStatement("return __resolved")
                            endControlFlow()
                            beginControlFlow("if (__resolving)")
                            addStatement("throw %T()", CIRCULAR_REFERENCE_EXCEPTION_CLASS_NAME)
                            endControlFlow()
                            addStatement("__resolving = true")
                            addStatement("val __ctx = __ctx()")
                            beginControlFlow("try")
                            addStatement("val base = __base")
                            addStatement("var __tmpModified = __modified")
                            if (type.properties.values.any {
                                    it.valueFieldName !== null && (it.isAssociation(false) || it.isList)
                            }) {
                                beginControlFlow("if (__tmpModified === null)")
                                for (prop in type.properties.values) {
                                    if (prop.valueFieldName !== null &&
                                        (prop.isAssociation(false) || prop.isList)
                                    ) {
                                        beginControlFlow(
                                            "if (__isLoaded(%T.byIndex(%L)))",
                                            PROP_ID_CLASS_NAME,
                                            prop.slotName
                                        )
                                        addStatement("val oldValue = base!!.%L", prop.name)
                                        if (prop.isList || prop.isScalarList) {
                                            addStatement(
                                                "val newValue = __ctx.resolveList(this, %T.byIndex(%L), oldValue)",
                                                PROP_ID_CLASS_NAME,
                                                prop.slotName
                                            )
                                        } else {
                                            addStatement("val newValue = __ctx.resolveObject(oldValue)")
                                        }
                                        add("if (oldValue !== newValue)")
                                        beginControlFlow("")
                                        addStatement("this@%L.%L = newValue", DRAFT_IMPL, prop.name)
                                        endControlFlow()
                                        endControlFlow()
                                    }
                                }
                                addStatement("__tmpModified = __modified")
                                nextControlFlow("else")
                                for (prop in type.properties.values) {
                                    if (prop.valueFieldName !== null) {
                                        if (prop.isList) {
                                            addStatement(
                                                "__tmpModified.%L = __ctx.resolveList(this, %T.byIndex(%L), __tmpModified.%L)",
                                                prop.valueFieldName,
                                                PROP_ID_CLASS_NAME,
                                                prop.slotName,
                                                prop.valueFieldName
                                            )
                                        } else if (prop.isReference) {
                                            addStatement(
                                                "__tmpModified.%L = __ctx.%L(__tmpModified.%L)",
                                                prop.valueFieldName,
                                                "resolveObject",
                                                prop.valueFieldName
                                            )
                                        }
                                    }
                                }
                                endControlFlow()
                            }
                            beginControlFlow(
                                "if (base !== null && __tmpModified === null)",
                                IMMUTABLE_SPI_CLASS_NAME
                            )
                            addStatement("this.__resolved = base")
                            addStatement("return base")
                            endControlFlow()
                            for ((className, _) in type.validationMessages) {
                                addStatement("%L.validate(__tmpModified)", validatorFieldName(className))
                            }
                            addStatement("this.__resolved = __tmpModified")
                            addStatement("return __tmpModified!!")
                            nextControlFlow("finally")
                            addStatement("__resolving = false")
                            endControlFlow()
                        }
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addIsResolveFun() {
        addFunction(
            FunSpec
                .builder("__isResolved")
                .addModifiers(KModifier.OVERRIDE)
                .returns(BOOLEAN)
                .addStatement("return __resolved != null")
                .build()
        )
    }

    private fun TypeSpec.Builder.addCtxFun() {
        addFunction(
            FunSpec
                .builder("__ctx")
                .addModifiers(KModifier.PRIVATE)
                .returns(DRAFT_CONTEXT_CLASS_NAME)
                .addStatement(
                    "return __ctx ?: error(%S)",
                    "The current draft object is simple draft which does not support converting nested object to nested draft"
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addUnwrapFun() {
        addFunction(
            FunSpec
                .builder("__unwrap")
                .addModifiers(KModifier.INTERNAL)
                .returns(ANY)
                .addStatement("return __modified ?: error(%S)", "Internal bug, draft for builder must have `__modified`")
                .build()
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun TypeSpec.Builder.addCompanionObject() {
        val emailPropMap = type.properties.values
            .associateBy({it}) {
                it.validationAnnotationMirrorMultiMap["Email"]?.get(0)
            }
            .filterValues { it !== null } as Map<ImmutableProp, KSAnnotation>
        val patternPropMultiMap = type.properties.values
            .associateBy({it}) {
                it.validationAnnotationMirrorMultiMap["Pattern"] ?: emptyList()
            }
            .filterValues { it.isNotEmpty() }
        if (emailPropMap.isNotEmpty() ||
            patternPropMultiMap.isNotEmpty() ||
            type.validationMessages.isNotEmpty() ||
            type.properties.values.any { it.validationMessages.isNotEmpty() }
        ) {
            addType(
                TypeSpec
                    .companionObjectBuilder()
                    .apply {
                        if (emailPropMap.isNotEmpty()) {
                            addProperty(
                                PropertySpec
                                    .builder(DRAFT_FIELD_EMAIL_PATTERN, PATTERN_CLASS_NAME, KModifier.PRIVATE)
                                    .initializer("%T.compile(%S)", PATTERN_CLASS_NAME, EMAIL_PATTERN)
                                    .build()
                            )
                        }
                        for ((prop, patterns) in patternPropMultiMap) {
                            for (i in patterns.indices) {
                                addProperty(
                                    PropertySpec
                                        .builder(regexpPatternFieldName(prop, i), PATTERN_CLASS_NAME, KModifier.PRIVATE)
                                        .initializer("%T.compile(%S)", PATTERN_CLASS_NAME, patterns[i]["regexp"])
                                        .build()
                                )
                            }
                        }
                        for ((className, message) in type.validationMessages) {
                            addProperty(
                                PropertySpec
                                    .builder(
                                        validatorFieldName(className),
                                        VALIDATOR_CLASS_NAME.parameterizedBy(
                                            type.className
                                        ),
                                        KModifier.PRIVATE
                                    )
                                    .initializer(
                                        "%T(%T::class.java, %S, %T::class.java, null)",
                                        VALIDATOR_CLASS_NAME,
                                        className,
                                        message,
                                        type.className
                                    )
                                    .build()
                            )
                        }
                        for (prop in type.properties.values) {
                            for ((className, message) in prop.validationMessages) {
                                addProperty(
                                    PropertySpec
                                        .builder(
                                            validatorFieldName(prop, className),
                                            VALIDATOR_CLASS_NAME.parameterizedBy(
                                                prop.typeName()
                                            ),
                                            KModifier.PRIVATE
                                        )
                                        .initializer(
                                            "%T(%T::class.java, %S, %T::class.java, %T.byIndex(%L))",
                                            VALIDATOR_CLASS_NAME,
                                            className,
                                            message,
                                            type.className,
                                            PROP_ID_CLASS_NAME,
                                            prop.slotName
                                        )
                                        .build()
                                )
                            }
                        }
                    }
                    .build()
            )
        }
    }

    companion object {

        @JvmStatic
        private val MAKE_ID_ONLY =
            MemberName("org.babyfish.jimmer.kt", "makeIdOnly")
    }
}
