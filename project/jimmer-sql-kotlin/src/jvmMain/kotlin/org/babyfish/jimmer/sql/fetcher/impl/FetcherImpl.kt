package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.Dependency
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.ManyToManyView
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.OneToOne
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.FieldConfig
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import org.babyfish.jimmer.sql.fetcher.RecursionStrategy
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import java.util.Collections
import java.util.HashMap
import java.util.LinkedHashMap
import java.util.LinkedList
import java.util.Objects
import java.util.function.Consumer
import java.util.stream.Collectors
import java.util.stream.Stream

open class FetcherImpl<E> : FetcherImplementor<E> {

    internal val prev: FetcherImpl<E>?

    final override val immutableType: ImmutableType

    internal val negative: Boolean

    internal val implicit: Boolean

    internal val rawId: Boolean

    internal val prop: ImmutableProp?

    private val filter: FieldFilter<*>?

    private val batchSize: Int

    private val limit: Int

    private val offset: Int

    private val recursionStrategy: RecursionStrategy<*>?

    private val fetchType: ReferenceFetchType

    internal val childFetcher: FetcherImpl<*>?

    internal val typeBranchFetcher: FetcherImpl<*>?

    private var fieldMapCache: Map<String, Field>? = null

    private var typeBranchFetcherMapCache: Map<ImmutableType, Fetcher<*>>? = null

    private var isSimpleFetcherCache: Boolean? = null

    @Transient
    private var hash: Int = 0

    constructor(javaClass: Class<E>) : this(javaClass, null)

    constructor(javaClass: Class<E>, base: FetcherImpl<E>?) {
        if (base != null) {
            if (base.javaClass != javaClass) {
                throw IllegalArgumentException(
                    "The owner type of base fetcher must be \"" +
                        javaClass.name +
                        "\""
                )
            }
            this.prev = base.prev
            this.immutableType = base.immutableType
            this.negative = base.negative
            this.implicit = base.implicit
            this.rawId = base.rawId
            this.prop = base.prop
            this.filter = base.filter
            this.batchSize = base.batchSize
            this.limit = base.limit
            this.offset = base.offset
            this.recursionStrategy = base.recursionStrategy
            this.fetchType = base.fetchType
            this.childFetcher = base.childFetcher
            this.typeBranchFetcher = base.typeBranchFetcher
        } else {
            this.prev = null
            this.immutableType = ImmutableType.get(javaClass)
            this.negative = false
            this.implicit = false
            this.rawId = false
            this.prop = immutableType.idProp
            this.filter = null
            this.batchSize = 0
            this.limit = Int.MAX_VALUE
            this.offset = 0
            this.recursionStrategy = null
            this.fetchType = ReferenceFetchType.AUTO
            this.childFetcher = null
            this.typeBranchFetcher = null
        }
    }

    protected constructor(
        prev: FetcherImpl<E>,
        prop: ImmutableProp,
        negative: Boolean,
        idOnlyFetchType: IdOnlyFetchType?
    ) {
        this.prev = prev
        this.immutableType = prev.immutableType
        this.negative = negative
        this.implicit = false
        this.rawId = idOnlyFetchType == IdOnlyFetchType.RAW
        this.prop = prop
        this.filter = null
        this.batchSize = 0
        this.limit = Int.MAX_VALUE
        this.offset = 0
        this.recursionStrategy = null
        this.fetchType = ReferenceFetchType.AUTO
        this.childFetcher = if (negative || !prop.isAssociation(TargetLevel.PERSISTENT)) {
            null
        } else {
            fetcherOf<Any?>(prop.targetType!!.javaClass)
        }
        this.typeBranchFetcher = null
    }

