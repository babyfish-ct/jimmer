package org.babyfish.jimmer.ksp.dto

import com.google.devtools.ksp.getClassDeclarationByName
import com.google.devtools.ksp.getDeclaredFunctions
import com.google.devtools.ksp.getDeclaredProperties
import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassifierReference
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSParenthesizedReference
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeParameter
import com.google.devtools.ksp.symbol.KSTypeReference
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.ksp.toAnnotationSpec
import org.babyfish.jimmer.client.ApiIgnore
import org.babyfish.jimmer.client.meta.Doc
import org.babyfish.jimmer.dto.compiler.*
import org.babyfish.jimmer.dto.compiler.Anno.*
import org.babyfish.jimmer.dto.compiler.PropConfig.PathNode
import org.babyfish.jimmer.dto.compiler.PropConfig.Predicate
import org.babyfish.jimmer.dto.compiler.PropConfig.Predicate.*
import org.babyfish.jimmer.impl.util.StringUtil
import org.babyfish.jimmer.impl.util.StringUtil.SnakeCase
import org.babyfish.jimmer.ksp.Context
import org.babyfish.jimmer.ksp.annotation
import org.babyfish.jimmer.ksp.client.DocMetadata
import org.babyfish.jimmer.ksp.fullName
import org.babyfish.jimmer.ksp.get
import org.babyfish.jimmer.ksp.getEnumListArgument
import org.babyfish.jimmer.ksp.immutable.generator.*
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableProp
import org.babyfish.jimmer.ksp.immutable.meta.ImmutableType
import org.babyfish.jimmer.ksp.util.ConverterMetadata
import org.babyfish.jimmer.ksp.util.GenericParser
import org.babyfish.jimmer.ksp.util.fastResolve
import org.babyfish.jimmer.ksp.util.generatedAnnotation
import java.io.OutputStreamWriter
import java.util.*
import kotlin.math.min

