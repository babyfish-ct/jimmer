package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.query.KConfigurableSubQuery
import org.babyfish.jimmer.sql.kt.ast.query.KMutableSubQuery
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTableEx
import org.babyfish.jimmer.sql.kt.ast.table.KPropsLike
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

internal class NativeSubQueries<P : KPropsLike>(
    private val runtime: NativeRuntime? = null,
    private val parentTable: P? = null
) : KSubQueries<P> {

    private fun <E : Any> createRoot(entityType: KClass<E>): NativeMutableSubQueryImpl<P, E> {
        val parentCore = when (parentTable) {
            is NativeNonNullTable<*> -> parentTable.core
            is NativeNullableTable<*> -> parentTable.core
            else -> null
        }
        val parentScope = parentCore?.scope
        val rt = runtime ?: parentScope?.runtime
            ?: throw IllegalStateException("Sub-query runtime is not available")
        val alias = parentScope?.nextAlias() ?: "tb_1_"
        val root = NativeTableCore(null, ImmutableType.get(entityType), alias, false, true)
        val scope = NativeQueryScope(rt, root)
        root.scope = scope
        scope.aliasCounter = alias.removePrefix("tb_").removeSuffix("_").toIntOrNull() ?: 1
        return NativeMutableSubQueryImpl<P, E>(rt, parentTable as P, ImmutableType.get(entityType), root)
    }

    override fun <E : Any, R, SQ : KConfigurableSubQuery<R>> forEntity(
        entityType: KClass<E>,
        block: KMutableSubQuery<P, KNonNullTableEx<E>>.() -> SQ
    ): SQ = createRoot(entityType).block()

    override fun <S : Any, T : Any, R, SQ : KConfigurableSubQuery<R>> forReference(
        prop: KProperty1<S, T?>,
        block: KMutableSubQuery<P, KNonNullTableEx<Association<S, T>>>.() -> SQ
    ): SQ = forAssociation(org.babyfish.jimmer.meta.immutablePropOfKProperty(prop), block)

    override fun <S : Any, T : Any, R, SQ : KConfigurableSubQuery<R>> forList(
        prop: KProperty1<S, List<T>>,
        block: KMutableSubQuery<P, KNonNullTableEx<Association<S, T>>>.() -> SQ
    ): SQ = forAssociation(org.babyfish.jimmer.meta.immutablePropOfKProperty(prop), block)

    private fun <S : Any, T : Any, R, SQ : KConfigurableSubQuery<R>> forAssociation(
        immutableProp: org.babyfish.jimmer.meta.ImmutableProp,
        block: KMutableSubQuery<P, KNonNullTableEx<Association<S, T>>>.() -> SQ
    ): SQ {
        val metadata = NativeAssociationMetadata.of(immutableProp)
        val associationType = NativeAssociationType(metadata)
        val parentCore = when (parentTable) {
            is NativeNonNullTable<*> -> parentTable.core
            is NativeNullableTable<*> -> parentTable.core
            else -> null
        }
        val parentScope = parentCore?.scope
        val rt = runtime ?: parentScope?.runtime ?: throw IllegalStateException("Sub-query runtime is not available")
        val alias = parentScope?.nextAlias() ?: "tb_1_"
        val root = NativeTableCore(null, associationType, alias, false, true)
        val scope = NativeQueryScope(rt, root)
        root.scope = scope
        scope.aliasCounter = alias.removePrefix("tb_").removeSuffix("_").toIntOrNull() ?: 1
        val builder = NativeMutableSubQueryImpl<P, Association<S, T>>(
            rt, parentTable as P, associationType, root
        )
        return builder.block()
    }
}

internal class NativeWildSubQueries<P : KPropsLike>(
    private val runtime: NativeRuntime? = null,
    private val parentTable: P? = null
) : KWildSubQueries<P> {
    private val delegate = NativeSubQueries<P>(runtime, parentTable)

    override fun <E : Any> forEntity(
        entityType: KClass<E>,
        block: KMutableSubQuery<P, KNonNullTableEx<E>>.() -> Unit
    ): KMutableSubQuery<P, KNonNullTableEx<E>> {
        val parentCore = when (parentTable) {
            is NativeNonNullTable<*> -> parentTable.core
            is NativeNullableTable<*> -> parentTable.core
            else -> null
        }
        val parentScope = parentCore?.scope
        val rt = runtime ?: parentScope?.runtime ?: throw IllegalStateException("Sub-query runtime is not available")
        val alias = parentScope?.nextAlias() ?: "tb_1_"
        val root = NativeTableCore(null, ImmutableType.get(entityType), alias, false, true)
        val scope = NativeQueryScope(rt, root)
        root.scope = scope
        scope.aliasCounter = alias.removePrefix("tb_").removeSuffix("_").toIntOrNull() ?: 1
        val builder = NativeMutableSubQueryImpl<P, E>(rt, parentTable as P, ImmutableType.get(entityType), root)
        builder.block()
        return builder
    }

    override fun <S : Any, T : Any> forReference(
        prop: KProperty1<S, T?>,
        block: KMutableSubQuery<P, KNonNullTableEx<Association<S, T>>>.() -> Unit
    ): KMutableSubQuery<P, KNonNullTableEx<Association<S, T>>> = forAssociation(
        org.babyfish.jimmer.meta.immutablePropOfKProperty(prop), block
    )

    override fun <S : Any, T : Any> forList(
        prop: KProperty1<S, List<T>>,
        block: KMutableSubQuery<P, KNonNullTableEx<Association<S, T>>>.() -> Unit
    ): KMutableSubQuery<P, KNonNullTableEx<Association<S, T>>> = forAssociation(
        org.babyfish.jimmer.meta.immutablePropOfKProperty(prop), block
    )

    private fun <S : Any, T : Any> forAssociation(
        immutableProp: org.babyfish.jimmer.meta.ImmutableProp,
        block: KMutableSubQuery<P, KNonNullTableEx<Association<S, T>>>.() -> Unit
    ): KMutableSubQuery<P, KNonNullTableEx<Association<S, T>>> {
        val metadata = NativeAssociationMetadata.of(immutableProp)
        val associationType = NativeAssociationType(metadata)
        val parentCore = when (parentTable) {
            is NativeNonNullTable<*> -> parentTable.core
            is NativeNullableTable<*> -> parentTable.core
            else -> null
        }
        val parentScope = parentCore?.scope
        val rt = runtime ?: parentScope?.runtime ?: throw IllegalStateException("Sub-query runtime is not available")
        val alias = parentScope?.nextAlias() ?: "tb_1_"
        val root = NativeTableCore(null, associationType, alias, false, true)
        val scope = NativeQueryScope(rt, root)
        root.scope = scope
        scope.aliasCounter = alias.removePrefix("tb_").removeSuffix("_").toIntOrNull() ?: 1
        val builder = NativeMutableSubQueryImpl<P, Association<S, T>>(
            rt, parentTable as P, associationType, root
        )
        builder.block()
        return builder
    }
}