    @Suppress("UNCHECKED_CAST")
    protected constructor(
        prev: FetcherImpl<E>,
        prop: ImmutableProp,
        fieldConfig: FieldConfig<*, out Table<*>>?
    ) {
        this.prev = prev
        this.immutableType = prev.immutableType
        this.negative = false
        this.implicit = false
        this.rawId = false
        this.prop = prop
        if (fieldConfig != null) {
            val loaderImpl = fieldConfig as FieldConfigImpl<Any, Table<Any>>
            this.filter = loaderImpl.getFilter()
            this.batchSize = loaderImpl.getBatchSize()
            this.limit = if (prop.isReferenceList(TargetLevel.PERSISTENT)) loaderImpl.getLimit() else Int.MAX_VALUE
            this.offset = if (prop.isAssociation(TargetLevel.PERSISTENT)) loaderImpl.getOffset() else 0
            this.recursionStrategy = loaderImpl.getRecursionStrategy()
            this.fetchType = loaderImpl.getFetchType()
            this.childFetcher = standardChildFetcher(loaderImpl)
        } else {
            this.filter = null
            this.batchSize = 0
            this.limit = Int.MAX_VALUE
            this.offset = 0
            this.recursionStrategy = null
            this.fetchType = ReferenceFetchType.AUTO
            this.childFetcher = null
        }
        this.typeBranchFetcher = null
    }

    internal constructor(
        prev: FetcherImpl<E>?,
        base: FetcherImpl<E>,
        child: FetcherImpl<*>?
    ) {
        this.prev = prev
        this.immutableType = base.immutableType
        this.negative = base.negative
        this.implicit = false
        this.rawId = base.rawId
        this.prop = base.prop
        this.filter = base.filter
        this.batchSize = base.batchSize
        this.limit = base.limit
        this.offset = base.offset
        this.recursionStrategy = if (child != null) base.recursionStrategy else null
        this.fetchType = if (child != null) base.fetchType else ReferenceFetchType.AUTO
        this.childFetcher = child
        this.typeBranchFetcher = base.typeBranchFetcher
    }

    constructor(
        prev: FetcherImpl<E>?,
        typeBranchFetcher: FetcherImpl<*>
    ) {
        this.prev = prev
        this.immutableType = prev!!.immutableType
        this.negative = false
        this.implicit = false
        this.rawId = false
        this.prop = null
        this.filter = null
        this.batchSize = 0
        this.limit = Int.MAX_VALUE
        this.offset = 0
        this.recursionStrategy = null
        this.fetchType = ReferenceFetchType.AUTO
        this.childFetcher = null
        this.typeBranchFetcher = typeBranchFetcher
    }

    constructor(
        prev: FetcherImpl<E>?,
        prop: ImmutableProp,
        child: FetcherImpl<*>?,
        implicit: Boolean
    ) {
        this.prev = prev
        this.immutableType = prev?.immutableType ?: prop.declaringType
        this.negative = false
        this.implicit = implicit
        this.rawId = false
        this.prop = prop
        this.filter = null
        this.batchSize = prev?.batchSize ?: 0
        this.limit = Int.MAX_VALUE
        this.offset = 0
        this.recursionStrategy = null
        this.fetchType = ReferenceFetchType.AUTO
        this.childFetcher = child
        this.typeBranchFetcher = null
    }

    @Suppress("UNCHECKED_CAST")
    override val javaClass: Class<E>
        get() = immutableType.javaClass as Class<E>