class DtoGenerator private constructor(
    val ctx: Context,
    private val docMetadata: DocMetadata,
    private val mutable: Boolean,
    val dtoType: DtoType<ImmutableType, ImmutableProp>,
    private val codeGenerator: CodeGenerator?,
    private val parent: DtoGenerator?,
    private val innerClassName: String?,
    private val polymorphicSuperInterfaceName: TypeName? = null,
    private val polymorphicBranch: Boolean = false,
    private val polymorphicBranchKind: DtoPolymorphicBranch.Kind? = null,
) {
    private val root: DtoGenerator = parent?.root ?: this

    private val document: Document = Document()

    private val useSiteTargetMap = mutableMapOf<String, Set<AnnotationSpec.UseSiteTarget>>()

    private val interfacePropNames = abstractPropNames(ctx, dtoType).let {
        if (polymorphicBranch) {
            it + parent!!.dtoType.props.map { prop -> prop.name }
        } else {
            it
        }
    }

    init {
        if ((codeGenerator === null) == (parent === null)) {
            throw IllegalArgumentException("The nullity values of `codeGenerator` and `parent` cannot be same")
        }
        if ((parent === null) != (innerClassName === null)) {
            throw IllegalArgumentException("The nullity values of `parent` and `innerClassName` must be same")
        }
    }

    private var _typeBuilder: TypeSpec.Builder? = null

    constructor(
        ctx: Context,
        docMetadata: DocMetadata,
        mutable: Boolean,
        dtoType: DtoType<ImmutableType, ImmutableProp>,
        codeGenerator: CodeGenerator?,
    ) : this(ctx, docMetadata, mutable, dtoType, codeGenerator, null, null)

    val typeBuilder: TypeSpec.Builder
        get() = _typeBuilder ?: error("Type builder is not ready")

    internal fun classLiteral(type: TypeName): CodeBlock =
        if (ctx.isNativeTarget) CodeBlock.of("%T::class", type)
        else CodeBlock.of("%T::class.java", type)

    internal fun platformClassCode(type: TypeName): CodeBlock =
        if (ctx.isNativeTarget) CodeBlock.of("platformClassOf(%T::class)", type)
        else CodeBlock.of("%T::class.java", type)

    fun getDtoClassName(nestedSimpleName: String? = null): ClassName {
        if (innerClassName !== null) {
            val list: MutableList<String> = ArrayList()
            collectNames(list)
            return ClassName(
                root.dtoType.packageName,
                list[0],
                *list.subList(1, list.size).let {
                    if (nestedSimpleName == null) {
                        it
                    } else {
                        it.toMutableList() + nestedSimpleName
                    }
                }.toTypedArray()
            )
        }
        if (nestedSimpleName == null) {
            return ClassName(
                root.dtoType.packageName,
                dtoType.name!!
            )
        }
        return ClassName(
            root.dtoType.packageName,
            dtoType.name!!,
            nestedSimpleName
        )
    }

    fun generate(allFiles: List<KSFile>) {
        if (dtoType.polymorphism != null) {
            generatePolymorphic(allFiles)
            return
        }
        if (codeGenerator != null) {
            codeGenerator.createNewFile(
                Dependencies(true, *allFiles.toTypedArray()),
                root.dtoType.packageName,
                dtoType.name!!
            ).use {
                val fileSpec = FileSpec
                    .builder(
                        root.dtoType.packageName,
                        dtoType.name!!
                    ).apply {
                        indent("    ")
                        addImports()
                        val builder = TypeSpec
                            .classBuilder(dtoType.name!!)
                            .apply {
                                if (!polymorphicBranch) {
                                    addModifiers(KModifier.OPEN)
                                }
                            }
                        if (parent == null) {
                            builder.addAnnotation(generatedAnnotation(dtoType.dtoFile, mutable))
                        }
                        builder.addTypeAnnotations()
                        _typeBuilder = builder
                        try {
                            addDoc()
                            addMembers()
                            addType(builder.build())
                            addExtensions()
                            if (parent == null) {
                                addNativeDtoEagerInitialization()
                            }
                        } finally {
                            _typeBuilder = null
                        }
                    }.build()
                val writer = OutputStreamWriter(it, Charsets.UTF_8)
                fileSpec.writeTo(writer)
                writer.flush()
            }
        } else if (innerClassName !== null && parent !== null) {
            val builder = TypeSpec
                .classBuilder(innerClassName)
                .apply {
                    if (!polymorphicBranch) {
                        addModifiers(KModifier.OPEN)
                    } else {
                        addAnnotation(
                            AnnotationSpec
                                .builder(GENERATED_POLYMORPHIC_DTO_BRANCH_CLASS_NAME)
                                .addMember("%T::class", polymorphicSuperInterfaceName!!)
                                .build()
                        )
                    }
                }
                .addAnnotation(generatedAnnotation())
            builder.addTypeAnnotations()
            _typeBuilder = builder
            try {
                addDoc()
                addMembers()
                parent.typeBuilder.addType(builder.build())
            } finally {
                _typeBuilder = null
            }
        }
    }

    private fun generatePolymorphic(allFiles: List<KSFile>) {
        if (!dtoType.baseType.isEntity) {
            throw DtoException("Polymorphic DTO generation is only supported for entity types")
        }
        if (codeGenerator != null) {
            codeGenerator.createNewFile(
                Dependencies(true, *allFiles.toTypedArray()),
                root.dtoType.packageName,
                dtoType.name!!
            ).use {
                val fileSpec = FileSpec
                    .builder(
                        root.dtoType.packageName,
                        dtoType.name!!
                    ).apply {
                        indent("    ")
                        addImports()
                        addType(buildPolymorphicType())
                        addExtensions(includeBlockConverter = false)
                        addNativeDtoEagerInitialization()
                    }.build()
                val writer = OutputStreamWriter(it, Charsets.UTF_8)
                fileSpec.writeTo(writer)
                writer.flush()
            }
        } else if (innerClassName !== null && parent !== null) {
            parent.typeBuilder.addType(buildPolymorphicType())
        }
    }

    private fun buildPolymorphicType(): TypeSpec {
        val builder = TypeSpec
            .interfaceBuilder(innerClassName ?: dtoType.name!!)
            .apply {
                if (dtoType.modifiers.contains(DtoModifier.SEALED)) {
                    addModifiers(KModifier.SEALED)
                }
            }
            .addAnnotation(
                if (parent == null) {
                    generatedAnnotation(dtoType.dtoFile, mutable)
                } else {
                    generatedAnnotation()
                }
            )
        builder.addTypeAnnotations()
        _typeBuilder = builder
        try {
            addDoc()
            addPolymorphicMembers()
            return builder.build()
        } finally {
            _typeBuilder = null
        }
    }

    private fun FileSpec.Builder.addImports() {
        val packages = sortedSetOf<String>().also {
            collectImports(dtoType, it)
        }
        for (pkg in packages) {
            addImport(pkg, "by")
        }
        if (ctx.isNativeTarget) {
            addImport("org.babyfish.jimmer.compat", "platformClassOf")
        }
    }

    private fun FileSpec.Builder.addNativeDtoEagerInitialization() {
        if (!ctx.isNativeTarget || dtoType.modifiers.contains(DtoModifier.SPECIFICATION)) {
            return
        }
        addProperty(
            PropertySpec
                .builder(
                    "__jimmerInitDto_${dtoType.name}",
                    ANY
                )
                .addModifiers(KModifier.PRIVATE)
                .addAnnotation(ClassName("kotlin.native", "EagerInitialization"))
                .addAnnotation(
                    AnnotationSpec
                        .builder(Suppress::class)
                        .addMember("%S", "DEPRECATION")
                        .build()
                )
                .addAnnotation(
                    AnnotationSpec
                        .builder(ClassName("kotlin", "OptIn"))
                        .addMember("%T::class", ClassName("kotlin", "ExperimentalStdlibApi"))
                        .build()
                )
                .initializer(
                    CodeBlock
                        .builder()
                        .add("run {\n")
                        .indent()
                        .addStatement(
                            "%T",
                            dtoType.baseType.draftClassName(producerName(ctx))
                        )
                        .addStatement("%T.METADATA", getDtoClassName())
                        .unindent()
                        .add("}")
                        .build()
                )
                .build()
        )
    }

    private fun collectImports(
        dtoType: DtoType<ImmutableType, ImmutableProp>,
        packages: SortedSet<String>,
    ) {
        packages += dtoType.baseType.className.packageName
        for (prop in dtoType.dtoProps) {
            val targetType = prop.targetType
            if (targetType !== null && (!prop.isRecursive || targetType.isFocusedRecursion)) {
                collectImports(targetType, packages)
            } else {
                prop.baseProp.targetType?.className?.packageName?.let {
                    packages += it
                }
            }
        }
        for (foldProp in dtoType.foldProps) {
            collectImports(foldProp.targetType, packages)
        }
        dtoType.polymorphism?.let { polymorphism ->
            polymorphism.defaultBranch?.let {
                collectImports(it.dtoType, packages)
            }
            for (branch in polymorphism.typeBranches) {
                collectImports(branch.dtoType, packages)
            }
        }
    }

    private fun TypeSpec.Builder.addTypeAnnotations() {
        for (anno in dtoType.baseType.classDeclaration.annotations) {
            if (isCopyableAnnotation(anno, dtoType.annotations)) {
                addAnnotation(anno.toAnnotationSpec())
            }
        }
        for (anno in dtoType.annotations) {
            if (anno.qualifiedName != KOTLIN_DTO_TYPE_NAME) {
                addAnnotation(annotationOf(anno, ctx.resolver, native = ctx.isNativeTarget))
            }
        }
    }

    private fun addJsonBinding() {
        val dto = getDtoClassName()
        val generated = dto.nestedClass("__JsonBinding")
        typeBuilder.addAnnotation(AnnotationSpec.builder(org.babyfish.jimmer.json.DtoJsonBinding.Generated::class)
            .addMember("%T::class", generated).build())
        val polymorphism = dtoType.polymorphism
        val discriminator = if (isPolymorphicInputRoot) {
            selectedPolymorphicInputDiscriminatorProp(dtoType)?.name ?: rootDiscriminatorPropName
        } else null
        val defaultSubtype = if (discriminator != null) polymorphism?.defaultBranch?.className else null
        val binding = TypeSpec.classBuilder(generated.simpleName)
            .superclass(org.babyfish.jimmer.json.DtoJsonBinding::class)
            .addSuperclassConstructorParameter("%T::class.java", dto)
            .addSuperclassConstructorParameter(if (discriminator == null) CodeBlock.of("null") else CodeBlock.of("%S", discriminator))
            .addSuperclassConstructorParameter(defaultSubtype?.let { CodeBlock.of("%T::class.java", dto.nestedClass(it)) } ?: CodeBlock.of("null"))
            .addSuperclassConstructorParameter(
                if (polymorphicBranch && DtoModifier.INPUT in dtoType.modifiers)
                    CodeBlock.of("%T::class.java", polymorphicSuperInterfaceName!!)
                else CodeBlock.of("null")
            )
        val init = CodeBlock.builder()
        if (discriminator != null && polymorphism != null) {
            for (branch in polymorphism.typeBranches) {
                init.addStatement("subtype(%S, %T::class.java)",
                    branch.targetType?.discriminatorValue ?: branch.className, dto.nestedClass(branch.className))
            }
        }
        for (prop in dtoType.props) {
            val name = prop.name
            val getter = if (name.length > 2 && name.startsWith("is") && name[2] !in 'a'..'z') name
                         else "get" + name.replaceFirstChar { it.uppercaseChar() }
            val loaded = if (polymorphism == null && statePropName(prop, false) != null)
                CodeBlock.of("{ obj -> (obj as %T).%N }", dto, StringUtil.identifier("is", name, "Loaded"))
            else CodeBlock.of("null")
            val included = !isJsonIgnored(prop)
            init.addStatement("property(%S, %S, %L, %L, { obj -> (obj as %T).%N }, %L)",
                name, getter, included, included, dto, name, loaded)
        }
        binding.addInitializerBlock(init.build())
        if (polymorphism == null) {
            val create = FunSpec.builder("create").addModifiers(KModifier.OVERRIDE)
                .addAnnotation(AnnotationSpec.builder(Suppress::class).addMember("%S", "UNCHECKED_CAST").build())
                .addParameter("values", MAP.parameterizedBy(STRING, ANY.copy(nullable = true)))
                .returns(dto)
            if (isBuilderRequired) {
                create.addStatement("val target = %T()", dto.nestedClass("Builder"))
                for (prop in dtoType.props) {
                    if (!isJsonIgnored(prop)) {
                        create.beginControlFlow("if (values.containsKey(%S))", prop.name)
                            .addStatement("target.%N(values[%S] as %T)", prop.name, prop.name, propTypeName(prop))
                            .endControlFlow()
                    }
                }
                create.addStatement("return target.build()")
            } else {
                val args = CodeBlock.builder().add("return %T(\n", dto).indent()
                for (prop in dtoType.props) {
                    val type = propTypeName(prop)
                    val ignored = isJsonIgnored(prop)
                    val defaultValue = when {
                        prop is UserProp && prop.defaultValueText != null -> prop.defaultValueText
                        isGeneratedNullable(prop) -> "null"
                        type == BOOLEAN -> "false"
                        else -> null
                    }
                    if (ignored && defaultValue != null) continue
                    args.add("%N = ", prop.name)
                    if (ignored) {
                        args.add("error(%S)", "Missing required property " + prop.name)
                    } else {
                        if (defaultValue != null && defaultValue != "null") args.add("if (values.containsKey(%S)) ", prop.name)
                        args.add("values[%S] as %T", prop.name, type)
                        if (defaultValue != null && defaultValue != "null") args.add(" else %L", defaultValue)
                    }
                    args.add(",\n")
                }
                create.addCode(args.unindent().add(")\n").build())
            }
            binding.addFunction(create.build())
        }
        typeBuilder.addType(binding.build())
    }

    private val isPolymorphicInputRoot: Boolean
        get() = dtoType.modifiers.contains(DtoModifier.INPUT) &&
                dtoType.polymorphism !== null &&
                dtoType.baseType.isEntity

    private fun selectedPolymorphicInputDiscriminatorProp(
        dtoType: DtoType<ImmutableType, ImmutableProp>
    ): DtoProp<ImmutableType, ImmutableProp>? {
        if (!dtoType.modifiers.contains(DtoModifier.INPUT) ||
            !dtoType.baseType.isEntity ||
            dtoType.baseType.inheritanceRoot === null
        ) {
            return null
        }
        var result: DtoProp<ImmutableType, ImmutableProp>? = null
        for (prop in dtoType.props) {
            if (prop is DtoProp<*, *>) {
                val dtoProp = prop.asDtoProp()
                if (dtoProp.nextProp === null && dtoProp.baseProp.isDiscriminator) {
                    val old = result
                    if (old !== null && old.name != dtoProp.name) {
                        throw DtoException(
                            "Discriminator property cannot be selected by polymorphic input DTO " +
                                    "\"${dtoType.name}\" more than once"
                        )
                    }
                    result = dtoProp
                }
            }
        }
        return result
    }

    private val rootDiscriminatorPropName: String?
        get() = polymorphicRootType.properties.values.firstOrNull { it.isDiscriminator }?.name

    private fun addDoc() {
        (document.value ?: baseDocString)?.let {
            typeBuilder.addAnnotation(
                AnnotationSpec
                    .builder(DESCRIPTION_CLASS_NAME)
                    .addMember("value = %S", it)
                    .build()
            )
        }
    }

    private fun addMembers() {
        if (!ctx.isNativeTarget) {
            addJsonBinding()
        }
        val isSpecification = dtoType.modifiers.contains(DtoModifier.SPECIFICATION)
        if (polymorphicSuperInterfaceName != null) {
            typeBuilder.addSuperinterface(polymorphicSuperInterfaceName)
        } else if (isImpl && dtoType.baseType.isEntity) {
            typeBuilder.addSuperinterface(
                when {
                    isSpecification ->
                        K_SPECIFICATION_CLASS_NAME

                    dtoType.modifiers.contains(DtoModifier.INPUT) ->
                        INPUT_CLASS_NAME

                    else ->
                        VIEW_CLASS_NAME
                }.parameterizedBy(
                    dtoType.baseType.className
                )
            )
        }
        if (isImpl && dtoType.baseType.isEmbeddable) {
            typeBuilder.addSuperinterface(
                EMBEDDED_DTO_CLASS_NAME.parameterizedBy(
                    dtoType.baseType.className
                )
            )
        }
        for (typeRef in dtoType.superInterfaces) {
            typeBuilder.addSuperinterface(typeName(typeRef))
        }
        if (isHibernateValidatorEnhancementRequired) {
            typeBuilder.addSuperinterface(HIBERNATE_VALIDATOR_ENHANCED_BEAN)
        }

        addPrimaryConstructor()
        if (!isSpecification) {
            addConverterConstructor()
        }

        for (prop in dtoType.props) {
            addProp(prop)
            if (prop is DtoProp<*, *>) {
                addStateProp(prop.asDtoProp())
            }
        }
        if (isSpecification) {
            addEntityType()
            addApplyTo()
        } else {
            addToEntity()
            addToEntityEx()
            addToEntityImpl()
        }

        for (prop in dtoType.dtoProps) {
            typeBuilder.addSpecificationConverter(prop)
        }

        typeBuilder.addCopy()
        typeBuilder.addHashCode()
        typeBuilder.addEquals()
        typeBuilder.addToString()

        if (!isSpecification && (!polymorphicBranch || hasAccessorFields())) {
            typeBuilder.addType(
                TypeSpec
                    .companionObjectBuilder()
                    .addAnnotation(generatedAnnotation())
                    .apply {
                        if (!polymorphicBranch) {
                            addMetadata()
                        }
                        for (prop in dtoType.dtoProps) {
                            addAccessorField(prop)
                        }
                        for (prop in dtoType.foldProps) {
                            addFoldNullGuardAccessorField(prop)
                        }
                    }
                    .build()
            )
        }

        for (prop in dtoType.dtoProps) {
            val targetType = prop.targetType ?: continue
            if (!prop.isRecursive || targetType.isFocusedRecursion) {
                DtoGenerator(
                    ctx,
                    docMetadata,
                    mutable,
                    targetType,
                    null,
                    this,
                    targetSimpleName(prop)
                ).generate(emptyList())
            }
        }
        for (foldProp in dtoType.foldProps) {
            DtoGenerator(
                ctx,
                docMetadata,
                mutable,
                foldProp.targetType,
                null,
                this,
                targetSimpleName(foldProp)
            ).generate(emptyList())
        }

        if (isHibernateValidatorEnhancementRequired) {
            typeBuilder.addHibernateValidatorEnhancement(false)
            typeBuilder.addHibernateValidatorEnhancement(true)
        }
        if (isBuilderRequired) {
            InputBuilderGenerator(this).generate()
        }
    }

    private fun addPolymorphicMembers() {
        if (!ctx.isNativeTarget) {
            addJsonBinding()
        }
        typeBuilder.addSuperinterface(
            (if (dtoType.modifiers.contains(DtoModifier.INPUT)) {
                INPUT_CLASS_NAME
            } else {
                VIEW_CLASS_NAME
            }).parameterizedBy(dtoType.baseType.className)
        )
        for (typeRef in dtoType.superInterfaces) {
            typeBuilder.addSuperinterface(typeName(typeRef))
        }
        if (isHibernateValidatorEnhancementRequired) {
            typeBuilder.addSuperinterface(HIBERNATE_VALIDATOR_ENHANCED_BEAN)
        }
        for (prop in dtoType.props) {
            typeBuilder.addAccessorDeclaration(prop)
        }
        if (isFoldTarget) {
            typeBuilder.addFunction(FunSpec.builder("__applyTo")
                .addModifiers(KModifier.ABSTRACT)
                .addParameter("draft", dtoType.baseType.draftClassName).build())
            typeBuilder.addFunction(FunSpec.builder("__entityType")
                .addModifiers(KModifier.ABSTRACT)
                .returns(IMMUTABLE_TYPE_CLASS_NAME).build())
        }
        val polymorphism = dtoType.polymorphism ?: error("Internal bug: no DTO polymorphism")
        // 先把所有 branch DtoGenerator 构造出来(只 new, 不 generate()),
        // 让 addPolymorphicMetadata 能用 branch 实例算 inner DTO 路径 —
        // 关键是 this=branch 时 collectNames 走 parent=outer 递归拼出
        // "Outer.Branch.TargetOf_xxx" 物理正确路径,而不是 outer context 漏 branch。
        val superInterfaceName = getDtoClassName()
        val branchGenerators = LinkedHashMap<DtoPolymorphicBranch<ImmutableType, ImmutableProp>, DtoGenerator>()
        polymorphism.defaultBranch?.let {
            branchGenerators[it] = createPolymorphicBranch(it, superInterfaceName)
        }
        for (branch in polymorphism.typeBranches) {
            branchGenerators[branch] = createPolymorphicBranch(branch, superInterfaceName)
        }
        typeBuilder.addType(
            TypeSpec
                .companionObjectBuilder()
                .addAnnotation(generatedAnnotation())
                .apply {
                    addPolymorphicMetadata(polymorphism, branchGenerators)
                }
                .build()
        )
        for (branchGen in branchGenerators.values) {
            branchGen.generate(emptyList())
        }
    }

    private fun createPolymorphicBranch(
        branch: DtoPolymorphicBranch<ImmutableType, ImmutableProp>,
        superInterfaceName: TypeName,
    ): DtoGenerator =
        DtoGenerator(
            ctx,
            docMetadata,
            mutable,
            dtoType.mergedWith(branch.dtoType),
            null,
            this,
            branch.className,
            superInterfaceName,
            true,
            branch.kind
        )

    private fun FileSpec.Builder.addExtensions(includeBlockConverter: Boolean = true) {
        if (!dtoType.modifiers.contains(DtoModifier.SPECIFICATION)) {
            addToEntities()
            if (includeBlockConverter) {
                addToEntitiesEx()
            }
        }
    }

    private fun TypeSpec.Builder.addMetadata() {
        addProperty(
            PropertySpec
                .builder(
                    "METADATA",
                    DTO_METADATA_CLASS_NAME.parameterizedBy(
                        dtoType.baseType.className,
                        getDtoClassName()
                    )
                )
                .apply {
                    if (!ctx.isNativeTarget) {
                        addAnnotation(JVM_STATIC_CLASS_NAME)
                    }
                }
                .initializer(
                    CodeBlock
                        .builder()
                        .apply {
                            add("\n")
                            indent()
                            add(
                                "%T<%T, %T>(\n",
                                DTO_METADATA_CLASS_NAME,
                                dtoType.baseType.className, getDtoClassName()
                            )
                            indent()
                            add(classLiteral(getDtoClassName()))
                            add(",\n")
                            metadataFetcherExpr()
                            if (ctx.isNativeTarget) {
                                add(",\n{ %T(it) }\n", getDtoClassName())
                            } else {
                                add(",\n::%T\n", getDtoClassName())
                            }
                            unindent()
                            add(")")
                            unindent()
                        }
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addPolymorphicMetadata(
        polymorphism: DtoPolymorphism<ImmutableType, ImmutableProp>,
        branchGenerators: Map<DtoPolymorphicBranch<ImmutableType, ImmutableProp>, DtoGenerator>,
    ) {
        addProperty(
            PropertySpec
                .builder(
                    "METADATA",
                    DTO_METADATA_CLASS_NAME.parameterizedBy(
                        dtoType.baseType.className,
                        getDtoClassName()
                    )
                )
                .apply {
                    if (!ctx.isNativeTarget) {
                        addAnnotation(JVM_FIELD_CLASS_NAME)
                    }
                }
                .initializer(
                    CodeBlock
                        .builder()
                        .apply {
                            add("\n")
                            indent()
                            add(
                                "%T<%T, %T>(\n",
                                DTO_METADATA_CLASS_NAME,
                                dtoType.baseType.className,
                                getDtoClassName()
                            )
                            indent()
                            add(classLiteral(getDtoClassName()))
                            add(",\n")
                            metadataFetcherExpr(branchGenerators)
                            add(",\n")
                            polymorphicConverterExpr(polymorphism)
                            add("\n")
                            unindent()
                            add(")")
                            unindent()
                        }
                        .build()
                )
                .build()
        )
    }

    private fun CodeBlock.Builder.metadataFetcherExpr(
        branchGenerators: Map<DtoPolymorphicBranch<ImmutableType, ImmutableProp>, DtoGenerator> = emptyMap(),
        sourceDtoType: DtoType<ImmutableType, ImmutableProp> = dtoType,
    ) {
        add(
            "%T(%T::class).by {\n",
            NEW_FETCHER_FUN_CLASS_NAME,
            sourceDtoType.baseType.className
        )
        indent()
        addFetcherFields(sourceDtoType)
        if (sourceDtoType === dtoType) {
            dtoType.polymorphism?.let { polymorphism ->
                for (branch in polymorphism.typeBranches) {
                    addPolymorphicTypeFetcherBranch(branch, branchGenerators.getValue(branch))
                }
            }
        }
        unindent()
        add("}")
    }

    private fun CodeBlock.Builder.addFetcherFields(
        sourceDtoType: DtoType<ImmutableType, ImmutableProp>,
        owner: DtoGenerator = this@DtoGenerator,
    ) {
        for (prop in sourceDtoType.dtoProps) {
            if (prop.nextProp === null) {
                addFetcherField(prop, owner)
            }
        }
        for (hiddenFlatProp in sourceDtoType.hiddenFlatProps) {
            if (!hiddenFlatProp.baseProp.isId) {
                addHiddenFetcherField(hiddenFlatProp, owner)
            }
        }
        for (foldProp in sourceDtoType.foldProps) {
            val foldOwner = owner.foldGenerator(foldProp)
            addFoldFetcherFields(foldProp.targetType, foldOwner)
        }
    }

    private fun CodeBlock.Builder.addPolymorphicTypeFetcherBranch(
        branch: DtoPolymorphicBranch<ImmutableType, ImmutableProp>,
        branchGen: DtoGenerator,
    ) {
        val targetType = branch.targetType ?: error("Internal bug: default branch cannot be rendered as type branch")
        if (targetType == dtoType.baseType) {
            addFetcherFields(branch.dtoType, branchGen)
            return
        }
        add("forType(%T::class) {\n", targetType.className)
        indent()
        addFetcherFields(branch.dtoType, branchGen)
        unindent()
        add("}\n")
    }

    private fun CodeBlock.Builder.polymorphicConverterExpr(
        polymorphism: DtoPolymorphism<ImmutableType, ImmutableProp>,
    ) {
        add("{ base ->\n")
        indent()
        if (ctx.isNativeTarget) {
            addStatement("val actualType = (base as %T).__type().kotlinClass", IMMUTABLE_SPI_CLASS_NAME)
        } else {
            addStatement("val actualType = (base as %T).__type().javaClass", IMMUTABLE_SPI_CLASS_NAME)
        }
        beginControlFlow("when (actualType)")
        for (branch in polymorphism.typeBranches) {
            val targetType =
                branch.targetType ?: error("Internal bug: default branch cannot be rendered as type branch")
            addStatement(
                "%L -> %T(base as %T)",
                classLiteral(targetType.className),
                getDtoClassName(branch.className),
                targetType.className
            )
        }
        val defaultBranch = polymorphism.defaultBranch
        if (defaultBranch !== null) {
            addStatement("else -> %T(base)", getDtoClassName(defaultBranch.className))
        } else if (ctx.isNativeTarget) {
            addStatement(
                "else -> throw %T(%S + (actualType.qualifiedName ?: actualType.simpleName ?: actualType.toString()) + %S)",
                IllegalArgumentException::class,
                "Cannot convert entity object to polymorphic DTO \"" +
                        getDtoClassName().canonicalName +
                        "\" because there is no branch for actual entity type \"",
                "\""
            )
        } else {
            addStatement(
                "else -> throw %T(%S + actualType.name + %S)",
                IllegalArgumentException::class,
                "Cannot convert entity object to polymorphic DTO \"" +
                        getDtoClassName().canonicalName +
                        "\" because there is no branch for actual entity type \"",
                "\""
            )
        }
        endControlFlow()
        unindent()
        add("}")
    }

    private fun CodeBlock.Builder.addFoldFetcherFields(
        dtoType: DtoType<ImmutableType, ImmutableProp>,
        owner: DtoGenerator = this@DtoGenerator,
    ) {
        for (prop in dtoType.dtoProps) {
            if (prop.nextProp === null) {
                addFetcherField(prop, owner)
            }
        }
        for (hiddenFlatProp in dtoType.hiddenFlatProps) {
            if (!hiddenFlatProp.baseProp.isId) {
                addHiddenFetcherField(hiddenFlatProp, owner)
            }
        }
        for (foldProp in dtoType.foldProps) {
            addFoldFetcherFields(foldProp.targetType, owner.foldGenerator(foldProp))
        }
        dtoType.polymorphism?.let { polymorphism ->
            for (branch in polymorphism.typeBranches) {
                addPolymorphicTypeFetcherBranch(branch, owner.createPolymorphicBranch(branch, owner.getDtoClassName()))
            }
        }
    }

    private fun foldGenerator(prop: FoldProp<ImmutableType, ImmutableProp>): DtoGenerator =
        DtoGenerator(ctx, docMetadata, mutable, prop.targetType, null, this, targetSimpleName(prop))

    private fun CodeBlock.Builder.addFetcherField(
        prop: DtoProp<ImmutableType, ImmutableProp>,
        owner: DtoGenerator = this@DtoGenerator,
    ) {
        if (!prop.baseProp.isId) {
            if (prop.target !== null) {
                if (prop.isRecursive) {
                    add("`%L*`", prop.baseProp.name)
                    if (prop.config == null) {
                        add("()")
                    }
                } else {
                    add(
                        "%L(%T.METADATA.fetcher)",
                        prop.baseProp.name,
                        owner.propElementName(prop)
                    )
                }
            } else {
                add("%L", prop.baseProp.name)
                if (prop.config == null) {
                    add("()")
                }
            }
            addConfigLambda(prop)
            add("\n")
        }
    }

    private fun CodeBlock.Builder.addConfigLambda(
        prop: DtoProp<ImmutableType, ImmutableProp>,
    ) {
        val cfg = prop.getConfig() ?: return
        add(" {")
        indent()
        when {
            cfg.predicate != null || cfg.orderItems.isNotEmpty() -> {
                add("\nfilter {")
                indent()
                cfg.predicate?.let {
                    val realPredicates = if (it is And) {
                        it.predicates
                    } else {
                        listOf(it)
                    }
                    for (realPredicate in realPredicates) {
                        add("\nwhere(\n")
                        indent()
                        addPredicate(realPredicate)
                        unindent()
                        add("\n)")
                    }
                }
                cfg.orderItems.takeIf { it.isNotEmpty() }?.let {
                    add("\norderBy(")
                    indent()
                    for (i in it.indices) {
                        if (i != 0) {
                            add(", ")
                        }
                        add("\n")
                        addPropPath(it[i].path)
                        if (it[i].isDesc) {
                            add(".%M()", MemberName(EXPRESSION_PACKAGE, "desc"))
                        } else {
                            add(".%M()", MemberName(EXPRESSION_PACKAGE, "asc"))
                        }
                    }
                    unindent()
                    add("\n)")
                }
                unindent()
                add("\n}")
            }

            cfg.filterClassName != null -> {
                val fetcherDeclaration = ctx.resolver.getClassDeclarationByName(cfg.filterClassName!!)
                    ?: throw DtoException(
                        "There is no filter class: ${cfg.filterClassName}"
                    )
                val entityTypeName = GenericParser(
                    "filter",
                    fetcherDeclaration,
                    "org.babyfish.jimmer.sql.kt.fetcher.KFieldFilter"
                ).parse().argumentTypeNames[0]
                val targetTypeName = prop.toTailProp().baseProp.targetTypeName(overrideNullable = false)
                if (entityTypeName != targetTypeName) {
                    throw DtoException(
                        "The filter class \"" +
                                cfg.filterClassName +
                                "\" is illegal, it specify the generic type argument of \"" +
                                "org.babyfish.jimmer.sql.kt.fetcher.KFieldFilter" +
                                "\" as \"" +
                                entityTypeName +
                                "\", which is not associated entity type \"" +
                                targetTypeName +
                                "\""
                    )
                }
                add("\nfilter(%L())", cfg.filterClassName)
            }
        }
        if (cfg.recursionClassName !== null) {
            val recursionDeclaration = ctx.resolver.getClassDeclarationByName(cfg.recursionClassName!!)
                ?: throw DtoException(
                    "There is no recursion class: ${cfg.recursionClassName}"
                )
            val entityTypeName = GenericParser(
                "recursion",
                recursionDeclaration,
                "org.babyfish.jimmer.sql.fetcher.RecursionStrategy"
            ).parse().argumentTypeNames[0]
            val targetTypeName = prop.toTailProp().baseProp.targetTypeName(overrideNullable = false)
            if (entityTypeName != targetTypeName) {
                throw DtoException(
                    "The recursion class \"" +
                            cfg.recursionClassName +
                            "\" is illegal, it specify the generic type argument of \"" +
                            "org.babyfish.jimmer.sql.fetcher.RecursionStrategy" +
                            "\" as \"" +
                            entityTypeName +
                            "\", which is not associated entity type \"" +
                            targetTypeName +
                            "\""
                )
            }
            add("\nrecursive(%L())", cfg.recursionClassName)
        }
        if (cfg.fetchType !== "AUTO") {
            add("\nfetchType(%T.%L)", REFERENCE_FETCH_TYPE_CLASS_NAME, cfg.fetchType)
        }
        if (cfg.limit != Int.MAX_VALUE) {
            if (cfg.offset != 0) {
                add("\nlimit(%L, %L)", cfg.limit, cfg.offset)
            } else {
                add("\nlimit(%L)", cfg.limit)
            }
        }
        if (cfg.batch != 0) {
            add("\nbatch(%L)", cfg.batch)
        }
        if (cfg.depth != Int.MAX_VALUE) {
            add("\ndepth(%L)", cfg.depth)
        }
        unindent()
        add("\n}")
    }

    @Suppress("UNCHECKED_CAST")
    private fun CodeBlock.Builder.addPredicate(predicate: Predicate) {
        when (predicate) {
            is And -> {
                add("%M(\n", MemberName(EXPRESSION_PACKAGE, "and"))
                indent()
                for (i in predicate.predicates.indices) {
                    if (i != 0) {
                        add(",\n")
                    }
                    addPredicate(predicate.predicates[i])
                }
                unindent()
                add("\n)")
            }

            is Or -> {
                add("%M(\n", MemberName(EXPRESSION_PACKAGE, "or"))
                indent()
                for (i in predicate.predicates.indices) {
                    if (i != 0) {
                        add(",\n")
                    }
                    addPredicate(predicate.predicates[i])
                }
                unindent()
                add("\n)")
            }

            is Cmp<*> -> {
                addPropPath(predicate.path as List<PathNode<ImmutableProp>>)
                val ktOp = MemberName(
                    EXPRESSION_PACKAGE,
                    when (predicate.operator) {
                        "=" -> "eq"
                        "<>" -> "ne"
                        "<" -> "lt"
                        "<=" -> "le"
                        ">" -> "gt"
                        ">=" -> "ge"
                        else -> predicate.operator
                    }
                )
                if (predicate.value is String) {
                    add(" %M %S", ktOp, predicate.value)
                } else {
                    val prop = predicate.path[predicate.path.size - 1].prop as ImmutableProp
                    when (prop.typeName(overrideNullable = false)) {
                        LONG -> add(" %M %LL", ktOp, predicate.value)
                        FLOAT -> add(" %M %LF", ktOp, predicate.value.toString())
                        DOUBLE -> add(" %M %L", ktOp, predicate.value.toString())
                        BIG_INTEGER_CLASS_NAME -> add(
                            " %M %T(%S)",
                            ktOp,
                            BIG_INTEGER_CLASS_NAME,
                            predicate.value
                        )

                        BIG_DECIMAL_CLASS_NAME -> add(
                            " %M %T(%S)",
                            ktOp,
                            BIG_DECIMAL_CLASS_NAME,
                            predicate.value
                        )

                        else -> add(" %M %L", ktOp, predicate.value)
                    }
                }
            }

            is Nullity<*> -> {
                addPropPath(predicate.path as List<PathNode<ImmutableProp>>)
                if (predicate.isNegative) {
                    add(".%M()", MemberName(EXPRESSION_PACKAGE, "isNotNull"))
                } else {
                    add(".%M()", MemberName(EXPRESSION_PACKAGE, "isNull"))
                }
            }

            else -> throw DtoException("Illegal predicate type: ${predicate::class.qualifiedName}")
        }
    }

    private fun CodeBlock.Builder.addPropPath(pathNodes: List<PathNode<ImmutableProp>>) {
        add("table")
        for (pathNode in pathNodes) {
            val prop = pathNode.prop
            val packageName = prop.declaringType.packageName
            val name = if (pathNode.isAssociatedId) {
                prop.idViewProp?.name ?: "${prop.name}Id"
            } else {
                prop.name
            }
            add(".%M", MemberName(packageName, name))
        }
    }

    private fun CodeBlock.Builder.addHiddenFetcherField(
        prop: DtoProp<ImmutableType, ImmutableProp>,
        owner: DtoGenerator = this@DtoGenerator,
    ) {
        if ("flat" != prop.getFuncName()) {
            addFetcherField(prop, owner)
            return
        }
        val targetDtoType = prop.getTargetType()!!
        add("%L {\n", prop.baseProp.name)
        indent()
        for (childProp in targetDtoType.dtoProps) {
            addHiddenFetcherField(childProp, owner)
        }
        for (hiddenFlatProp in targetDtoType.hiddenFlatProps) {
            if (!hiddenFlatProp.baseProp.isId) {
                addHiddenFetcherField(hiddenFlatProp, owner)
            }
        }
        for (foldProp in targetDtoType.foldProps) {
            addFoldFetcherFields(foldProp.targetType, owner)
        }
        unindent()
        add("\n}\n")
    }

    private fun addStateProp(prop: DtoProp<ImmutableType, ImmutableProp>) {
        statePropName(prop, false)?.let {
            typeBuilder.addProperty(
                PropertySpec
                    .builder(it, BOOLEAN)
                    .addAnnotation(ApiIgnore::class)
                    .addAnnotation(
                        AnnotationSpec
                            .builder(org.babyfish.jimmer.json.JsonIgnore::class)
                            .useSiteTarget(AnnotationSpec.UseSiteTarget.GET)
                            .build()
                    )
                    .mutable(mutable)
                    .initializer(it)
                    .build()
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun addProp(prop: AbstractProp) {
        val typeName = propTypeName(prop)
        typeBuilder.addProperty(
            PropertySpec
                .builder(prop.name, typeName)
                .mutable(mutable)
                .apply {
                    if (interfacePropNames.contains(prop.name)) {
                        addModifiers(KModifier.OVERRIDE)
                    }
                    val doc = document[prop]
                        ?: prop.takeIf { it !is DtoProp<*, *> || it.nextProp === null }
                            ?.doc
                    doc?.let {
                        addAnnotation(
                            AnnotationSpec
                                .builder(DESCRIPTION_CLASS_NAME)
                                .addMember("value = %S", it)
                                .build()
                        )
                    }
                    if (prop is DtoProp<*, *>) {
                        val dtoProp = prop.asDtoProp()
                        if (dtoType.modifiers.contains(DtoModifier.INPUT) && dtoProp.inputModifier == DtoModifier.FIXED) {
                            addAnnotation(FIXED_INPUT_FIELD_CLASS_NAME)
                        }
                        for (anno in dtoProp.toTailProp().baseProp.annotations {
                            isCopyableAnnotation(it, dtoProp.annotations)
                        }) {
                            val targets = allowedTargets(anno.fullName)
                            val target = if (isJsonPropertyAnnotation(anno.fullName)) {
                                AnnotationSpec.UseSiteTarget.GET
                            } else {
                                targets.firstOrNull()
                            }
                            target?.let {
                                addAnnotation(
                                    standardSpec(
                                        annotationOf(anno, it)
                                    )
                                )
                            }
                        }
                    }
                    for (anno in prop.annotations) {

                        val targets = allowedTargets(anno.qualifiedName)
                        val target = if (isJsonPropertyAnnotation(anno.qualifiedName)) {
                            targets.firstOrNull { it == AnnotationSpec.UseSiteTarget.GET } ?: targets.firstOrNull()
                        } else {
                            targets.firstOrNull()
                        } ?: continue

                        addAnnotation(
                            standardSpec(
                                annotationOf(anno, ctx.resolver, target, ctx.isNativeTarget)
                            )
                        )
                    }
                    initializer(prop.name)
                    if (mutable) {
                        statePropName(prop, false)?.let { stateProp ->
                            val name = prop.name.takeIf { it != "field" } ?: "value"
                            setter(
                                FunSpec
                                    .setterBuilder()
                                    .addParameter(name, typeName)
                                    .addStatement("field = %L", name)
                                    .addStatement("this.%L = true", stateProp)
                                    .build()
                            )
                        }
                    }
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addAccessorDeclaration(prop: AbstractProp) {
        val typeName = propTypeName(prop)
        addProperty(
            PropertySpec
                .builder(prop.name, typeName)
                .mutable(mutable)
                .addModifiers(KModifier.ABSTRACT)
                .apply {
                    if (interfacePropNames.contains(prop.name)) {
                        addModifiers(KModifier.OVERRIDE)
                    }
                    val doc = document[prop]
                        ?: prop.takeIf { it !is DtoProp<*, *> || it.nextProp === null }
                            ?.doc
                    doc?.let {
                        addAnnotation(
                            AnnotationSpec
                                .builder(DESCRIPTION_CLASS_NAME)
                                .addMember("value = %S", it)
                                .build()
                        )
                    }
                    if (prop is DtoProp<*, *>) {
                        val dtoProp = prop.asDtoProp()
                        for (anno in dtoProp.toTailProp().baseProp.annotations {
                            isCopyableAnnotation(it, dtoProp.annotations)
                        }) {
                            allowedTargets(anno.fullName).firstOrNull {
                                it == AnnotationSpec.UseSiteTarget.GET ||
                                    it == AnnotationSpec.UseSiteTarget.PROPERTY
                            }?.let {
                                addAnnotation(
                                    standardSpec(
                                        annotationOf(anno, it)
                                    )
                                )
                            }
                        }
                    }
                    for (anno in prop.annotations) {
                        val target = allowedTargets(anno.qualifiedName).firstOrNull {
                            it == AnnotationSpec.UseSiteTarget.GET || it == AnnotationSpec.UseSiteTarget.PROPERTY
                        } ?: continue
                        addAnnotation(
                            standardSpec(
                                annotationOf(anno, ctx.resolver, target, ctx.isNativeTarget)
                            )
                        )
                    }
                }
                .build()
        )
    }

    internal fun isJsonIgnored(prop: AbstractProp): Boolean {
        prop.jsonIgnore?.let { return it }
        if (prop !is DtoProp<*, *>) return false
        val ignore = prop.asDtoProp().toTailProp().baseProp.annotation(org.babyfish.jimmer.json.JsonIgnore::class)
            ?: return false
        return ignore.arguments.firstOrNull { it.name?.asString() == "value" }?.value != false
    }

    private fun addPrimaryConstructor() {
        typeBuilder.primaryConstructor(
            FunSpec
                .constructorBuilder()
                .apply {
                    for (prop in dtoType.props) {
                        addParameter(
                            ParameterSpec.builder(prop.name, propTypeName(prop))
                                .apply {
                                    if (prop is UserProp && prop.defaultValueText != null) {
                                        defaultValue(prop.defaultValueText!!)
                                    } else if (isGeneratedNullable(prop)) {
                                        defaultValue("null")
                                    } else if (propTypeName(prop, false) == BOOLEAN) {
                                        defaultValue("false")
                                    }
                                }
                                .build()
                        )
                        statePropName(prop, false)?.let {
                            addParameter(
                                ParameterSpec
                                    .builder(
                                        StringUtil.identifier("is", prop.name, "Loaded"),
                                        BOOLEAN
                                    )
                                    .apply {
                                        if (prop.isNullable) {
                                            defaultValue("%L !== null", prop.name)
                                        } else {
                                            defaultValue("true")
                                        }
                                    }
                                    .build()
                            )
                        }
                    }
                }
                .build()
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun addConverterConstructor() {
        typeBuilder.addFunction(
            FunSpec
                .constructorBuilder()
                .addParameter("base", dtoType.baseType.className)
                .apply {
                    for (userProp in dtoType.userProps) {
                        addParameter(
                            ParameterSpec
                                .builder(userProp.alias, typeName(userProp.typeRef))
                                .apply {
                                    defaultValue(userProp)?.let {
                                        defaultValue(it)
                                    }
                                }
                                .build()
                        )
                    }
                }
                .callThisConstructor(dtoType.props.map { prop ->
                    CodeBlock
                        .builder()
                        .indent()
                        .add("\n")
                        .apply {
                            if (prop is FoldProp<*, *>) {
                                val foldProp = prop.asFoldProp()
                                val converter = if (foldProp.targetType.polymorphism != null) {
                                    CodeBlock.of("%T.METADATA.converter.apply(base)", propTypeName(foldProp).copy(nullable = false))
                                } else {
                                    CodeBlock.of("%T(base)", propTypeName(foldProp).copy(nullable = false))
                                }
                                if (foldProp.nullGuardProp != null) {
                                    add(
                                        "%L.get<%T>(base)?.let { %L }",
                                        foldNullGuardAccessorFieldName(foldProp),
                                        ANY.copy(nullable = true),
                                        converter
                                    )
                                } else {
                                    add("%L", converter)
                                }
                            } else if (prop is DtoProp<*, *>) {
                                val dtoProp = prop.asDtoProp()
                                if (isSimpleProp(dtoProp)) {
                                    add("base.%L", dtoProp.baseProp.name)
                                } else if (!dtoProp.isNullable && dtoProp.isBaseNullable) {
                                    add(
                                        "%L.get<%T>(\n",
                                        accessorFieldName(dtoProp.name),
                                        propTypeName(dtoProp, false)
                                    )
                                    indent()
                                    add("base,\n")
                                    add(
                                        "%S\n",
                                        "Cannot convert \"${dtoType.baseType.className}\" to " +
                                                "\"${getDtoClassName()}\" because the cannot get non-null " +
                                                "value for \"${dtoProp.name}\""
                                    )
                                    unindent()
                                    add(")")
                                } else {
                                    add(
                                        "%L.get<%T>(base)",
                                        accessorFieldName(dtoProp.name),
                                        propTypeName(dtoProp, false)
                                    )
                                }
                                statePropName(dtoProp, false)?.let {
                                    if (isSimpleProp(dtoProp)) {
                                        add(
                                            ",\n%T.%L.isLoaded(base)",
                                            dtoType.baseType.propsClassName,
                                            StringUtil.snake(dtoProp.baseProp.name, SnakeCase.UPPER)
                                        )
                                    } else {
                                        add(
                                            ",\n%L.isLoaded(base)\n",
                                            accessorFieldName(dtoProp.name)
                                        )
                                    }
                                }
                            } else {
                                val userProp = prop as UserProp
                                add("%N", userProp.alias)
                            }
                        }
                        .unindent()
                        .build()
                })
                .build()
        )
    }

    private fun addToEntity() {
        val discriminatorProp = polymorphicInputDiscriminatorProp()
        typeBuilder.addFunction(
            FunSpec
                .builder(if (dtoType.baseType.isEntity) "toEntity" else "toImmutable")
                .addModifiers(KModifier.OVERRIDE)
                .returns(dtoType.baseType.className)
                .apply {
                    if (dtoType.hasPolymorphicFold()) {
                        addPolymorphicFoldToEntityBody(null)
                    } else if (discriminatorProp !== null && isDefaultPolymorphicInputBranch) {
                        addDefaultPolymorphicInputToEntityBody(discriminatorProp, null)
                    } else {
                        addStatement(
                            "return %M(%T::class).by(null, false, this@%L::%L)",
                            NEW,
                            dtoType.baseType.className,
                            innerClassName ?: dtoType.name!!,
                            if (dtoType.baseType.isEntity) "toEntityImpl" else "toImmutableImpl"
                        )
                    }
                }
                .build()
        )
    }

    private fun FileSpec.Builder.addToEntities() {
        val dtoClassName = getDtoClassName()
        addFunction(
            FunSpec
                .builder(if (dtoType.baseType.isEntity) "toEntities" else "toImmutables")
                .addAnnotation(generatedAnnotation(dtoType.baseType.className))
                .receiver(ITERABLE.parameterizedBy(dtoClassName))
                .returns(LIST.parameterizedBy(dtoType.baseType.className))
                .addStatement(
                    "return map(%T::%L)",
                    dtoClassName,
                    if (dtoType.baseType.isEntity) "toEntity" else "toImmutable"
                )
                .build()
        )
    }

    private fun FileSpec.Builder.addToEntitiesEx() {
        addFunction(
            FunSpec
                .builder(if (dtoType.baseType.isEntity) "toEntities" else "toImmutables")
                .addAnnotation(generatedAnnotation(dtoType.baseType.className))
                .receiver(ITERABLE.parameterizedBy(getDtoClassName()))
                .returns(LIST.parameterizedBy(dtoType.baseType.className))
                .addParameter(
                    "block",
                    LambdaTypeName.get(
                        dtoType.baseType.draftClassName,
                        emptyList(),
                        UNIT
                    ),
                )
                .apply {
                    beginControlFlow("return map")
                    addStatement(
                        "it.%L(block)",
                        if (dtoType.baseType.isEntity) "toEntity" else "toImmutable"
                    )
                    endControlFlow()
                }
                .build()
        )
    }

    private fun addToEntityEx() {
        val discriminatorProp = polymorphicInputDiscriminatorProp()
        typeBuilder.addFunction(
            FunSpec
                .builder(if (dtoType.baseType.isEntity) "toEntity" else "toImmutable")
                .addParameter(
                    "block",
                    LambdaTypeName.get(
                        dtoType.baseType.draftClassName,
                        emptyList(),
                        UNIT
                    ),
                )
                .returns(dtoType.baseType.className)
                .apply {
                    if (dtoType.hasPolymorphicFold()) {
                        addPolymorphicFoldToEntityBody("block(it)")
                    } else if (discriminatorProp !== null && isDefaultPolymorphicInputBranch) {
                        addDefaultPolymorphicInputToEntityBody(discriminatorProp, "block(this)")
                    } else {
                        beginControlFlow(
                            "return %M(%T::class).by",
                            NEW,
                            dtoType.baseType.className
                        )
                        addStatement(
                            "%L(this)",
                            if (dtoType.baseType.isEntity) "toEntityImpl" else "toImmutableImpl"
                        )
                        addStatement("block(this)")
                        endControlFlow()
                    }
                }
                .build()
        )
    }

    private fun FunSpec.Builder.addDefaultPolymorphicInputToEntityBody(
        discriminatorProp: DtoProp<ImmutableType, ImmutableProp>,
        extraStatement: String?,
    ) {
        for (concreteType in knownConcreteTypes(dtoType.baseType)) {
            val value = concreteType.discriminatorValue ?: continue
            beginControlFlow(
                "if (this.%L == %T.get(%L).inheritanceInfo!!.discriminatorValue(%S))",
                discriminatorProp.name,
                IMMUTABLE_TYPE_CLASS_NAME,
                classLiteral(polymorphicRootType.className),
                value
            )
            beginControlFlow("return %M(%T::class).by", NEW, concreteType.className)
            addStatement("%L(this)", if (dtoType.baseType.isEntity) "toEntityImpl" else "toImmutableImpl")
            if (extraStatement != null) {
                addStatement(extraStatement)
            }
            endControlFlow()
            endControlFlow()
        }
        addStatement(
            "throw %T(%S + this.%L + %S)",
            IllegalArgumentException::class,
            "Illegal discriminator value \"",
            discriminatorProp.name,
            "\" for polymorphic input DTO branch \"${getDtoClassName().canonicalName}\""
        )
    }

    private fun addToEntityImpl() {
        addApplyToDraft()
        if (dtoType.hasPolymorphicFold() || isFoldBranch) {
            addFoldEntityType()
        }
        typeBuilder.addFunction(
            FunSpec
                .builder(if (dtoType.baseType.isEntity) "toEntityImpl" else "toImmutableImpl")
                .addKdoc(DOC_EXPLICIT_FUN)
                .addModifiers(KModifier.PRIVATE)
                .addParameter("_draft", dtoType.baseType.draftClassName)
                .addStatement("this.__applyTo(_draft)")
                .build()
        )
    }

    private fun addApplyToDraft() {
        typeBuilder.addFunction(
            FunSpec
                .builder("__applyTo")
                .addModifiers(if (isFoldBranch) KModifier.OVERRIDE else KModifier.INTERNAL)
                .addParameter(if (isFoldBranch) "draft" else "_draft",
                    if (isFoldBranch) parent!!.dtoType.baseType.draftClassName else dtoType.baseType.draftClassName)
                .apply {
                    if (isFoldBranch) {
                        addStatement("val _draft = draft as %T", dtoType.baseType.draftClassName)
                    }
                    polymorphicInputDiscriminatorProp()
                        ?.takeIf { isTypedPolymorphicInputBranch }
                        ?.let { addTypedPolymorphicInputDiscriminatorValidation(it) }
                    for (prop in dtoType.props) {
                        when (prop) {
                            is FoldProp<*, *> -> {
                                if (prop.isNullable) {
                                    addStatement("this.%L?.__applyTo(_draft)", prop.name)
                                } else {
                                    addStatement("this.%L.__applyTo(_draft)", prop.name)
                                }
                            }

                            is DtoProp<*, *> -> {
                                val dtoProp = prop.asDtoProp()
                                val baseProp = dtoProp.toTailProp().baseProp
                                if (baseProp.isKotlinFormula) {
                                    continue
                                }
                                if (dtoProp.nextProp == null && dtoProp.baseProp.isDiscriminator) {
                                    continue
                                }
                                val statePropName = statePropName(dtoProp, false)
                                if (statePropName !== null) {
                                    beginControlFlow("if (this.%L)", statePropName)
                                    addDraftAssignment(dtoProp, "this.${dtoProp.name}")
                                    endControlFlow()
                                } else {
                                    addDraftAssignment(dtoProp, "this.${dtoProp.name}")
                                }
                            }
                        }
                    }
                }
                .build()
        )
    }

    private val isFoldTarget: Boolean
        get() = parent?.dtoType?.foldProps?.any { it.targetType === dtoType } == true

    private val isFoldBranch: Boolean
        get() = polymorphicBranch && parent!!.isFoldTarget

    private fun FunSpec.Builder.addPolymorphicFoldToEntityBody(extraStatement: String?) {
        addCode(CodeBlock.builder().apply {
            add(
                "return %T.produce(__entityType(), null, false, %T<%T> {\n",
                ClassName("org.babyfish.jimmer.runtime", "Internal"),
                DRAFT_CONSUMER_CLASS_NAME,
                dtoType.baseType.draftClassName
            )
            indent()
            addStatement("__applyTo(it)")
            if (extraStatement != null) {
                addStatement(extraStatement)
            }
            unindent()
            add("}) as %T\n", dtoType.baseType.className)
        }.build())
    }

    private fun addFoldEntityType() {
        typeBuilder.addFunction(FunSpec.builder("__entityType")
            .addModifiers(if (isFoldBranch) KModifier.OVERRIDE else KModifier.INTERNAL)
            .returns(IMMUTABLE_TYPE_CLASS_NAME)
            .apply {
                val discriminatorProp = polymorphicInputDiscriminatorProp()
                addStatement("var type = %T.get(%L)", IMMUTABLE_TYPE_CLASS_NAME, classLiteral(dtoType.baseType.className))
                if (isDefaultPolymorphicInputBranch && discriminatorProp != null) {
                    beginControlFlow("type = when (this.%L)", discriminatorProp.name)
                    for (concreteType in knownConcreteTypes(dtoType.baseType)) {
                        val value = concreteType.discriminatorValue ?: continue
                        addStatement("%T.get(%L).inheritanceInfo!!.discriminatorValue(%S) -> %T.get(%L)",
                            IMMUTABLE_TYPE_CLASS_NAME, classLiteral(polymorphicRootType.className), value,
                            IMMUTABLE_TYPE_CLASS_NAME, classLiteral(concreteType.className))
                    }
                    addStatement("else -> throw %T(%S)", IllegalArgumentException::class, "Unknown discriminator in polymorphic fold")
                    endControlFlow()
                }
                for (prop in dtoType.foldProps) {
                    if (prop.targetType.polymorphism == null && !prop.targetType.hasPolymorphicFold()) {
                        continue
                    }
                    beginControlFlow("this.%L%L.let", prop.name, if (prop.isNullable) "?" else "")
                    addStatement("val candidate = it.__entityType()")
                    beginControlFlow("if (type.isAssignableFrom(candidate))")
                    addStatement("type = candidate")
                    nextControlFlow("else if (!candidate.isAssignableFrom(type))")
                    addStatement("throw %T(%S)", IllegalArgumentException::class, "Conflicting entity types in polymorphic folds")
                    endControlFlow()
                    endControlFlow()
                }
                addStatement("return type")
            }.build())
    }

    private fun FunSpec.Builder.addTypedPolymorphicInputDiscriminatorValidation(
        discriminatorProp: DtoProp<ImmutableType, ImmutableProp>
    ) {
        val value = dtoType.baseType.discriminatorValue ?: return
        beginControlFlow(
            "if (this.%L != %T.get(%L).inheritanceInfo!!.discriminatorValue(%S))",
            discriminatorProp.name,
            IMMUTABLE_TYPE_CLASS_NAME,
            classLiteral(polymorphicRootType.className),
            value
        )
        addStatement(
            "throw %T(%S + this.%L + %S)",
            IllegalArgumentException::class,
            "Discriminator value \"",
            discriminatorProp.name,
            "\" does not match polymorphic input DTO branch \"${getDtoClassName().canonicalName}\" " +
                    "whose entity type is \"${dtoType.baseType.qualifiedName}\""
        )
        endControlFlow()
    }

    private fun FunSpec.Builder.addDraftAssignment(prop: DtoProp<ImmutableType, ImmutableProp>, valueExpr: String) {
        val baseProp = prop.toTailProp().baseProp
        if (isSimpleProp(prop)) {
            addStatement("_draft.%L = %L", baseProp.name, valueExpr)
        } else {
            if (prop.isNullable && baseProp.let { it.isList && it.isAssociation(true) }) {
                addStatement(
                    "%L.set(_draft, %L)",
                    accessorFieldName(prop.name),
                    valueExpr
                )
            } else {
                addStatement(
                    "%L.set(_draft, %L)",
                    accessorFieldName(prop.name),
                    valueExpr
                )
            }
        }
    }

    private fun polymorphicInputDiscriminatorProp(): DtoProp<ImmutableType, ImmutableProp>? {
        if (!dtoType.modifiers.contains(DtoModifier.INPUT) ||
            !polymorphicBranch ||
            !dtoType.baseType.isEntity ||
            dtoType.baseType.inheritanceRoot == null
        ) {
            return null
        }
        return dtoType.props
            .asSequence()
            .filterIsInstance<DtoProp<ImmutableType, ImmutableProp>>()
            .firstOrNull { it.nextProp == null && it.baseProp.isDiscriminator }
    }

    private val isDefaultPolymorphicInputBranch: Boolean
        get() = polymorphicBranchKind == DtoPolymorphicBranch.Kind.DEFAULT

    private val isTypedPolymorphicInputBranch: Boolean
        get() = polymorphicBranchKind == DtoPolymorphicBranch.Kind.TYPE

    private val polymorphicRootType: ImmutableType
        get() = dtoType.baseType.inheritanceRoot ?: dtoType.baseType

    private fun knownConcreteTypes(baseType: ImmutableType): List<ImmutableType> {
        val types = mutableListOf<ImmutableType>()
        if (baseType.isInstantiable) {
            types += baseType
        }
        for (type in ctx.types) {
            if (type !== baseType &&
                type.isEntity &&
                type.isInstantiable &&
                baseType.isAssignableFrom(type)
            ) {
                types += type
            }
        }
        return types.sortedBy { it.qualifiedName }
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

    private fun addEntityType() {
        typeBuilder.addFunction(
            FunSpec
                .builder("entityType")
                .apply {
                    if (isImpl) {
                        addModifiers(KModifier.OVERRIDE)
                    }
                }
                .returns(
                    (if (ctx.isNativeTarget) {
                        ClassName("org.babyfish.jimmer.compat", "PlatformClass")
                    } else {
                        CLASS_CLASS_NAME
                    }).parameterizedBy(
                        dtoType.baseType.className
                    )
                )
                .apply {
                    if (ctx.isNativeTarget) {
                        addStatement(
                            "return %L as %T",
                            platformClassCode(dtoType.baseType.className),
                            ClassName("org.babyfish.jimmer.compat", "PlatformClass")
                                .parameterizedBy(dtoType.baseType.className)
                        )
                    } else {
                        addStatement(
                            "return %L",
                            platformClassCode(dtoType.baseType.className)
                        )
                    }
                }
                .build()
        )
    }

    private fun addApplyTo() {
        typeBuilder.addFunction(
            FunSpec
                .builder("applyTo")
                .apply {
                    if (isImpl) {
                        addParameter(
                            "args",
                            K_SPECIFICATION_ARGS_CLASS_NAME.parameterizedBy(dtoType.baseType.className)
                        )
                        addModifiers(KModifier.OVERRIDE)
                        addStatement("val _applier = args.applier")
                    } else {
                        addParameter(
                            "_applier",
                            PREDICATE_APPLIER
                        )
                    }
                    var stack = emptyList<ImmutableProp>()
                    for (prop in dtoType.props) {
                        when (prop) {
                            is FoldProp<*, *> -> {
                                stack = addStackOperations(stack, emptyList())
                                if (isGeneratedNullable(prop)) {
                                    if (dtoType.baseType.isEntity) {
                                        addStatement("this.%L?.applyTo(args)", prop.name)
                                    } else {
                                        addStatement("this.%L?.applyTo(_applier)", prop.name)
                                    }
                                } else {
                                    if (dtoType.baseType.isEntity) {
                                        addStatement("this.%L.applyTo(args)", prop.name)
                                    } else {
                                        addStatement("this.%L.applyTo(_applier)", prop.name)
                                    }
                                }
                            }

                            is DtoProp<*, *> -> {
                                val dtoProp = prop.asDtoProp()
                                val newStack = mutableListOf<ImmutableProp>()
                                val tailProp = dtoProp.toTailProp()
                                var p: DtoProp<ImmutableType, ImmutableProp>? = dtoProp
                                while (p != null) {
                                    if (p !== tailProp || p.target != null) {
                                        newStack.add(p.getBaseProp())
                                    }
                                    p = p.getNextProp()
                                }
                                stack = addStackOperations(stack, newStack)
                                addPredicateOperation(dtoProp)
                            }
                        }
                    }
                    addStackOperations(stack, emptyList())
                }
                .build()
        )
    }

    private fun FunSpec.Builder.addStackOperations(
        stack: List<ImmutableProp>,
        newStack: List<ImmutableProp>,
    ): List<ImmutableProp> {
        val size = min(stack.size, newStack.size)
        var sameCount = size
        for (i in 0 until size) {
            if (stack[i] !== newStack[i]) {
                sameCount = i
                break
            }
        }
        for (i in stack.size - sameCount downTo 1) {
            addStatement("_applier.pop()")
        }
        for (prop in newStack.subList(sameCount, newStack.size)) {
            addStatement(
                "_applier.push(%T.%L.unwrap())",
                prop.declaringType.propsClassName,
                StringUtil.snake(prop.name, SnakeCase.UPPER)
            )
        }
        return newStack
    }

    private fun FunSpec.Builder.addPredicateOperation(prop: DtoProp<ImmutableType, ImmutableProp>) {
        val propName = prop.name
        val tailProp = prop.toTailProp()
        if (tailProp.target != null) {
            if (tailProp.baseProp.isAssociation(true)) {
                addStatement("this.%L?.let { it.applyTo(args.child()) }", propName)
            } else {
                addStatement("this.%L?.let { it.applyTo(args.applier) }", propName)
            }
            return
        }

        val funcName = when (tailProp.funcName) {
            null -> "eq"
            "id" -> "associatedIdEq"
            else -> tailProp.funcName
        }
        val ktFunName = when (funcName) {
            "null" -> "isNull"
            "notNull" -> "isNotNull"
            else -> funcName
        }

        addCode(
            CodeBlock.builder()
                .apply {
                    add("_applier.%L(", ktFunName)
                    if (Constants.MULTI_ARGS_FUNC_NAMES.contains(funcName)) {
                        add("arrayOf(")
                        tailProp.basePropMap.values.forEachIndexed { index, baseProp ->
                            if (index != 0) {
                                add(", ")
                            }
                            add(
                                "%T.%L.unwrap()",
                                baseProp.declaringType.propsClassName,
                                StringUtil.snake(baseProp.name, SnakeCase.UPPER)
                            )
                        }
                        add(")")
                    } else {
                        add(
                            "%T.%L.unwrap()",
                            tailProp.baseProp.declaringType.propsClassName,
                            StringUtil.snake(tailProp.baseProp.name, SnakeCase.UPPER)
                        )
                    }
                    if (isSpecificationConverterRequired(tailProp)) {
                        add(
                            ", %L(this.%L)",
                            StringUtil.identifier("_convert", propName),
                            propName
                        )
                    } else {
                        add(", this.%L", propName)
                    }
                    if (funcName == "like") {
                        add(", ")
                        add(if (tailProp.likeOptions.contains(LikeOption.INSENSITIVE)) "true" else "false")
                        add(", ")
                        add(if (tailProp.likeOptions.contains(LikeOption.MATCH_START)) "true" else "false")
                        add(", ")
                        add(if (tailProp.likeOptions.contains(LikeOption.MATCH_END)) "true" else "false")
                    }
                    add(")\n")
                }
                .build()
        )
    }

    private fun isSimpleProp(prop: DtoProp<ImmutableType, ImmutableProp>): Boolean {
        if (prop.getNextProp() != null) {
            return false
        }
        if (prop.baseProp.isDiscriminator) {
            return false
        }
        return if ((prop.isNullable() && (!prop.getBaseProp().isNullable || dtoType.modifiers.contains(DtoModifier.SPECIFICATION))) ||
            (prop.baseProp.converterMetadata !== null &&
                    !dtoType.modifiers.contains(DtoModifier.INPUT) &&
                    !dtoType.modifiers.contains(DtoModifier.SPECIFICATION))
        ) {
            false
        } else {
            propTypeName(prop, false) == prop.getBaseProp().typeName()
        }
    }

    private fun hasAccessorFields(): Boolean =
        dtoType.dtoProps.any { !isSimpleProp(it) } ||
                dtoType.foldProps.any { it.nullGuardProp !== null }

    private fun TypeSpec.Builder.addAccessorField(prop: DtoProp<ImmutableType, ImmutableProp>) {
        if (isSimpleProp(prop)) {
            return
        }
        addAccessorField(
            prop,
            accessorFieldName(prop.name),
            accessorAcceptsNull(prop),
            true
        )
    }

    private fun TypeSpec.Builder.addFoldNullGuardAccessorField(prop: FoldProp<ImmutableType, ImmutableProp>) {
        val nullGuardProp = prop.nullGuardProp ?: return
        addAccessorField(
            nullGuardProp,
            foldNullGuardAccessorFieldName(prop),
            true,
            false
        )
    }

    private fun TypeSpec.Builder.addAccessorField(
        prop: DtoProp<ImmutableType, ImmutableProp>,
        fieldName: String,
        acceptNull: Boolean,
        withConverters: Boolean,
    ) {
        val builder = PropertySpec.builder(
            fieldName,
            DTO_PROP_ACCESSOR,
            KModifier.PRIVATE
        ).initializer(
            CodeBlock
                .builder()
                .apply {
                    add("%T(", DTO_PROP_ACCESSOR)
                    indent()

                    add("\n%L", acceptNull)

                    if (prop.nextProp === null) {
                        add(
                            ",\nintArrayOf(%T.%L)",
                            dtoType.baseType.draftClassName(producerName(ctx)),
                            prop.baseProp.slotName
                        )
                    } else {
                        add(",\nintArrayOf(")
                        indent()
                        var p: DtoProp<ImmutableType, ImmutableProp>? = prop
                        while (p !== null) {
                            if (p !== prop) {
                                add(",")
                            }
                            add(
                                "\n%T.%L",
                                p.baseProp.declaringType.draftClassName(producerName(ctx)),
                                p.baseProp.slotName
                            )
                            p = p.nextProp
                        }
                        unindent()
                        add("\n)")
                    }

                    val tailProp = prop.toTailProp()
                    val tailBaseProp = tailProp.baseProp
                    if (withConverters && prop.isIdOnly) {
                        if (dtoType.modifiers.contains(DtoModifier.SPECIFICATION)) {
                            add(",\nnull")
                        } else {
                            add(
                                ",\n%T.%L(%L, ",
                                DTO_PROP_ACCESSOR,
                                if (tailBaseProp.isList) "idListGetter" else "idReferenceGetter",
                                classLiteral(tailBaseProp.targetTypeName(overrideNullable = false))
                            )
                            addConverterLoading(prop, false)
                            add(")")
                            add(
                                ",\n%T.%L(%L, ",
                                DTO_PROP_ACCESSOR,
                                if (tailBaseProp.isList) "idListSetter" else "idReferenceSetter",
                                classLiteral(tailBaseProp.targetTypeName(overrideNullable = false))
                            )
                            addConverterLoading(prop, false)
                            add(")")
                        }
                    } else if (withConverters && tailProp.target != null) {
                        if (dtoType.modifiers.contains(DtoModifier.SPECIFICATION)) {
                            add(",\nnull")
                        } else {
                            val targetTypeRef = tailProp.targetTypeRef
                            if (targetTypeRef !== null || tailProp.targetType!!.polymorphism !== null) {
                                add(
                                    ",\n%T.%L<%T, %L>(%T.METADATA.converter)",
                                    DTO_PROP_ACCESSOR,
                                    if (tailBaseProp.isList) "objectListGetter" else "objectReferenceGetter",
                                    tailBaseProp.targetTypeName(overrideNullable = false),
                                    propElementName(prop),
                                    propElementName(prop)
                                )
                            } else {
                                add(
                                    ",\n%T.%L<%T, %L> {",
                                    DTO_PROP_ACCESSOR,
                                    if (tailBaseProp.isList) "objectListGetter" else "objectReferenceGetter",
                                    tailBaseProp.targetTypeName(overrideNullable = false),
                                    propElementName(prop)
                                )
                                indent()
                                add("\n%L(it)", propElementName(prop))
                                unindent()
                                add("\n}")
                            }

                            add(
                                ",\n%T.%L<%T, %L> {",
                                DTO_PROP_ACCESSOR,
                                if (tailBaseProp.isList) "objectListSetter" else "objectReferenceSetter",
                                tailBaseProp.targetTypeName(overrideNullable = false),
                                propElementName(prop)
                            )
                            indent()
                            add(
                                "\nit.%L()",
                                if (targetTypeRef !== null) {
                                    "toImmutable"
                                } else if (tailBaseProp.targetType!!.isEntity) {
                                    "toEntity"
                                } else {
                                    "toImmutable"
                                }
                            )
                            unindent()
                            add("\n}")
                        }
                    } else if (withConverters && prop.enumType !== null) {
                        val enumType = prop.enumType!!
                        val enumTypeName = tailBaseProp.targetTypeName(overrideNullable = false)
                        if (dtoType.modifiers.contains(DtoModifier.SPECIFICATION)) {
                            add(",\nnull")
                        } else {
                            add(",\n{\n")
                            indent()
                            beginControlFlow("when (it as %T)", enumTypeName)
                            for ((en, v) in enumType.valueMap) {
                                addStatement("%T.%L -> %L", enumTypeName, en, v)
                            }
                            endControlFlow()
                            unindent()
                            add("}")
                        }
                        add(",\n{\n")
                        indent()
                        addValueToEnum(prop)
                        unindent()
                        add("}")
                    } else if (withConverters && prop.dtoConverterMetadata != null) {
                        add(",\n{ ")
                        addConverterLoading(prop, true)
                        add(".output(it) }")
                        add(",\n{ ")
                        addConverterLoading(prop, true)
                        add(".input(it) }")
                    }

                    unindent()
                    add("\n)")
                }
                .build()
        )
        addProperty(builder.build())
    }

    private fun accessorAcceptsNull(prop: DtoProp<ImmutableType, ImmutableProp>): Boolean =
        !(prop.isNullable() && (!prop.toTailProp().getBaseProp().isNullable ||
                dtoType.modifiers.contains(DtoModifier.SPECIFICATION) ||
                dtoType.modifiers.contains(DtoModifier.FUZZY) ||
                prop.inputModifier == DtoModifier.FUZZY
                )
                )

    private fun TypeSpec.Builder.addSpecificationConverter(prop: DtoProp<ImmutableType, ImmutableProp>) {
        if (!isSpecificationConverterRequired(prop)) {
            return
        }
        val baseProp = prop.toTailProp().baseProp
        val baseTypeName = when (prop.funcName) {
            "id" -> baseProp.targetType!!.idProp!!.typeName().let {
                if (baseProp.isList && !dtoType.modifiers.contains(DtoModifier.SPECIFICATION)) {
                    LIST.parameterizedBy(it)
                } else {
                    it
                }
            }

            "null", "notNull" -> BOOLEAN

            "valueIn", "valueNotIn" ->
                LIST.parameterizedBy(baseProp.typeName())

            "associatedIdEq", "associatedIdNe" ->
                baseProp.targetType!!.idProp!!.typeName()

            "associatedIdIn", "associatedIdNotIn" ->
                LIST.parameterizedBy(baseProp.targetType!!.idProp!!.typeName())

            else -> baseProp.typeName()
        }.copy(nullable = prop.isNullable)
        val builder = FunSpec
            .builder(StringUtil.identifier("_convert", prop.getName()))
            .addModifiers(KModifier.PUBLIC)
            .addParameter("value", propTypeName(prop))
            .returns(baseTypeName)
            .addCode(
                CodeBlock
                    .builder()
                    .apply {
                        if (prop.isNullable) {
                            beginControlFlow("if (value === null)")
                            addStatement("return null")
                            endControlFlow()
                        }
                        if (prop.enumType !== null) {
                            add("return ")
                            addValueToEnum(prop, "value")
                        } else {
                            add(
                                "return %T.%L.unwrap().%L<%T, %T>(%L).input(value)",
                                baseProp.declaringType.propsClassName,
                                StringUtil.snake(baseProp.name, SnakeCase.UPPER),
                                if (baseProp.isAssociation(true)) "getAssociatedIdConverter" else "getConverter",
                                baseTypeName,
                                propTypeName(prop, false).copy(nullable = false),
                                if (baseProp.isAssociation(true)) {
                                    if (prop.isFunc("associatedIdIn", "associatedIdNotIn")) "true" else "false"
                                } else {
                                    if (prop.isFunc("valueIn", "valueNotIn")) "true" else ""
                                }
                            )
                        }
                    }
                    .build()
            )
        addFunction(builder.build())
    }

    private fun TypeSpec.Builder.addHibernateValidatorEnhancement(getter: Boolean) {
        addFunction(
            FunSpec
                .builder(
                    "\$\$_hibernateValidator_get${
                        if (getter) "Getter" else "Field"
                    }Value"
                )
                .addModifiers(KModifier.OVERRIDE)
                .addParameter("name", STRING)
                .returns(ANY.copy(nullable = true))
                .beginControlFlow("return when(name)")
                .apply {
                    for (prop in dtoType.props) {
                        addStatement(
                            "%S -> this.%L",
                            if (getter) {
                                StringUtil.identifier(
                                    if (propTypeName(prop, false) == BOOLEAN) "is" else "get",
                                    prop.name
                                )
                            } else {
                                prop.name
                            },
                            prop.name
                        )
                    }
                }
                .addStatement(
                    "else -> throw IllegalArgumentException(%L)",
                    "\"No ${if (getter) "getter" else "field"} named \\\"\${name}\\\"\""
                )
                .endControlFlow()
                .build()
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun propTypeName(prop: AbstractProp, preserveTypeAnnotations: Boolean = true): TypeName =
        when (prop) {
            is FoldProp<*, *> -> propTypeName(prop.asFoldProp())
            is DtoProp<*, *> -> propTypeName(prop.asDtoProp(), preserveTypeAnnotations)
            is UserProp -> typeName(prop.typeRef)
            else -> error("Internal bug")
        }

    @Suppress("UNCHECKED_CAST")
    private fun AbstractProp.asDtoProp(): DtoProp<ImmutableType, ImmutableProp> =
        this as DtoProp<ImmutableType, ImmutableProp>

    @Suppress("UNCHECKED_CAST")
    private fun AbstractProp.asFoldProp(): FoldProp<ImmutableType, ImmutableProp> =
        this as FoldProp<ImmutableType, ImmutableProp>

    private fun propTypeName(prop: FoldProp<ImmutableType, ImmutableProp>): TypeName =
        getDtoClassName(targetSimpleName(prop)).copy(nullable = isGeneratedNullable(prop))

    private fun isGeneratedNullable(prop: AbstractProp): Boolean =
        prop.isNullable ||
                (prop is FoldProp<*, *> && dtoType.modifiers.contains(DtoModifier.SPECIFICATION))

    private fun propTypeName(prop: DtoProp<ImmutableType, ImmutableProp>, preserveTypeAnnotations: Boolean = true): TypeName {

        val baseProp = prop.toTailProp().baseProp
        val enumType = prop.enumType
        if (enumType !== null) {
            return (if (enumType.isNumeric) INT else STRING).copy(nullable = prop.isNullable)
        }

        val metadata = prop.dtoConverterMetadata
        val propElementName = propElementName(prop, preserveTypeAnnotations)
        if (dtoType.modifiers.contains(DtoModifier.SPECIFICATION)) {
            val funcName = prop.toTailProp().getFuncName()
            if (funcName != null) {
                when (funcName) {
                    "null", "notNull" ->
                        return BOOLEAN.copy(nullable = prop.isNullable)

                    "valueIn", "valueNotIn" ->
                        return COLLECTION.parameterizedBy(
                            metadata?.targetTypeName ?: propElementName.toList(baseProp.isList)
                        ).copy(nullable = prop.isNullable)

                    "id", "associatedIdEq", "associatedIdNe" ->
                        return baseProp.targetType!!.idProp!!.clientClassName.copy(nullable = prop.isNullable)

                    "associatedIdIn", "associatedIdNotIn" ->
                        return COLLECTION.parameterizedBy(baseProp.targetType!!.idProp!!.clientClassName)
                            .copy(nullable = prop.isNullable)
                }
            }
            if (baseProp.isAssociation(true)) {
                return propElementName.copy(nullable = prop.isNullable)
            }
        }
        if (metadata != null) {
            return metadata.targetTypeName.copy(nullable = prop.isNullable)
        }

        return propElementName
            .toList(baseProp.isList && !(propElementName is ParameterizedTypeName && propElementName.rawType == LIST))
            .copy(nullable = prop.isNullable)
    }

    private fun propElementName(prop: DtoProp<ImmutableType, ImmutableProp>, preserveTypeAnnotations: Boolean = true): TypeName {
        val tailProp = prop.toTailProp()
        tailProp.targetTypeRef?.let {
            return ClassName.bestGuess(it.qualifiedName)
        }
        val targetType = tailProp.targetType
        if (targetType !== null) {
            if (tailProp.isRecursive && !targetType.isFocusedRecursion) {
                return getDtoClassName()
            }
            if (targetType.name === null) {
                val list: MutableList<String> = ArrayList()
                collectNames(list)
                if (!prop.isRecursive || targetType.isFocusedRecursion) {
                    list.add(targetSimpleName(tailProp))
                }
                return ClassName(
                    root.dtoType.packageName,
                    list[0],
                    *list.subList(1, list.size).toTypedArray()
                )
            }
            return ClassName(
                root.dtoType.packageName,
                targetType.name!!
            )
        }
        val baseProp = tailProp.baseProp
        return if (tailProp.isIdOnly) {
            baseProp.targetType!!.idProp!!.clientClassName
        } else if (baseProp.idViewBaseProp !== null) {
            baseProp.idViewBaseProp!!.targetType!!.idProp!!.clientClassName
        } else {
            if (preserveTypeAnnotations) {
                annotatedClientTypeName(tailProp.baseProp, prop.annotations)
            } else {
                tailProp.baseProp.clientClassName
            }
        }.copy(nullable = false)
    }

    private fun collectNames(list: MutableList<String>) {
        if (parent == null) {
            list.add(dtoType.name!!)
        } else if (innerClassName !== null) {
            parent.collectNames(list)
            list.add(innerClassName)
        }
    }

    private fun targetSimpleName(prop: DtoProp<ImmutableType, ImmutableProp>): String {
        val targetType = prop.targetType ?: throw IllegalArgumentException("prop is not association")
        if (prop.isRecursive && !targetType.isFocusedRecursion) {
            return innerClassName ?: dtoType.name ?: error("Internal bug: No target simple name")
        }
        return standardTargetSimpleName("TargetOf_${prop.name}")
    }

    private fun targetSimpleName(prop: FoldProp<ImmutableType, ImmutableProp>): String =
        standardTargetSimpleName("TargetOf_${prop.name}")

    private fun accessorFieldName(propName: String): String =
        StringUtil.snake("${propName}Accessor", SnakeCase.UPPER)

    private fun foldNullGuardAccessorFieldName(prop: FoldProp<ImmutableType, ImmutableProp>): String =
        StringUtil.snake("${prop.name}NullGuardAccessor", SnakeCase.UPPER)

    private fun standardTargetSimpleName(targetSimpleName: String): String {
        var conflict = false
        var generator: DtoGenerator? = this
        while (generator != null) {
            if ((generator.innerClassName ?: generator.dtoType.name) == targetSimpleName) {
                conflict = true
                break
            }
            generator = generator.parent
        }
        if (!conflict) {
            return targetSimpleName
        }
        for (i in 2..99) {
            conflict = false
            val newTargetSimpleName = targetSimpleName + '_' + i
            generator = this
            while (generator != null) {
                if ((generator.innerClassName ?: generator.dtoType.name) == newTargetSimpleName) {
                    conflict = true
                    break
                }
                generator = generator.parent
            }
            if (!conflict) {
                return newTargetSimpleName
            }
        }
        throw AssertionError("Dto is too deep")
    }

    private fun CodeBlock.Builder.addValueToEnum(
        prop: DtoProp<ImmutableType, ImmutableProp>,
        variableName: String = "it"
    ) {
        beginControlFlow(
            "when ($variableName as %T)",
            if (propTypeName(prop, false).copy(nullable = false) == INT) INT else STRING
        )
        val enumTypeName = prop.toTailProp().baseProp.typeName(overrideNullable = false)
        for ((v, en) in prop.enumType!!.constantMap) {
            addStatement("%L -> %T.%L", v, enumTypeName, en)
        }
        addStatement("else -> throw IllegalArgumentException(")
        indent()
        addStatement("%S + $variableName + %S", "Illegal value \"", "\" for the enum type \"$enumTypeName\"")
        unindent()
        add(")\n")
        endControlFlow()
    }

    private fun CodeBlock.Builder.addConverterLoading(
        prop: DtoProp<ImmutableType, ImmutableProp>,
        forList: Boolean,
    ) {
        val baseProp: ImmutableProp = prop.toTailProp().getBaseProp()
        add(
            "%T.%L.unwrap().%L",
            baseProp.declaringType.propsClassName,
            StringUtil.snake(baseProp.name, SnakeCase.UPPER),
            if (prop.toTailProp().getBaseProp()
                    .isAssociation(true)
            ) {
                "getAssociatedIdConverter<Any?, Any?>($forList)"
            } else {
                "getConverter<Any?, Any?>()"
            }
        )
    }

    private fun isSpecificationConverterRequired(prop: DtoProp<ImmutableType, ImmutableProp>): Boolean {
        return if (!dtoType.modifiers.contains(DtoModifier.SPECIFICATION)) {
            false
        } else {
            prop.getEnumType() != null || prop.dtoConverterMetadata != null
        }
    }

    private val DtoProp<ImmutableType, ImmutableProp>.dtoConverterMetadata: ConverterMetadata?
        get() {
            val funcName = getFuncName()
            if ("null" == funcName || "notNull" == funcName) {
                return null
            }
            val baseProp = toTailProp().getBaseProp()
            val resolver = baseProp.ctx.resolver
            val metadata = baseProp.converterMetadata
            if (metadata != null) {
                return metadata
            }
            if ("id" == funcName) {
                val metadata = baseProp.targetType!!.idProp!!.converterMetadata
                if (metadata != null && baseProp.isList && !dtoType.modifiers.contains(DtoModifier.SPECIFICATION)) {
                    return metadata.toListMetadata(resolver)
                }
                return metadata
            }
            if ("associatedInEq" == funcName || "associatedInNe" == funcName) {
                return baseProp.targetType!!.idProp!!.converterMetadata
            }
            if ("associatedIdIn" == funcName || "associatedIdNotIn" == funcName) {
                return baseProp.targetType!!.idProp!!.converterMetadata?.toListMetadata(resolver)
            }
            if (baseProp.idViewBaseProp !== null) {
                return baseProp.idViewBaseProp!!.targetType!!.idProp!!.converterMetadata?.let {
                    if (baseProp.isList) it.toListMetadata(resolver) else it
                }
            }
            return null
        }

    private fun allowedTargets(typeName: String): Set<AnnotationSpec.UseSiteTarget> =
        useSiteTargetMap.computeIfAbsent(typeName) { tn ->
            val annotation = ctx.resolver.getClassDeclarationByName(tn)
                ?: error("Internal bug, cannot resolve annotation type \"$typeName\"")
            var field = false
            var getter = false
            var setter = false
            var property = false
            annotation.annotation(kotlin.annotation.Target::class)?.let {
                it
                    .get<List<Any>>("allowedTargets")
                    ?.forEach {
                        val s = it.toString()
                        when {
                            s.endsWith("FIELD") ->
                                field = true

                            s.endsWith("PROPERTY_GETTER") ->
                                getter = true

                            s.endsWith("FUNCTION") ->
                                getter = true

                            s.endsWith("PROPERTY_SETTER") ->
                                setter = true

                            s.endsWith("PROPERTY") ->
                                property = true
                        }
                    }
            }
            annotation.annotation(java.lang.annotation.Target::class)
                ?.get<List<java.lang.annotation.ElementType>>("value")
                ?.forEach {
                    val s = it.toString()
                    when {
                        s.endsWith("FIELD") ->
                            field = true

                        s.endsWith("METHOD") ->
                            getter = true
                    }
                }
            val targets = linkedSetOf<AnnotationSpec.UseSiteTarget>()
            if (field) {
                targets += AnnotationSpec.UseSiteTarget.FIELD
            }
            if (getter) {
                targets += AnnotationSpec.UseSiteTarget.GET
            }
            if (setter) {
                targets += AnnotationSpec.UseSiteTarget.SET
            }
            if (property) {
                targets += AnnotationSpec.UseSiteTarget.PROPERTY
            }
            targets
        }

    private fun TypeSpec.Builder.addCopy() {
        addFunction(
            FunSpec
                .builder("copy")
                .returns(getDtoClassName())
                .apply {
                    val args = mutableListOf<String>()
                    for (prop in dtoType.props) {
                        addParameter(
                            ParameterSpec.builder(prop.name, propTypeName(prop))
                                .defaultValue("this.${prop.name}")
                                .build()
                        )
                        args += prop.name
                        statePropName(prop, false)?.let {
                            addParameter(
                                ParameterSpec.builder(it, BOOLEAN)
                                    .defaultValue("this.$it")
                                    .build()
                            )
                            args += it
                        }
                    }
                    addStatement("return %T(%L)", getDtoClassName(), args.joinToString())
                }
                .build()
        )
    }

    private fun TypeSpec.Builder.addHashCode() {
        addFunction(
            FunSpec
                .builder("hashCode")
                .addModifiers(KModifier.PUBLIC, KModifier.OVERRIDE)
                .returns(INT)
                .addCode(
                    CodeBlock
                        .builder()
                        .apply {
                            dtoType.props.forEachIndexed { index, prop ->
                                val hashCodeFunName = if (propTypeName(prop, false).isArray()) {
                                    "contentHashCode"
                                } else {
                                    "hashCode"
                                }
                                addStatement(
                                    "%L %L",
                                    if (index == 0) "var _hash =" else "_hash = 31 * _hash +",
                                    if (prop.isNullable) {
                                        "(this.${prop.alias}?.$hashCodeFunName() ?: 0)"
                                    } else {
                                        "this.${prop.alias}.$hashCodeFunName()"
                                    }
                                )
                                statePropName(prop, false)?.let {
                                    addStatement("_hash = _hash * 31 + this.%L.hashCode()", it)
                                }
                            }
                            addStatement("return _hash")
                        }
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addEquals() {
        addFunction(
            FunSpec
                .builder("equals")
                .addModifiers(KModifier.PUBLIC, KModifier.OVERRIDE)
                .addParameter("other", ANY.copy(nullable = true))
                .returns(BOOLEAN)
                .addCode(
                    CodeBlock.builder()
                        .apply {
                            addStatement("val _other = other as? %T ?: return false", getDtoClassName())
                            dtoType.props.forEachIndexed { index, prop ->
                                if (index == 0) {
                                    add("return ")
                                }
                                val statePropName = statePropName(prop, false)
                                if (statePropName !== null) {
                                    add("this.%L == _other.%L && (\n", statePropName, statePropName)
                                    indent()
                                    add("!this.%L || ", statePropName)
                                }
                                if (propTypeName(prop, false).isArray()) {
                                    add("this.%L.contentEquals(_other.%L)", prop.alias, prop.alias)
                                } else {
                                    add("this.%L == _other.%L", prop.alias, prop.alias)
                                }
                                if (statePropName !== null) {
                                    unindent()
                                    add("\n)")
                                }
                                if (index + 1 < dtoType.props.size) {
                                    add(" &&")
                                }
                                add("\n")
                            }
                        }
                        .build()
                )
                .build()
        )
    }

    private fun TypeSpec.Builder.addToString() {
        addFunction(
            FunSpec.builder("toString")
                .addModifiers(KModifier.PUBLIC, KModifier.OVERRIDE)
                .returns(STRING)
                .addCode(
                    CodeBlock
                        .builder()
                        .apply {
                            val hashCondProps = dtoType.modifiers.contains(DtoModifier.INPUT) &&
                                    dtoType.dtoProps.any {
                                        statePropName(
                                            it,
                                            false
                                        ) != null || it.inputModifier == DtoModifier.FUZZY
                                    }
                            if (hashCondProps) {
                                addStatement("val builder = StringBuilder()")
                                addStatement("var separator = \"\"")
                                addStatement("builder.append(%S).append('(')", simpleNamePart())
                                for (prop in dtoType.props) {
                                    val stateFieldName = statePropName(prop, false)
                                    if (stateFieldName != null) {
                                        beginControlFlow("if (this.%L)", stateFieldName)
                                    } else if (prop is DtoProp<*, *> && prop.getInputModifier() == DtoModifier.FUZZY) {
                                        beginControlFlow("if (this.%L != null)", prop.getName())
                                    }
                                    addStatement(
                                        "builder.append(separator).append(%S).append(this.%L)",
                                        prop.getName() + '=',
                                        prop.getName()
                                    )
                                    addStatement("separator = \", \"")
                                    if (stateFieldName != null || (prop is DtoProp<*, *> && prop.getInputModifier() == DtoModifier.FUZZY)) {
                                        endControlFlow()
                                    }
                                }
                                addStatement("builder.append(')')")
                                addStatement("return builder.toString()")
                            } else {
                                add("return %S +\n", simpleNamePart() + "(")
                                dtoType.props.forEachIndexed { index, prop ->
                                    add(
                                        "    %S + this.%L + \n",
                                        (if (index == 0) "" else ", ") + prop.name + '=',
                                        prop.name
                                    )
                                }
                                add("    %S\n", ")")
                            }
                        }
                        .build()
                )
                .build()
        )
    }

    private fun simpleNamePart(): String =
        (innerClassName ?: dtoType.name!!).let { name ->
            parent
                ?.let { "${it.simpleNamePart()}.$name" }
                ?: name
        }

    private inner class Document {

        private val dtoTypeDoc: Doc? by lazy {
            Doc.parse(dtoType.doc)
        }

        private val baseTypeDoc: Doc? by lazy {
            Doc.parse(baseDocString)
        }

        val value: String? by lazy {
            (dtoTypeDoc?.toString() ?: baseTypeDoc?.toString())?.replace("%", "%%")
        }

        operator fun get(prop: AbstractProp): String? {
            return getImpl(prop)?.let {
                it.replace("%", "%%")
            }
        }

        @Suppress("UNCHECKED_CAST")
        private fun getImpl(prop: AbstractProp): String? {
            val baseProp = (prop as? DtoProp<*, ImmutableProp?>)?.toTailProp()?.getBaseProp()
            if (prop.doc !== null) {
                val doc = Doc.parse(prop.doc)
                if (doc != null) {
                    return doc.toString()
                }
            }
            val dtoTypeDoc = this.dtoTypeDoc
            if (dtoTypeDoc != null) {
                val name = prop.getAlias() ?: baseProp!!.name
                val doc = dtoTypeDoc.parameterValueMap[name]
                if (doc != null) {
                    return doc
                }
            }
            if (baseProp != null) {
                val doc = Doc.parse(baseDocString(baseProp))
                if (doc != null) {
                    return doc.toString()
                }
            }
            val baseTypeDoc = this.baseTypeDoc
            if (baseTypeDoc != null && baseProp != null) {
                val doc = baseTypeDoc.parameterValueMap[baseProp.name]
                if (doc != null) {
                    return doc
                }
            }
            return null
        }
    }

    private val isImpl: Boolean
        get() = dtoType.baseType.isEntity || !dtoType.modifiers.contains(DtoModifier.SPECIFICATION)

    internal fun statePropName(prop: AbstractProp, builder: Boolean): String? =
        when {
            !prop.isNullable -> null
            !dtoType.modifiers.contains(DtoModifier.INPUT) -> null
            else -> prop.inputModifier?.takeIf {
                (it == DtoModifier.FIXED && builder) || it == DtoModifier.DYNAMIC
            }?.let {
                StringUtil.identifier("is", prop.name, "Loaded")
            }
        }

    private val isBuilderRequired: Boolean by lazy {
        dtoType.modifiers.contains(DtoModifier.INPUT) &&
                dtoType.dtoProps.any { prop ->
                    prop.inputModifier.let { it == DtoModifier.FIXED || it == DtoModifier.DYNAMIC }
                }
    }

    private fun annotatedClientTypeName(
        baseProp: ImmutableProp,
        dtoAnnotations: Collection<Anno>
    ): TypeName {
        val clientTypeName = baseProp.clientClassName
        if (baseProp.converterMetadata !== null) {
            return clientTypeName
        }
        return applyTypeAnnotations(
            clientTypeName,
            baseProp.resolvedType,
            baseProp.propDeclaration.type,
            dtoAnnotations,
            0
        )
    }

    private fun applyTypeAnnotations(
        typeName: TypeName,
        ksType: KSType?,
        ksTypeRef: KSTypeReference?,
        dtoAnnotations: Collection<Anno>,
        depth: Int
    ): TypeName {
        if (ksType === null && ksTypeRef === null) {
            return typeName
        }
        val extraAnnotations = collectTypeAnnotations(ksType, ksTypeRef, dtoAnnotations, depth)
        return when (typeName) {
            is ParameterizedTypeName -> {
                val classifierRef = unwrapClassifierReference(ksTypeRef)
                val refArgs = classifierRef?.typeArguments
                val resolvedArgs = ksType?.arguments
                val annotatedArgs = typeName.typeArguments.mapIndexed { index, argTypeName ->
                    val refArgType = refArgs?.getOrNull(index)?.type
                    val resolvedArg = resolvedArgs?.getOrNull(index)
                    val resolvedArgType = resolvedArg?.type
                    val effectiveRefArg = if (
                        refArgType !== null &&
                        refArgType.fastResolve().declaration !is KSTypeParameter
                    ) {
                        refArgType
                    } else {
                        resolvedArgType
                    }
                    val childKsType = (resolvedArgType ?: refArgType)?.fastResolve()
                    when (argTypeName) {
                        is WildcardTypeName -> when {
                            argTypeName.inTypes.isNotEmpty() ->
                                WildcardTypeName.consumerOf(
                                    applyTypeAnnotations(
                                        argTypeName.inTypes[0],
                                        childKsType,
                                        effectiveRefArg,
                                        dtoAnnotations,
                                        depth + 1
                                    )
                                )
                            argTypeName.outTypes.isNotEmpty() &&
                                argTypeName.outTypes[0] != ANY.copy(nullable = true) ->
                                WildcardTypeName.producerOf(
                                    applyTypeAnnotations(
                                        argTypeName.outTypes[0],
                                        childKsType,
                                        effectiveRefArg,
                                        dtoAnnotations,
                                        depth + 1
                                    )
                                )
                            else -> argTypeName
                        }
                        else -> applyTypeAnnotations(
                            argTypeName,
                            childKsType,
                            effectiveRefArg,
                            dtoAnnotations,
                            depth + 1
                        )
                    }
                }
                typeName.copy(
                    typeArguments = annotatedArgs,
                    annotations = typeName.annotations + extraAnnotations
                )
            }
            else ->
                if (extraAnnotations.isEmpty()) {
                    typeName
                } else {
                    typeName.copy(annotations = typeName.annotations + extraAnnotations)
                }
        }
    }

    private fun unwrapClassifierReference(
        ksTypeRef: KSTypeReference?
    ): KSClassifierReference? {
        var element = ksTypeRef?.element
        while (element is KSParenthesizedReference) {
            element = element.element
        }
        return element as? KSClassifierReference
    }

    private fun collectTypeAnnotations(
        ksType: KSType?,
        ksTypeRef: KSTypeReference?,
        dtoAnnotations: Collection<Anno>,
        depth: Int
    ): List<AnnotationSpec> {
        val result = mutableListOf<AnnotationSpec>()
        val seenRefSpecs = mutableSetOf<String>()
        val candidates = mutableListOf<Pair<KSAnnotation, Boolean>>()
        ksTypeRef?.annotations?.forEach { candidates += it to true }
        ksType?.annotations?.forEach { candidates += it to false }
        for ((annotation, fromRef) in candidates) {
            if (!isCopyableTypeAnnotation(annotation, dtoAnnotations, depth)) {
                continue
            }
            val spec = annotation.toAnnotationSpec().toBuilder().useSiteTarget(null).build()
            val key = spec.toString()
            if (fromRef) {
                seenRefSpecs += key
                result += spec
            } else if (key !in seenRefSpecs) {
                seenRefSpecs += key
                result += spec
            }
        }
        return result
    }

    private fun isCopyableTypeAnnotation(
        annotation: KSAnnotation,
        dtoAnnotations: Collection<Anno>,
        depth: Int
    ): Boolean {
        val effectiveDtoAnnotations = if (depth == 0) dtoAnnotations else emptyList()
        if (!isCopyableAnnotation(annotation, effectiveDtoAnnotations)) {
            return false
        }
        val annoDeclaration = annotation.annotationType.fastResolve().declaration
        val qualifiedName = annoDeclaration.fullName
        if (depth == 0) {
            if (isNullityTypeAnnotation(qualifiedName)) {
                return false
            }
            if (allowedTargets(qualifiedName).isNotEmpty()) {
                return false
            }
        }
        return allowsTypeUsage(annoDeclaration)
    }

    private fun allowsTypeUsage(annoDeclaration: KSDeclaration): Boolean {
        val kotlinTarget = annoDeclaration.annotations.firstOrNull {
            it.fullName == Target::class.qualifiedName
        }
        if (kotlinTarget !== null) {
            return kotlinTarget
                .getEnumListArgument(Target::allowedTargets)
                .contains(AnnotationTarget.TYPE)
        }
        val javaTarget = annoDeclaration.annotations.firstOrNull {
            it.fullName == java.lang.annotation.Target::class.qualifiedName
        } ?: return false
        return javaTarget
            .getEnumListArgument(java.lang.annotation.Target::value)
            .contains(java.lang.annotation.ElementType.TYPE_USE)
    }

    private fun isNullityTypeAnnotation(qualifiedName: String): Boolean {
        val simpleName = qualifiedName.substringAfterLast('.')
        return when (simpleName) {
            "Null", "Nullable", "NotNull", "NonNull" -> true
            else -> qualifiedName == "org.babyfish.jimmer.impl.validation.TNullable"
        }
    }

    private val isHibernateValidatorEnhancementRequired: Boolean by lazy {
        ctx.isHibernateValidatorEnhancement &&
                dtoType.dtoProps.any { it.inputModifier == DtoModifier.DYNAMIC }
    }

    private val baseDocString: String?
        get() = docMetadata.getString(dtoType.baseType.classDeclaration)

    private fun baseDocString(prop: ImmutableProp): String? =
        docMetadata.getString(prop.propDeclaration)

    companion object {

        @JvmStatic
        private val NEW = MemberName("org.babyfish.jimmer.kt", "new")

        @JvmStatic
        private val KOTLIN_DTO_TYPE_NAME = "org.babyfish.jimmer.kt.dto.KotlinDto"

        private fun isJsonPropertyAnnotation(qualifiedName: String): Boolean =
            qualifiedName == org.babyfish.jimmer.json.JsonIgnore::class.qualifiedName ||
                qualifiedName == org.babyfish.jimmer.json.JsonFormat::class.qualifiedName

        internal fun isCopyableAnnotation(annotation: KSAnnotation, dtoAnnotations: Collection<Anno>): Boolean {
            val qualifiedName =
                annotation.annotationType.fastResolve().declaration.qualifiedName?.asString()
                    ?: throw DtoException(
                        """
                        Unable to resolve qualifiedName for annotation: '${annotation.annotationType.fastResolve()}'
                        Possible reasons:
                        1. The annotation's dependency is missing from compilation classpath
                        2. Required library is not included as a dependency
                        3. Dependency is declared with 'implementation' instead of 'api' configuration
                        
                        Solution: Add the corresponding dependency to your build configuration.
                        """.trimIndent()
                    )
            return (
                    qualifiedName != KOTLIN_DTO_TYPE_NAME && (
                            !qualifiedName.startsWith("org.babyfish.jimmer.") ||
                                    isJsonPropertyAnnotation(qualifiedName) ||
                                    qualifiedName.startsWith("org.babyfish.jimmer.client.")
                            ) && dtoAnnotations.none {
                        it.qualifiedName == annotation.annotationType.fastResolve().declaration.qualifiedName?.asString()
                    }
                    )
        }

        internal fun annotationOf(
            anno: Anno,
            resolver: Resolver,
            target: AnnotationSpec.UseSiteTarget? = null,
            native: Boolean = false
        ): AnnotationSpec =
            AnnotationSpec
                .builder(ClassName.bestGuess(anno.qualifiedName))
                .apply {
                    if (anno.valueMap.isNotEmpty()) {
                        addMember(
                            CodeBlock
                                .builder()
                                .apply {
                                    add("\n")
                                    add(anno, resolver, native)
                                    add("\n")
                                }
                                .build()
                        )
                    }
                    target?.let {
                        useSiteTarget(it)
                    }
                }
                .build()

        private fun annotationOf(
            anno: KSAnnotation,
            target: AnnotationSpec.UseSiteTarget
        ): AnnotationSpec =
            anno
                .toAnnotationSpec()
                .toBuilder()
                .useSiteTarget(target)
                .build()

        private fun CodeBlock.Builder.add(
            value: Value,
            type: KSType,
            resolver: Resolver,
            vararg: Boolean = false,
            native: Boolean = false
        ) {
            val elementType = annotationElementType(type, resolver) ?: if (vararg) type else null
            if (elementType != null) {
                val elements = (value as? ArrayValue)?.elements ?: listOf(value)
                add("[\n")
                indent()
                for ((index, element) in elements.withIndex()) {
                    if (index != 0) {
                        add(", \n")
                    }
                    add(element, elementType, resolver, native = native)
                }
                unindent()
                add("\n]")
                return
            }
            when (value) {
                is ArrayValue -> throw DtoException("Annotation parameter of type \"$type\" is not an array")

                is AnnoValue -> {
                    add("%T(", ClassName.bestGuess(value.anno.qualifiedName))
                    if (value.anno.valueMap.isNotEmpty()) {
                        add("\n")
                        add(value.anno, resolver, native)
                        add("\n")
                    }
                    add(")")
                }

                is TypeRefValue -> value.typeRef.let {
                    if (it.isNullable && !native) {
                        add(
                            "java.lang.%L::class",
                            when (it.typeName) {
                                "Char" -> "Character"
                                "Int" -> "Integer"
                                else -> it.typeName
                            }
                        )
                    } else {
                        add("%T::class", typeName(it))
                    }
                }

                is EnumValue -> add(
                    "%T.%N",
                    ClassName.bestGuess(value.qualifiedName),
                    value.constant
                )

                else -> add((value as LiteralValue).value.replace("%", "%%"))
            }
        }

        private fun CodeBlock.Builder.add(anno: Anno, resolver: Resolver, native: Boolean = false) {
            val declaration = resolver.getClassDeclarationByName(anno.qualifiedName)
                ?: throw DtoException("Cannot resolve annotation \"${anno.qualifiedName}\"")
            val constructor = declaration.primaryConstructor
            val parameters = if (constructor != null) {
                constructor.parameters.associate {
                    it.name!!.asString() to AnnotationParameter(it.type.fastResolve(), it.isVararg)
                }
            } else {
                (
                    declaration.getDeclaredFunctions().filter { it.parameters.isEmpty() && it.returnType != null }.map {
                        it.simpleName.asString() to AnnotationParameter(it.returnType!!.fastResolve())
                    } + declaration.getDeclaredProperties().map {
                        it.simpleName.asString() to AnnotationParameter(it.type.fastResolve())
                    }
                ).toMap()
            }
            indent()
            for ((index, entry) in anno.valueMap.entries.withIndex()) {
                if (index != 0) {
                    add(", \n")
                }
                val (name, value) = entry
                val parameter = parameters[name]
                    ?: throw DtoException("Annotation \"${anno.qualifiedName}\" has no parameter \"$name\"")
                add("%N = ", name)
                try {
                    add(value, parameter.type, resolver, parameter.vararg, native)
                } catch (ex: DtoException) {
                    throw DtoException("Illegal argument \"$name\" of annotation \"${anno.qualifiedName}\": ${ex.message}", ex)
                }
            }
            unindent()
        }

        private fun annotationElementType(type: KSType, resolver: Resolver): KSType? {
            val name = type.declaration.qualifiedName?.asString()
            return when (name) {
                "kotlin.Array" -> type.arguments.single().type!!.fastResolve()
                "kotlin.BooleanArray", "kotlin.ByteArray", "kotlin.ShortArray", "kotlin.IntArray",
                "kotlin.LongArray", "kotlin.FloatArray", "kotlin.DoubleArray", "kotlin.CharArray" ->
                    resolver.getClassDeclarationByName(name.removeSuffix("Array"))!!.asType(emptyList())
                else -> null
            }
        }

        private class AnnotationParameter(val type: KSType, val vararg: Boolean = false)

        fun typeName(typeRef: TypeRef?): TypeName {
            val typeName = if (typeRef === null) {
                STAR
            } else {
                when (typeRef.typeName) {
                    TypeRef.TN_BOOLEAN -> BOOLEAN
                    TypeRef.TN_CHAR -> CHAR
                    TypeRef.TN_BYTE -> BYTE
                    TypeRef.TN_SHORT -> SHORT
                    TypeRef.TN_INT -> INT
                    TypeRef.TN_LONG -> LONG
                    TypeRef.TN_FLOAT -> FLOAT
                    TypeRef.TN_DOUBLE -> DOUBLE
                    TypeRef.TN_ANY -> ANY
                    TypeRef.TN_STRING -> STRING
                    TypeRef.TN_ARRAY ->
                        if (typeRef.arguments[0].typeRef == null) {
                            ARRAY.parameterizedBy(STAR)
                        } else if (typeRef.arguments[0].typeRef?.isNullable == true) {
                            ARRAY.parameterizedBy(typeName(typeRef.arguments[0].typeRef))
                        } else {
                            val componentTypeRef = typeRef.arguments[0].typeRef
                            if (componentTypeRef == null) {
                                ARRAY.parameterizedBy(
                                    WildcardTypeName.producerOf(ANY)
                                )
                            } else {
                                when (componentTypeRef.typeName) {
                                    TypeRef.TN_BOOLEAN -> BOOLEAN_ARRAY
                                    TypeRef.TN_CHAR -> CHAR_ARRAY
                                    TypeRef.TN_BYTE -> BYTE_ARRAY
                                    TypeRef.TN_SHORT -> SHORT_ARRAY
                                    TypeRef.TN_INT -> INT_ARRAY
                                    TypeRef.TN_LONG -> LONG_ARRAY
                                    TypeRef.TN_FLOAT -> FLOAT_ARRAY
                                    TypeRef.TN_DOUBLE -> DOUBLE_ARRAY
                                    else -> ARRAY.parameterizedBy(typeName(typeRef.arguments[0].typeRef))
                                }
                            }
                        }

                    TypeRef.TN_ITERABLE -> ITERABLE
                    TypeRef.TN_MUTABLE_ITERABLE -> MUTABLE_ITERABLE
                    TypeRef.TN_COLLECTION -> COLLECTION
                    TypeRef.TN_MUTABLE_COLLECTION -> MUTABLE_COLLECTION
                    TypeRef.TN_LIST -> LIST
                    TypeRef.TN_MUTABLE_LIST -> MUTABLE_LIST
                    TypeRef.TN_SET -> SET
                    TypeRef.TN_MUTABLE_SET -> MUTABLE_SET
                    TypeRef.TN_MAP -> MAP
                    TypeRef.TN_MUTABLE_MAP -> MUTABLE_MAP
                    else -> ClassName.bestGuess(typeRef.typeName)
                }
            }
            val args = typeRef
                ?.arguments
                ?.takeIf { it.isNotEmpty() && typeRef.typeName != TypeRef.TN_ARRAY }
                ?.let { args ->
                    Array(args.size) { i ->
                        typeName(args[i].typeRef).let {
                            when {
                                args[i].isIn -> WildcardTypeName.consumerOf(it)
                                args[i].isOut -> WildcardTypeName.producerOf(it)
                                else -> it
                            }
                        }
                    }
                }
            return if (args == null) {
                typeName
            } else {
                (typeName as ClassName).parameterizedBy(*args)
            }.copy(
                nullable = typeRef?.isNullable ?: false
            )
        }

        private fun defaultValue(prop: UserProp): String? {
            val typeRef = prop.typeRef
            return if (prop.defaultValueText !== null) {
                prop.defaultValueText!!
            } else if (typeRef.isNullable) {
                "null"
            } else {
                when (typeRef.typeName) {
                    TypeRef.TN_BOOLEAN -> "false"
                    TypeRef.TN_CHAR -> "'\\0'"

                    TypeRef.TN_BYTE, TypeRef.TN_SHORT, TypeRef.TN_INT -> "0"
                    TypeRef.TN_LONG -> "0L"
                    TypeRef.TN_FLOAT -> "0F"
                    TypeRef.TN_DOUBLE -> "0.0"

                    TypeRef.TN_STRING -> "\"\""

                    TypeRef.TN_ARRAY -> if (typeRef.arguments[0].typeRef == null) {
                        "emptyArray<Any?>()"
                    } else if (typeRef.arguments[0].typeRef?.isNullable == true) {
                        "emptyArray()"
                    } else {
                        val componentTypeRef = typeRef.arguments[0].typeRef
                        if (componentTypeRef === null) {
                            "emptyArray()"
                        } else {
                            when (componentTypeRef.typeName) {
                                TypeRef.TN_BOOLEAN -> "booleanArrayOf()"
                                TypeRef.TN_CHAR -> "charArrayOf()"
                                TypeRef.TN_BYTE -> "byteArrayOf()"
                                TypeRef.TN_SHORT -> "shortArrayOf()"
                                TypeRef.TN_INT -> "intArrayOf()"
                                TypeRef.TN_LONG -> "longArrayOf()"
                                TypeRef.TN_FLOAT -> "floatArrayOf()"
                                TypeRef.TN_DOUBLE -> "doubleArrayOf()"
                                else -> "emptyArray()"
                            }
                        }
                    }

                    TypeRef.TN_ITERABLE, TypeRef.TN_COLLECTION, TypeRef.TN_LIST ->
                        if (typeRef.arguments[0].typeRef === null) {
                            "emptyList<Any?>()"
                        } else {
                            "emptyList()"
                        }

                    TypeRef.TN_MUTABLE_ITERABLE, TypeRef.TN_MUTABLE_COLLECTION, TypeRef.TN_MUTABLE_LIST ->
                        if (typeRef.arguments[0].typeRef === null) {
                            "mutableListOf<Any?>()"
                        } else {
                            "mutableListOf()"
                        }

                    TypeRef.TN_SET -> "emptySet()"
                    TypeRef.TN_MUTABLE_SET -> "mutableSetOf()"

                    TypeRef.TN_MAP -> "emptyMap()"
                    TypeRef.TN_MUTABLE_MAP -> "mutableMapOf()"

                    else -> null
                }
            }
        }

        private fun String.simpleName() =
            lastIndexOf('.').let {
                if (it == -1) {
                    this
                } else {
                    substring(it + 1)
                }
            }

        private fun TypeName.toList(isList: Boolean) =
            if (isList) {
                LIST.parameterizedBy(this.copy(nullable = false))
            } else {
                this
            }

        private fun TypeName.isArray(): Boolean =
            if (this is ClassName) {
                when (this.reflectionName()) {
                    "kotlin.BooleanArray", "kotlin.CharArray",
                    "kotlin.ByteArray", "kotlin.ShortArray", "kotlin.IntArray", "kotlin.LongArray",
                    "kotlin.FloatArray", "kotlin.DoubleArray",
                    "kotlin.Array",
                        -> true

                    else -> false
                }
            } else if (this is ParameterizedTypeName) {
                this.rawType.isArray()
            } else {
                false
            }

        val DOC_EXPLICIT_FUN = "Avoid anonymous lambda affects coverage of non-kotlin-friendly tools such as jacoco"

        private val EXPRESSION_PACKAGE = "org.babyfish.jimmer.sql.kt.ast.expression"

        // Issue#1218, Avoid bug of kotlinpoet
        private fun standardSpec(spec: AnnotationSpec): AnnotationSpec {
            var modifiedIndex = -1
            for (i in spec.members.indices) {
                val text = spec.members[i].toString()
                val eqIndex = text.indexOf('=')
                val modified = if (eqIndex == -1) {
                    true
                } else {
                    val quoteIndex = text.indexOf('"')
                    quoteIndex != -1 && quoteIndex < eqIndex
                }
                if (modified) {
                    if (modifiedIndex != -1) {
                        return spec
                    }
                    modifiedIndex = i
                }
            }
            if (modifiedIndex == -1) {
                return spec
            }
            val builder = spec.toBuilder()
            builder.members[modifiedIndex] = CodeBlock
                .builder()
                .add("value = ")
                .add(builder.members[modifiedIndex])
                .build()
            return builder.build()
        }
    }
}
