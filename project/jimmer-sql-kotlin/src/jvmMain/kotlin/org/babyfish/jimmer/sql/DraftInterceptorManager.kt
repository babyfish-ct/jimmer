package org.babyfish.jimmer.sql

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.impl.util.TypeCache
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import java.lang.reflect.Type

class DraftInterceptorManager(
    interceptors: Collection<@JvmSuppressWildcards DraftInterceptor<*, *>?>
) {

    private val interceptorMap: Map<ImmutableType, List<DraftInterceptor<*, *>>>

    private val cache: TypeCache<DraftInterceptor<*, *>?> =
        TypeCache(this::create, true)

    init {
        val interceptorMap = HashMap<ImmutableType, MutableList<DraftInterceptor<*, *>>>()
        for (interceptor in interceptors) {
            if (interceptor != null) {
                val argTypes = Generics
                    .getTypeArguments(
                        interceptor.javaClass,
                        DraftInterceptor::class.java
                    )
                if (argTypes.size == 0) {
                    throw IllegalArgumentException(
                        "Illegal draft interceptor type \"" +
                            interceptor.javaClass.name +
                            "\", it extends \"" +
                            DraftInterceptor::class.java.name +
                            "\" but the generic type arguments are not specified"
                    )
                }
                val entityType = argTypes[0]
                val draftType = argTypes[1]
                if (entityType !is Class<*> ||
                    !entityType.isInterface || (
                        entityType.getAnnotation(Entity::class.java) == null &&
                            entityType.getAnnotation(MappedSuperclass::class.java) == null
                    )
                ) {
                    throw IllegalArgumentException(
                        "Illegal draft interceptor type \"" +
                            interceptor.javaClass.name +
                            "\", it extends \"" +
                            DraftInterceptor::class.java.name +
                            "\" but its entity type \"" +
                            entityType +
                            "\" is not interface type decorated by \"@" +
                            Entity::class.java.name +
                            "\" or \"@" +
                            MappedSuperclass::class.java.name +
                            "\""
                    )
                }
                if (draftType !is Class<*> ||
                    !draftType.isInterface ||
                    !Draft::class.java.isAssignableFrom(draftType) ||
                    !entityType.isAssignableFrom(draftType)
                ) {
                    throw IllegalArgumentException(
                        "Illegal draft interceptor type \"" +
                            interceptor.javaClass.name +
                            "\", it extends \"" +
                            DraftInterceptor::class.java.name +
                            "\" but its draft type \"" +
                            (draftType as Class<*>).name +
                            "\" is not interface type which is draft interface of the entity type \"" +
                            entityType.name +
                            "\""
                    )
                }
                val immutableType = ImmutableType.get(draftType)
                interceptorMap
                    .computeIfAbsent(immutableType) { ArrayList() }
                    .add(interceptor)
            }
        }
        this.interceptorMap = interceptorMap
    }

    fun get(type: ImmutableType): DraftInterceptor<*, *>? = cache.get(type)

    @Suppress("UNCHECKED_CAST")
    private fun create(type: ImmutableType): DraftInterceptor<*, *>? {
        val interceptors = ArrayList<DraftInterceptor<*, *>>()
        val allTypes = type.allTypes
        for (t in allTypes) {
            val list = interceptorMap[t]
            if (list != null) {
                interceptors.addAll(list)
            }
        }
        if (interceptors.isEmpty()) {
            return null
        }
        val dependencies = LinkedHashSet<TypedProp<*, *>>()
        var ignoreIdOnly = false
        for (interceptor in interceptors) {
            ignoreIdOnly = ignoreIdOnly or interceptor.ignoreIdOnly()
            val typeProps = interceptor.dependencies()
            if (typeProps != null) {
                for (typedProp in typeProps) {
                    val prop: ImmutableProp = typedProp.unwrap()
                    if (!prop.isColumnDefinition) {
                        throw IllegalArgumentException(
                            "Illegal draft interceptor type \"" +
                                interceptor.javaClass.name +
                                "\", its \"dependencies\" contains the property \"" +
                                prop +
                                "\" which is not column definition"
                        )
                    }
                    if (!allTypes.contains(prop.declaringType)) {
                        throw IllegalArgumentException(
                            "Illegal draft interceptor type \"" +
                                interceptor.javaClass.name +
                                "\", its \"dependencies\" contains the property \"" +
                                prop +
                                "\" which is not belong to the type \"" +
                                type +
                                "\""
                        )
                    }
                    if (!prop.isId) {
                        dependencies.add(typedProp)
                    }
                }
            }
        }
        val mergedIgnoreIdOnly = ignoreIdOnly

        return object : DraftInterceptor<ImmutableSpi, Draft> {

            override fun beforeSave(draft: Draft, original: ImmutableSpi?) {
                for (interceptor in interceptors) {
                    (interceptor as DraftInterceptor<ImmutableSpi, Draft>).beforeSave(draft, original)
                }
            }

            override fun beforeSaveAll(items: Collection<DraftInterceptor.Item<ImmutableSpi, Draft>>) {
                for (interceptor in interceptors) {
                    (interceptor as DraftInterceptor<ImmutableSpi, Draft>).beforeSaveAll(items)
                }
            }

            override fun dependencies(): Collection<TypedProp<ImmutableSpi, *>>? =
                dependencies as Collection<TypedProp<ImmutableSpi, *>>

            override fun ignoreIdOnly(): Boolean = mergedIgnoreIdOnly

            override fun ignoreKeyOnly(group: KeyMatcher.Group): Boolean {
                for (interceptor in interceptors) {
                    if (interceptor.ignoreKeyOnly(group)) {
                        return true
                    }
                }
                return false
            }
        }
    }
}