    override val fieldMap: Map<String, Field>
        get() {
            fieldMapCache?.let { return it }
            val map = HashMap<String, Field?>()
            val orderedNames = LinkedList<String>()
            var current: FetcherImpl<E>? = this
            while (current != null) {
                val fetcher = current
                val fetcherProp = fetcher.prop
                if (fetcherProp != null) {
                    val name = fetcherProp.name
                    val field: Field? = if (fetcher.negative) {
                        null
                    } else {
                        FieldImpl(
                            immutableType,
                            fetcherProp,
                            fetcher.filter,
                            fetcher.batchSize,
                            fetcher.limit,
                            fetcher.offset,
                            fetcher.recursionStrategy,
                            fetcher.fetchType,
                            if (fetcher.recursionStrategy == null) {
                                fetcher.childFetcher
                            } else {
                                this.realRecursiveChild(fetcher)
                            },
                            fetcher.implicit,
                            fetcher.rawId
                        )
                    }
                    if (!map.containsKey(name)) {
                        map[name] = field
                        orderedNames.add(0, name)
                    }
                }
                current = fetcher.prev
            }
            val orderedMap = LinkedHashMap<String, Field>()
            val extensionFields = LinkedList<Field>()
            for (name in orderedNames) {
                val field = map[name]
                if (field != null) {
                    orderedMap[name] = field
                    val prop = field.prop
                    if (prop.dependencies.isNotEmpty()) {
                        extensionFields.add(field)
                    }
                }
            }
            val selfProp = prop
            val selfFilter = filter
            while (extensionFields.isNotEmpty()) {
                val field = extensionFields.removeAt(0)
                for (dependency in getLeafDependencies(field.prop)) {
                    val dependencyProps = dependency.props
                    val depProp = dependencyProps[0]
                    val deeperDepProp = if (dependencyProps.size > 1) dependencyProps[1] else null
                    val existingDependencyField = orderedMap[depProp.name]
                    if (existingDependencyField == null) {
                        val childFetcher: FetcherImpl<*>? = if (field.prop.manyToManyViewBaseProp != null) {
                            (fetcherOf<Any?>(depProp.targetType!!.javaClass)
                                .add(deeperDepProp!!.name, field.childFetcher) as FetcherImpl<*>)
                        } else if (deeperDepProp != null) {
                            createFormulaChildFetcher(dependency)
                        } else {
                            null
                        }
                        val dependencyField = FieldImpl(
                            immutableType,
                            depProp,
                            if (deeperDepProp != null && selfFilter != null) {
                                MiddleEntityJoinFieldFilter(
                                    field.filter as FieldFilter<Table<*>>,
                                    deeperDepProp.name
                                )
                            } else {
                                null
                            },
                            field.batchSize,
                            field.limit,
                            field.offset,
                            null,
                            field.fetchType,
                            childFetcher,
                            true,
                            field.isRawId
                        )
                        orderedMap[depProp.name] = dependencyField
                        if (selfProp != null && selfProp.isFormula && selfProp.sqlTemplate !is FormulaTemplate) {
                            extensionFields.add(dependencyField)
                        }
                    } else if (deeperDepProp != null) {
                        var childFetcher =
                            existingDependencyField.childFetcher as FetcherImplementor<*>?
                        try {
                            val associationBaseProp = selfProp?.manyToManyViewBaseProp
                            if (associationBaseProp != null) {
                                if (field.recursionStrategy != null) {
                                    throw IllegalStateException(
                                        "The the association view property \"" +
                                            selfProp +
                                            "\" is fetched recursively, " +
                                            "the base association \"" +
                                            associationBaseProp +
                                            "\" cannot be fetched"
                                    )
                                }
                                val nonNullChildFetcher = childFetcher!!
                                val deeperField = nonNullChildFetcher.fieldMap[deeperDepProp.name]
                                val deeperFetcher = deeperField?.childFetcher
                                childFetcher = nonNullChildFetcher.add(
                                    deeperDepProp.name,
                                    FetcherMergeContext().merge(
                                        field.childFetcher,
                                        deeperFetcher,
                                        depProp.isEmbedded(EmbeddedLevel.SCALAR)
                                    )
                                ) as FetcherImplementor<*>
                            } else {
                                childFetcher = FetcherMergeContext().merge(
                                    createFormulaChildFetcher(dependency),
                                    childFetcher,
                                    depProp.isEmbedded(EmbeddedLevel.SCALAR)
                                ) as FetcherImplementor<*>?
                            }
                        } catch (ex: FetcherMergeContext.ConflictException) {
                            throw IllegalArgumentException(
                                "Cannot merge the fetcher field \"" +
                                    field.prop.name +
                                    ex.path +
                                    "\" and \"" +
                                    depProp.name +
                                    '.' +
                                    deeperDepProp.name +
                                    ex.path +
                                    "\", the configuration `" +
                                    ex.cfgName +
                                    "` is conflict"
                            )
                        }
                        val dependencyField = FieldImpl(
                            existingDependencyField as FieldImpl,
                            childFetcher as FetcherImpl<*>?
                        )
                        orderedMap[depProp.name] = dependencyField
                    }
                }
            }
            val result = Collections.unmodifiableMap(orderedMap)
            fieldMapCache = result
            return result
        }

