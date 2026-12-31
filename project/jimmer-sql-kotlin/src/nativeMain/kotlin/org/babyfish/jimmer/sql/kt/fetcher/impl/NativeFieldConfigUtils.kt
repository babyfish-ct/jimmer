package org.babyfish.jimmer.sql.kt.fetcher.impl

import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.compat.PlatformConsumer
import org.babyfish.jimmer.sql.fetcher.FieldConfig
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.FieldFilterArgs
import org.babyfish.jimmer.sql.fetcher.ListFieldConfig
import org.babyfish.jimmer.sql.fetcher.RecursionStrategy
import org.babyfish.jimmer.sql.fetcher.RecursiveFieldConfig
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.fetcher.ReferenceFieldConfig
import org.babyfish.jimmer.sql.kt.fetcher.KFieldDsl
import org.babyfish.jimmer.sql.kt.fetcher.KFieldFilter
import org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl
import org.babyfish.jimmer.sql.kt.fetcher.KListFieldDsl
import org.babyfish.jimmer.sql.kt.fetcher.KRecursiveListFieldDsl
import org.babyfish.jimmer.sql.kt.fetcher.KRecursiveReferenceFieldDsl
import org.babyfish.jimmer.sql.kt.fetcher.KReferenceFieldDsl

@Suppress("UNCHECKED_CAST")
object NativeFieldConfigUtils {

    fun <E : Any> simple(
        block: (KFieldDsl<E>.() -> Unit)?
    ): PlatformConsumer<FieldConfig<*, out Table<*>>>? =
        block?.let { cfg ->
            PlatformConsumer<FieldConfig<*, out Table<*>>> { args ->
                val dsl = NativeFieldDslImpl<E>(args as FieldConfig<E, Table<E>>)
                cfg.invoke(dsl)
            }
        }

    fun <E : Any> reference(
        block: (KReferenceFieldDsl<E>.() -> Unit)?
    ): PlatformConsumer<FieldConfig<*, out Table<*>>>? =
        block?.let { cfg ->
            PlatformConsumer<FieldConfig<*, out Table<*>>> { args ->
                val dsl = NativeFieldDslImpl<E>(args as FieldConfig<E, Table<E>>)
                cfg.invoke(dsl)
            }
        }

    fun <E : Any> reference(
        fetchType: ReferenceFetchType
    ): PlatformConsumer<FieldConfig<*, out Table<*>>>? =
        reference<E> {
            fetchType(fetchType)
        }

    fun <E : Any> list(
        block: (KListFieldDsl<E>.() -> Unit)?
    ): PlatformConsumer<FieldConfig<*, out Table<*>>>? =
        block?.let { cfg ->
            PlatformConsumer<FieldConfig<*, out Table<*>>> { args ->
                val dsl = NativeFieldDslImpl<E>(args as FieldConfig<E, Table<E>>)
                cfg.invoke(dsl)
            }
        }

    fun <E : Any> recursiveReference(
        block: (KRecursiveReferenceFieldDsl<E>.() -> Unit)?
    ): PlatformConsumer<FieldConfig<*, out Table<*>>>? =
        block?.let { cfg ->
            PlatformConsumer<FieldConfig<*, out Table<*>>> { args ->
                val dsl = NativeFieldDslImpl<E>(args as FieldConfig<E, Table<E>>)
                cfg.invoke(dsl)
            }
        }

    fun <E : Any> recursiveList(
        block: (KRecursiveListFieldDsl<E>.() -> Unit)?
    ): PlatformConsumer<FieldConfig<*, out Table<*>>>? =
        block?.let { cfg ->
            PlatformConsumer<FieldConfig<*, out Table<*>>> { args ->
                val dsl = NativeFieldDslImpl<E>(args as FieldConfig<E, Table<E>>)
                cfg.invoke(dsl)
            }
        }
}

@Suppress("UNCHECKED_CAST")
private class NativeFieldDslImpl<E : Any>(
    private val config: FieldConfig<E, Table<E>>
) : KRecursiveReferenceFieldDsl<E>, KRecursiveListFieldDsl<E> {

    override fun batch(size: Int) {
        config.batch(size)
    }

    override fun filter(filter: KFieldFilterDsl<E>.() -> Unit) {
        config.filter(throwWhenApplied(filter))
    }

    override fun filter(filter: KFieldFilter<E>) {
        config.filter(throwWhenApplied(filter))
    }

    override fun limit(limit: Int, offset: Int) {
        (config as ListFieldConfig<E, Table<E>>).limit(limit, offset)
    }

    override fun fetchType(fetchType: ReferenceFetchType) {
        (config as ReferenceFieldConfig<E, Table<E>>).fetchType(fetchType)
    }

    override fun depth(depth: Int) {
        (config as RecursiveFieldConfig<E, Table<E>>).depth(depth)
    }

    override fun recursive(block: RecursionStrategy.Args<E>.() -> Boolean) {
        (config as RecursiveFieldConfig<E, Table<E>>).recursive(
            RecursionStrategy { args -> block.invoke(args) }
        )
    }

    override fun recursive(strategy: RecursionStrategy<E>) {
        (config as RecursiveFieldConfig<E, Table<E>>).recursive(strategy)
    }

    private fun throwWhenApplied(
        block: KFieldFilterDsl<E>.() -> Unit
    ): FieldFilter<Table<E>> =
        NativeFieldFilterImpl(block)

    private fun throwWhenApplied(
        filter: KFieldFilter<E>
    ): FieldFilter<Table<E>> =
        NativeObjectFieldFilterImpl(filter)
}
