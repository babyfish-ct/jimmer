package org.babyfish.jimmer.sql

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.impl.util.TypeCache
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.KeyMatcher

class DraftPreProcessorManager(
    processors: Collection<@JvmSuppressWildcards DraftPreProcessor<*>?>
) {

    private val processorMap: Map<ImmutableType, List<DraftPreProcessor<*>>>

    private val cache: TypeCache<DraftPreProcessor<*>?> =
        TypeCache(this::create, true)

    init {
        val processorMap = HashMap<ImmutableType, MutableList<DraftPreProcessor<*>>>()
        for (processor in processors) {
            if (processor != null) {
                val argTypes = Generics
                    .getTypeArguments(
                        processor.javaClass,
                        DraftPreProcessor::class.java
                    )
                if (argTypes.size == 0) {
                    throw IllegalArgumentException(
                        "Illegal draft processor type \"" +
                            processor.javaClass.name +
                            "\", it extends \"" +
                            DraftPreProcessor::class.java.name +
                            "\" but the generic type arguments are not specified"
                    )
                }
                val draftType = argTypes[0]
                if (draftType !is Class<*> ||
                    !draftType.isInterface ||
                    !Draft::class.java.isAssignableFrom(draftType)
                ) {
                    throw IllegalArgumentException(
                        "Illegal draft processor type \"" +
                            processor.javaClass.name +
                            "\", it extends \"" +
                            DraftPreProcessor::class.java.name +
                            "\" but its draft type \"" +
                            draftType +
                            "\" is not non-generic interface type extends " +
                            "\"" +
                            Draft::class.java.name +
                            "\""
                    )
                }
                val immutableType = ImmutableType.get(draftType)
                val entityType = immutableType.javaClass
                if (!entityType.isInterface || (
                        entityType.getAnnotation(Entity::class.java) == null &&
                            entityType.getAnnotation(MappedSuperclass::class.java) == null
                    )
                ) {
                    throw IllegalArgumentException(
                        "Illegal draft processor type \"" +
                            processor.javaClass.name +
                            "\", it extends \"" +
                            DraftPreProcessor::class.java.name +
                            "\" but the processed entity type \"" +
                            entityType +
                            "\" is not interface type decorated by \"@" +
                            Entity::class.java.name +
                            "\" or \"@" +
                            MappedSuperclass::class.java.name +
                            "\""
                    )
                }
                processorMap
                    .computeIfAbsent(immutableType) { ArrayList() }
                    .add(processor)
            }
        }
        this.processorMap = processorMap
    }

    fun get(type: ImmutableType): DraftPreProcessor<*>? = cache.get(type)

    @Suppress("UNCHECKED_CAST")
    private fun create(type: ImmutableType): DraftPreProcessor<*>? {
        val processors = ArrayList<DraftPreProcessor<*>>()
        val allTypes = type.allTypes
        for (t in allTypes) {
            val list = processorMap[t]
            if (list != null) {
                processors.addAll(list)
            }
        }
        if (processors.isEmpty()) {
            return null
        }
        var ignoreIdOnly = false
        for (processor in processors) {
            ignoreIdOnly = ignoreIdOnly or processor.ignoreIdOnly()
        }
        val mergedIgnoreIdOnly = ignoreIdOnly

        return object : DraftPreProcessor<Draft> {
            override fun beforeSave(draft: Draft) {
                for (processor in processors) {
                    (processor as DraftPreProcessor<Draft>).beforeSave(draft)
                }
            }

            override fun ignoreIdOnly(): Boolean = mergedIgnoreIdOnly

            override fun ignoreKeyOnly(group: KeyMatcher.Group): Boolean {
                for (processor in processors) {
                    if (processor.ignoreKeyOnly(group)) {
                        return true
                    }
                }
                return false
            }
        }
    }
}