    override fun __getTypeBranchFetcherMap(): Map<ImmutableType, Fetcher<*>> {
        typeBranchFetcherMapCache?.let { return it }
        val typeBranchFetchers = LinkedList<FetcherImpl<*>>()
        var current: FetcherImpl<E>? = this
        while (current != null) {
            val fetcher = current
            val branchFetcher = fetcher.typeBranchFetcher
            if (branchFetcher != null) {
                typeBranchFetchers.addFirst(branchFetcher)
            }
            current = fetcher.prev
        }
        val result: Map<ImmutableType, Fetcher<*>> = if (typeBranchFetchers.isEmpty()) {
            Collections.emptyMap()
        } else {
            val mergedMap = LinkedHashMap<ImmutableType, Fetcher<*>>()
            for (typeBranchFetcher in typeBranchFetchers) {
                val branchType = typeBranchFetcher.immutableType
                val oldFetcher = mergedMap[branchType]
                if (oldFetcher == null) {
                    mergedMap[branchType] = typeBranchFetcher
                } else {
                    try {
                        mergedMap[branchType] = FetcherMergeContext().merge(
                            oldFetcher,
                            typeBranchFetcher,
                            false
                        )!!
                    } catch (ex: FetcherMergeContext.ConflictException) {
                        throw IllegalArgumentException(
                            "Cannot merge the type branch fetcher \"" +
                                branchType +
                                ex.path +
                                "\", the configuration `" +
                                ex.cfgName +
                                "` is conflict"
                        )
                    }
                }
            }
            Collections.unmodifiableMap(mergedMap)
        }
        typeBranchFetcherMapCache = result
        return result
    }

    @NewChain
    override fun allTableFields(): FetcherImplementor<E> {
        var fetcher: FetcherImpl<E> = this
        for (prop in immutableType.selectableProps.values) {
            val idViewProp = prop.idViewProp
            fetcher = fetcher.addImpl(idViewProp ?: prop, null)
        }
        return fetcher
    }

    @NewChain
    override fun allScalarFields(): FetcherImplementor<E> {
        var fetcher: FetcherImpl<E> = this
        for (prop in immutableType.selectableScalarProps.values) {
            fetcher = fetcher.addImpl(prop, null)
        }
        return fetcher
    }

    override fun allReferenceFields(): Fetcher<E> {
        var fetcher: FetcherImpl<E> = this
        for (prop in immutableType.referenceProps.values) {
            val idViewProp = prop.idViewProp
            fetcher = fetcher.addImpl(idViewProp ?: prop, null)
        }
        return fetcher
    }

    @NewChain
    override fun add(prop: String?): FetcherImplementor<E> {
        val immutableProp = immutableType.getProp(Objects.requireNonNull(prop, "'prop' cannot be null")!!)
        return addImpl(immutableProp, false, IdOnlyFetchType.DEFAULT)
    }

    @NewChain
    override fun remove(prop: String?): FetcherImplementor<E> {
        val immutableProp = immutableType.getProp(Objects.requireNonNull(prop, "'prop' cannot be null")!!)
        if (immutableProp.isId) {
            throw IllegalArgumentException(
                "Id property \"" +
                    immutableProp +
                    "\" cannot be removed"
            )
        }
        return addImpl(immutableProp, true, IdOnlyFetchType.DEFAULT)
    }

    @NewChain
    override fun add(prop: String?, childFetcher: Fetcher<*>?): FetcherImplementor<E> =
        add(prop, childFetcher, null)

