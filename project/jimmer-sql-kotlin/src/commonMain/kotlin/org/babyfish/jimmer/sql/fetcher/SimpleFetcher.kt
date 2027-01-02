package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.immutablePropIsColumnDefinition
import org.babyfish.jimmer.meta.immutablePropIsTransient
import org.babyfish.jimmer.meta.immutableTypeIdProp
import org.babyfish.jimmer.meta.immutableTypeKClass
import org.babyfish.jimmer.meta.getProp
import org.babyfish.jimmer.sql.fetcher.impl.DefaultRecursionStrategy
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.PlatformConsumer
import org.babyfish.jimmer.sql.compat.platformClassOf

/** Factory for common/native [Fetcher] instances. */
object Fetchers {
    fun <E : Any> of(type: ImmutableType): Fetcher<E> = SimpleFetcher(type, emptyMap(), null)
}

private fun isIdViewProp(prop: ImmutableProp): Boolean {
    val baseName: String
    val expectedCategory: ImmutablePropCategory
    when {
        prop.category == ImmutablePropCategory.SCALAR &&
            prop.name.endsWith("Id") &&
            prop.name.length > 2 -> {
            baseName = prop.name.removeSuffix("Id")
            expectedCategory = ImmutablePropCategory.REFERENCE
        }
        prop.category == ImmutablePropCategory.SCALAR_LIST &&
            prop.name.endsWith("Ids") &&
            prop.name.length > 3 -> {
            baseName = prop.name.removeSuffix("Ids") + "s"
            expectedCategory = ImmutablePropCategory.REFERENCE_LIST
        }
        else -> return false
    }
    return prop.declaringType.props.values.any {
        it !== prop &&
            it.name == baseName &&
            it.category == expectedCategory
    }
}

private class SimpleField(
    override val entityType: ImmutableType,
    override val prop: ImmutableProp,
    override val filter: FieldFilter<*>?,
    override val batchSize: Int,
    override val limit: Int,
    override val offset: Int,
    override val recursionStrategy: RecursionStrategy<*>?,
    override val fetchType: ReferenceFetchType,
    private val child: Fetcher<*>?,
    override val isImplicit: Boolean,
    override val isRawId: Boolean
) : Field {

    override val childFetcher: Fetcher<*>?
        get() = child

    override fun getChildFetcher(resolveRecursion: Boolean): Fetcher<*>? = child

    override val isSimpleField: Boolean
        get() {
            if (!immutablePropIsColumnDefinition(prop)) return false
            val c = child ?: return true
            return c.fieldMap.size == 1 && c.fieldMap.values.first().prop.id == immutableTypeIdProp(prop.targetType).id
        }

    override fun resolveRecursion(): Field = this

    override fun toString(): String = "${prop.name}${child?.let { "($it)" } ?: ""}"
}