    @Suppress("UNCHECKED_CAST")
    @NewChain
    override fun add(
        prop: String?,
        childFetcher: Fetcher<*>?,
        loaderBlock: Consumer<out FieldConfig<*, out Table<*>>>?
    ): FetcherImplementor<E> {
        val propName = Objects.requireNonNull(prop, "'prop' cannot be null")!!
        val immutableProp = immutableType.getProp(propName)
        if (childFetcher != null &&
            !immutableProp.isAssociation(TargetLevel.ENTITY) &&
            !immutableProp.isEmbedded(EmbeddedLevel.SCALAR)
        ) {
            throw IllegalArgumentException(
                "Cannot load the property \"" +
                    immutableProp +
                    "\" with child fetcher because it is neither association nor embeddable"
            )
        }
        if (childFetcher != null &&
            immutableProp.targetType!!.javaClass != childFetcher.javaClass
        ) {
            throw IllegalArgumentException("Illegal type of childFetcher")
        }
        val loaderImpl = FieldConfigImpl<Any, Table<Any>>(
            immutableProp,
            childFetcher as FetcherImpl<*>?
        )
        if (loaderBlock != null) {
            (loaderBlock as Consumer<FieldConfig<Any, Table<Any>>>).accept(loaderImpl)
            validateConfig(immutableProp, loaderImpl)
            if (loaderImpl.getRecursionStrategy() != null) {
                validateRecursiveProp(immutableProp)
                if (childFetcher != null) {
                    throw IllegalArgumentException(
                        "Fetcher field based on \"" +
                            immutableProp +
                            "\" cannot have child fetcher because itself is recursive field"
                    )
                }
                if (loaderImpl.getFetchType() == ReferenceFetchType.JOIN_IF_NO_CACHE ||
                    loaderImpl.getFetchType() == ReferenceFetchType.JOIN_ALWAYS
                ) {
                    throw IllegalArgumentException(
                        "Fetcher field based on \"" +
                            immutableProp +
                            "\" cannot use join fetch because itself is recursive field"
                    )
                }
            }
        }
        val associationBaseProp = immutableProp.manyToManyViewBaseProp
        val associationViewProp = immutableProp.manyToManyViewBaseProp
        if (associationBaseProp != null && loaderImpl.getRecursionStrategy() != null) {
            if (findPrev(associationBaseProp.name) != null) {
                throw IllegalStateException(
                    "The the association view property \"" +
                        propName +
                        "\" is fetched recursively, " +
                        "the base association \"" +
                        associationBaseProp +
                        "\" cannot be fetched"
                )
            }
        } else if (associationViewProp != null) {
            val viewFetcher = findPrev(associationViewProp.name)
            if (viewFetcher != null && viewFetcher.recursionStrategy != null) {
                throw IllegalStateException(
                    "The the association view property \"" +
                        associationViewProp +
                        "\" is fetched recursively, " +
                        "the base association \"" +
                        propName +
                        "\" cannot be fetched"
                )
            }
        }
        return addImpl(immutableProp, loaderImpl)
    }

    private fun findPrev(name: String): FetcherImpl<E>? {
        var current: FetcherImpl<E>? = this
        while (current != null) {
            val f = current
            val fProp = f.prop
            if (fProp != null && fProp.name == name) {
                return if (f.negative) null else f
            }
            current = f.prev
        }
        return null
    }

    @Suppress("UNCHECKED_CAST")
    @NewChain
    override fun addRecursion(
        prop: String?,
        loaderBlock: Consumer<out FieldConfig<*, out Table<*>>>?
    ): FetcherImplementor<E> {
        val propName = Objects.requireNonNull(prop, "'prop' cannot be null")!!
        val immutableProp = immutableType.getProp(propName)
        validateRecursiveProp(immutableProp)
        val loaderImpl = FieldConfigImpl<Any, Table<Any>>(immutableProp, null)
        if (loaderBlock != null) {
            (loaderBlock as Consumer<FieldConfig<Any, Table<Any>>>).accept(loaderImpl)
            validateConfig(immutableProp, loaderImpl)
        }
        if (loaderImpl.getRecursionStrategy() == null) {
            loaderImpl.recursive(DefaultRecursionStrategy.of<Any>(Int.MAX_VALUE))
        }
        return addImpl(immutableProp, loaderImpl)
    }

    override fun add(prop: String?, referenceType: IdOnlyFetchType?): FetcherImplementor<E> {
        val propName = Objects.requireNonNull(prop, "'prop' cannot be null")!!
        val immutableProp = immutableType.getProp(propName)
        var associationProp = immutableProp.idViewBaseProp
        if (associationProp == null) {
            associationProp = immutableProp
        }
        var effectiveType = referenceType
        if (!associationProp.isAssociation(TargetLevel.PERSISTENT) || associationProp.mappedBy != null) {
            effectiveType = IdOnlyFetchType.DEFAULT
        }
        return addImpl(immutableProp, false, effectiveType)
    }

    @NewChain
    override fun __forType(typeBranchFetcher: Fetcher<*>?): FetcherImplementor<E> {
        val branchFetcher = Objects.requireNonNull(
            typeBranchFetcher,
            "'typeBranchFetcher' cannot be null"
        )!!
        val branchType = branchFetcher.immutableType
        val inheritanceInfo = immutableType.inheritanceInfo
        if (inheritanceInfo == null || branchType == immutableType || !immutableType.isAssignableFrom(branchType)) {
            throw IllegalArgumentException(
                "The fetcher type \"" +
                    branchType +
                    "\" is not supported type branch of \"" +
                    immutableType +
                    "\"; only strict derived type branch fetchers are supported currently"
            )
        }
        if (inheritanceInfo.getConcreteTypes(branchType).isEmpty()) {
            throw ExecutionException(
                "Cannot add type branch fetcher for \"" +
                    branchType +
                    "\" because it is abstract and has no instantiable type"
            )
        }
        return createFetcher(branchFetcher as FetcherImpl<*>)
    }

    @NewChain
    private fun addImpl(
        prop: ImmutableProp,
        negative: Boolean,
        idOnlyFetchType: IdOnlyFetchType?
    ): FetcherImpl<E> {
        if (prop.isId) {
            return this
        }
        if (prop.isTransient && !prop.hasTransientResolver()) {
            throw IllegalArgumentException(
                "Cannot fetch \"" +
                    prop +
                    "\", it is transient property without resolver"
            )
        }
        return createFetcher(prop, negative, idOnlyFetchType)
    }

    @NewChain
    private fun addImpl(
        prop: ImmutableProp,
        loader: FieldConfigImpl<Any, Table<Any>>?
    ): FetcherImpl<E> {
        if (prop.isId) {
            return this
        }
        return createFetcher(prop, loader)
    }

    private fun realRecursiveChild(recursivePropHolder: FetcherImpl<E>): FetcherImpl<E> {
        val subFetchers = ArrayList<FetcherImpl<E>>()
        var current: FetcherImpl<E>? = this
        while (current != null) {
            val f = current
            if (f.recursionStrategy == null) {
                subFetchers.add(f)
            }
            current = f.prev
        }
        var realRecursiveChild = FetcherImpl(javaClass)
        for (i in subFetchers.size - 1 downTo 0) {
            val subFetcher = subFetchers[i]
            realRecursiveChild = FetcherImpl(realRecursiveChild, subFetcher, subFetcher.childFetcher)
        }
        if (recursivePropHolder.prop!!.isColumnDefinition) {
            realRecursiveChild = FetcherImpl(realRecursiveChild, recursivePropHolder, null)
            val deeperField = realRecursiveChild.fieldMap[realRecursiveChild.prop!!.name] as FieldImpl
            deeperField.initializeRecursiveParent(recursivePropHolder)
        }
        return realRecursiveChild
    }