private class SimpleFetcher<E : Any>(
    override val immutableType: ImmutableType,
    override val fieldMap: Map<String, Field>,
    private val maxDepth: Int?
) : Fetcher<E> {

    override val javaClass: PlatformClass<E>
        get() {
            @Suppress("UNCHECKED_CAST")
            return platformClassOf(immutableTypeKClass(immutableType)) as PlatformClass<E>
        }

    override fun allScalarFields(): Fetcher<E> = withFields { map ->
        for (prop in immutableType.props.values) {
            if (prop.category == ImmutablePropCategory.SCALAR ||
                prop.category == ImmutablePropCategory.SCALAR_LIST
            ) {
                if (immutablePropIsColumnDefinition(prop) && !immutablePropIsTransient(prop) && !isIdViewProp(prop)) {
                    map[prop.name] = fieldOf(prop, null)
                }
            }
        }
    }

    override fun allReferenceFields(): Fetcher<E> = withFields { map ->
        for (prop in immutableType.props.values) {
            if (prop.category == ImmutablePropCategory.REFERENCE ||
                prop.category == ImmutablePropCategory.REFERENCE_LIST
            ) {
                map[prop.name] = fieldOf(prop, null)
            }
        }
    }

    override fun allTableFields(): Fetcher<E> = withFields { map ->
        for (prop in immutableType.props.values) {
            if (prop.category == ImmutablePropCategory.SCALAR ||
                prop.category == ImmutablePropCategory.SCALAR_LIST ||
                prop.category == ImmutablePropCategory.REFERENCE ||
                prop.category == ImmutablePropCategory.REFERENCE_LIST
            ) {
                if (!immutablePropIsTransient(prop) && !isIdViewProp(prop) &&
                    (prop.category == ImmutablePropCategory.REFERENCE ||
                        prop.category == ImmutablePropCategory.REFERENCE_LIST ||
                        immutablePropIsColumnDefinition(prop))
                ) {
                    map[prop.name] = fieldOf(prop, null)
                }
            }
        }
    }

    override fun add(prop: String?): Fetcher<E> =
        add(prop, null, null)

    override fun add(prop: String?, childFetcher: Fetcher<*>?): Fetcher<E> =
        add(prop, childFetcher, null)

    override fun add(
        prop: String?,
        childFetcher: Fetcher<*>?,
        loaderBlock: PlatformConsumer<out FieldConfig<*, out Table<*>>>?
    ): Fetcher<E> {
        val name = requirePropName(prop)
        val propObj = immutableType.getProp(name)
        val config = Config<E, Table<E>>(propObj, childFetcher)
        if (loaderBlock != null) {
            @Suppress("UNCHECKED_CAST")
            (loaderBlock as PlatformConsumer<FieldConfig<*, out Table<*>>>).accept(config)
        }
        val field = config.toField(this, false, false)
        return withFields { it[name] = field }
    }

    override fun addRecursion(
        prop: String?,
        loaderBlock: PlatformConsumer<out FieldConfig<*, out Table<*>>>?
    ): Fetcher<E> {
        val name = requirePropName(prop)
        val propObj = immutableType.getProp(name)
        val config = Config<E, Table<E>>(propObj, this)
        config.depth(maxDepth ?: 2)
        if (loaderBlock != null) {
            @Suppress("UNCHECKED_CAST")
            (loaderBlock as PlatformConsumer<FieldConfig<*, out Table<*>>>).accept(config)
        }
        val field = config.toField(this, false, false)
        return withFields { it[name] = field }
    }

    override fun add(prop: String?, referenceType: IdOnlyFetchType?): Fetcher<E> {
        val name = requirePropName(prop)
        val propObj = immutableType.getProp(name)
        val field = fieldOf(propObj, null, rawId = referenceType == IdOnlyFetchType.RAW)
        return withFields { it[name] = field }
    }

    override fun remove(prop: String?): Fetcher<E> {
        val name = prop ?: return this
        if (!fieldMap.containsKey(name)) return this
        return withFields { it.remove(name) }
    }

    override fun toString(multiLine: Boolean): String {
        val prefix = immutableType.toString()
        if (fieldMap.isEmpty()) return "$prefix{}"
        if (!multiLine) return "$prefix{${fieldMap.values.joinToString(",")}}"
        return "$prefix{\n" + fieldMap.values.joinToString("\n") { "  $it" } + "\n}"
    }

    override fun toString(): String = toString(false)

    private fun requirePropName(prop: String?): String =
        prop ?: throw IllegalArgumentException("Property name cannot be null")

    private fun fieldOf(
        prop: ImmutableProp,
        child: Fetcher<*>?,
        rawId: Boolean = false
    ): Field = SimpleField(
        entityType = immutableType,
        prop = prop,
        filter = null,
        batchSize = 0,
        limit = Int.MAX_VALUE,
        offset = 0,
        recursionStrategy = null,
        fetchType = ReferenceFetchType.AUTO,
        child = child,
        isImplicit = false,
        isRawId = rawId
    )

    private fun withFields(block: (MutableMap<String, Field>) -> Unit): Fetcher<E> {
        val map = fieldMap.toMutableMap()
        block(map)
        return SimpleFetcher(immutableType, map.toMap(), maxDepth)
    }
}

private class Config<E : Any, T : Table<E>>(
    private val prop: ImmutableProp,
    private var child: Fetcher<*>?
) : RecursiveReferenceFieldConfig<E, T>, RecursiveListFieldConfig<E, T> {

    private var filter: FieldFilter<T>? = null
    private var batchSize: Int = 0
    private var limit: Int = Int.MAX_VALUE
    private var offset: Int = 0
    private var fetchType: ReferenceFetchType = ReferenceFetchType.AUTO
    private var recursionStrategy: RecursionStrategy<E>? = null

    fun toField(owner: Fetcher<*>, implicit: Boolean, rawId: Boolean): Field =
        SimpleField(
            owner.immutableType,
            prop,
            filter,
            batchSize,
            limit,
            offset,
            recursionStrategy,
            fetchType,
            child,
            implicit,
            rawId
        )

    override fun filter(filter: FieldFilter<T>?): Config<E, T> = apply { this.filter = filter }
    override fun batch(size: Int): Config<E, T> = apply {
        require(size >= 0) { "batchSize cannot be negative" }
        batchSize = size
    }
    override fun limit(limit: Int): Config<E, T> = limit(limit, 0)
    override fun limit(limit: Int, offset: Int): Config<E, T> = apply {
        require(limit >= 0 && offset >= 0 && limit <= Int.MAX_VALUE - offset) { "Illegal limit/offset" }
        this.limit = limit
        this.offset = offset
    }
    override fun fetchType(fetchType: ReferenceFetchType?): Config<E, T> = apply {
        this.fetchType = fetchType ?: ReferenceFetchType.AUTO
    }
    override fun depth(depth: Int): Config<E, T> = recursive(DefaultRecursionStrategy.of(depth))
    override fun recursive(strategy: RecursionStrategy<E>?): Config<E, T> = apply {
        recursionStrategy = strategy
    }
}