    override fun hashCode(): Int {
        var h = hash
        if (h == 0) {
            h = immutableType.hashCode() xor fieldMap.hashCode() xor __getTypeBranchFetcherMap().hashCode()
            if (h == 0) {
                h = -1
            }
            this.hash = h
        }
        return h
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is Fetcher<*>) {
            return false
        }
        return this.immutableType === other.immutableType &&
            this.fieldMap == other.fieldMap &&
            this.__getTypeBranchFetcherMap() == typeBranchFetcherMap(other)
    }

    override fun toString(): String = toString(false)

    override fun toString(multiLine: Boolean): String {
        val writer = FetcherWriter(if (multiLine) 4 else 0)
        writer.writeRoot(this)
        return writer.toString()
    }

    override fun __isSimpleFetcher(): Boolean {
        isSimpleFetcherCache?.let { return it }
        var isSimple = __getTypeBranchFetcherMap().isEmpty()
        if (isSimple) {
            for (field in fieldMap.values) {
                if (!field.isSimpleField) {
                    isSimple = false
                    break
                }
            }
        }
        isSimpleFetcherCache = isSimple
        return isSimple
    }

    override fun __contains(prop: String): Boolean {
        var current: FetcherImpl<E>? = this
        while (current != null) {
            val fetcher = current
            val fetcherProp = fetcher.prop
            if (fetcherProp != null && fetcherProp.name == prop) {
                return !fetcher.negative
            }
            current = fetcher.prev
        }
        return false
    }

    protected open fun createFetcher(
        prop: ImmutableProp,
        negative: Boolean,
        idOnlyFetchType: IdOnlyFetchType?
    ): FetcherImpl<E> = FetcherImpl(this, prop, negative, idOnlyFetchType)

    protected open fun createFetcher(
        prop: ImmutableProp,
        fieldConfig: FieldConfig<*, out Table<*>>?
    ): FetcherImpl<E> = FetcherImpl(this, prop, fieldConfig)

    protected open fun createFetcher(typeBranchFetcher: FetcherImpl<*>): FetcherImpl<E> =
        FetcherImpl(this, typeBranchFetcher)

    companion object {

        @Suppress("UNCHECKED_CAST")
        private fun <E> fetcherOf(javaClass: Class<*>): FetcherImpl<E> =
            FetcherImpl(javaClass as Class<E>)

        private fun typeBranchFetcherMap(fetcher: Fetcher<*>): Map<ImmutableType, Fetcher<*>> =
            if (fetcher is FetcherImplementor<*>) {
                fetcher.__getTypeBranchFetcherMap()
            } else {
                Collections.emptyMap()
            }

        private fun standardChildFetcher(
            loaderImpl: FieldConfigImpl<Any, Table<Any>>
        ): FetcherImpl<*>? {
            var childFetcher = loaderImpl.getChildFetcher()
            if (!loaderImpl.getProp().isColumnDefinition) {
                return childFetcher
            }
            val strategy = loaderImpl.getRecursionStrategy()
            if (strategy == null) {
                return childFetcher
            }
            if (strategy is DefaultRecursionStrategy<*> && strategy.getDepth() == 1) {
                return childFetcher
            }
            if (childFetcher == null) {
                childFetcher = fetcherOf<Any?>(loaderImpl.getProp().elementClass)
            }
            childFetcher = (childFetcher as FetcherImpl<*>).add(loaderImpl.getProp().name) as FetcherImpl<*>
            return childFetcher
        }

        private fun validateRecursiveProp(immutableProp: ImmutableProp) {
            if (!immutableProp.isAssociation(TargetLevel.ENTITY)) {
                throw IllegalArgumentException(
                    "Fetcher field based on \"" +
                        immutableProp +
                        "\" cannot be recursive because it is the property is not association"
                )
            }
            if (!immutableProp.declaringType.isEntity) {
                throw IllegalArgumentException(
                    "Fetcher field based on \"" +
                        immutableProp +
                        "\" cannot be recursive because the declaring type \"" +
                        immutableProp.declaringType +
                        "\" is not entity type"
                )
            }
            if (!immutableProp.declaringType.isAssignableFrom(immutableProp.targetType!!)) {
                throw IllegalArgumentException(
                    "Fetcher field based on \"" +
                        immutableProp +
                        "\" cannot be recursive because the declaring type \"" +
                        immutableProp.declaringType +
                        "\" is not assignable from the target type \"" +
                        immutableProp.targetType +
                        "\""
                )
            }
        }

        private fun validateConfig(
            immutableProp: ImmutableProp,
            loaderImpl: FieldConfigImpl<Any, Table<Any>>
        ) {
            if (immutableProp.isRemote) {
                if (loaderImpl.getFilter() != null) {
                    throw IllegalArgumentException(
                        "Fetcher field based one \"" +
                            immutableProp +
                            "\" does not support `filter` because the association is remote"
                    )
                }
                if (loaderImpl.getLimit() != Int.MAX_VALUE || loaderImpl.getOffset() != 0) {
                    if (immutableProp.isRemote) {
                        throw IllegalArgumentException(
                            "Fetcher field based one \"" +
                                immutableProp +
                                "\" does not support `pagination` because the association is remote"
                        )
                    }
                    if (!immutableProp.isReferenceList(TargetLevel.PERSISTENT)) {
                        throw IllegalArgumentException(
                            "Fetcher field based one \"" +
                                immutableProp +
                                "\" does not support `pagination` because the association is not list(one-to-many/many-to-many)"
                        )
                    }
                }
            }
            if (immutableProp.manyToManyViewBaseProp != null &&
                loaderImpl.getRecursionStrategy() != null
            ) {
                throw IllegalArgumentException(
                    "Fetcher field based on \"" +
                        immutableProp +
                        "\" does not support recursion strategy because it is decorated by @" +
                        ManyToManyView::class.java.name
                )
            }
            if (!immutableProp.isAssociation(TargetLevel.PERSISTENT) ||
                immutableProp.isReferenceList(TargetLevel.PERSISTENT)
            ) {
                val fetchType = loaderImpl.getFetchType()
                if (fetchType == ReferenceFetchType.JOIN_IF_NO_CACHE || fetchType == ReferenceFetchType.JOIN_ALWAYS) {
                    throw IllegalArgumentException(
                        "Fetcher field based on \"" +
                            immutableProp +
                            "\" does not support join fetch because it is not decorated by \"@" +
                            ManyToOne::class.java.name +
                            "\" or \"@" +
                            OneToOne::class.java.name +
                            "\""
                    )
                }
            }
            if (loaderImpl.getRecursionStrategy() != null) {
                val fetchType = loaderImpl.getFetchType()
                if (fetchType == ReferenceFetchType.JOIN_IF_NO_CACHE || fetchType == ReferenceFetchType.JOIN_ALWAYS) {
                    throw IllegalArgumentException(
                        "Fetcher field based on \"" +
                            immutableProp +
                            "\" does not support join fetch because it is recursive property"
                    )
                }
            }
        }

        private fun createFormulaChildFetcher(dependency: Dependency): FetcherImpl<*>? {
            val props = dependency.props
            if (props.size < 2) {
                return null
            }
            var childFetcher: FetcherImpl<*>? = null
            for (i in props.size - 1 downTo 1) {
                val prop = props[i]
                childFetcher = FetcherImpl<Any?>(
                    if (prop.declaringType.isEntity) {
                        fetcherOf<Any?>(prop.declaringType.javaClass)
                    } else {
                        null
                    },
                    prop,
                    childFetcher,
                    true
                )
            }
            return childFetcher
        }

        private fun getLeafDependencies(prop: ImmutableProp): List<Dependency> =
            getLeafDependenciesStream(prop).collect(Collectors.toList())

        private fun getLeafDependenciesStream(prop: ImmutableProp): Stream<Dependency> =
            prop.dependencies.stream().flatMap { d ->
                val depProp = d.props[0]
                if (depProp.isFormula) {
                    getLeafDependenciesStream(depProp)
                } else {
                    Stream.of(d)
                }
            }
    }
}
