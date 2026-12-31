package org.babyfish.jimmer.sql.kt

import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.kt.ast.KExecutable
import org.babyfish.jimmer.sql.kt.ast.KSelectionExecutable
import org.babyfish.jimmer.sql.kt.ast.mutation.*
import org.babyfish.jimmer.sql.kt.ast.query.*
import org.babyfish.jimmer.sql.kt.ast.table.*
import org.babyfish.jimmer.sql.event.binlog.BinLog
import org.babyfish.jimmer.sql.exception.DatabaseValidationException
import org.babyfish.jimmer.sql.exception.EmptyResultException
import org.babyfish.jimmer.sql.exception.TooManyResultsException
import org.babyfish.jimmer.sql.runtime.EntityManager
import org.babyfish.jimmer.sql.kt.filter.KFilter
import org.babyfish.jimmer.sql.kt.filter.KFilterDsl
import org.babyfish.jimmer.sql.kt.filter.KFilters
import org.babyfish.jimmer.sql.kt.loader.KLoaders
import org.babyfish.jimmer.sql.transaction.Propagation
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.View
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.SqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

interface KSqlClient : KSaveOperations {

    fun <E : Any, R> createQuery(
        entityType: KClass<E>,
        block: KMutableRootQuery.ForEntity<E>.() -> KConfigurableRootQuery<KNonNullTable<E>, R>
    ): KConfigurableRootQuery<KNonNullTable<E>, R> =
        queries.forEntity(entityType, block)

    fun <B : KPropsLike, R> createQuery(
        symbol: KBaseTableSymbol<B>,
        block: KMutableRootQuery<B>.() -> KConfigurableRootQuery<B, R>
    ): KConfigurableRootQuery<B, R>

    fun <E : Any, B : KPropsLike> createBaseQuery(
        entityType: KClass<E>,
        block: KMutableBaseQuery<E>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B>

    fun <B : KPropsLike> createBaseQuery(
        block: KMutableStaticBaseQuery.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B>

    fun <S : Any, T : Any, B : KPropsLike> createBaseQueryForReference(
        prop: KProperty1<S, T?>,
        block: KMutableBaseQuery<Association<S, T>>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B>

    fun <S : Any, T : Any, B : KPropsLike> createBaseQueryForList(
        prop: KProperty1<S, List<T>>,
        block: KMutableBaseQuery<Association<S, T>>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B>

    fun <B : KPropsLike, R : KPropsLike> createBaseQuery(
        symbol: KBaseTableSymbol<B>,
        block: KMutableBaseTableQuery<B>.() -> KConfigurableBaseQuery<R>
    ): KConfigurableBaseQuery<R>

    fun <E : Any, B : KPropsLike> createBaseQuery(
        entityType: KClass<E>,
        recursiveRef: KRecursiveRef<B>,
        joinBlock: KPropsWeakJoinFun<KNonNullTable<E>, B>,
        block: KMutableRecursiveBaseQuery<E, B>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B>

    fun <E : Any, B : KPropsLike> createBaseQuery(
        entityType: KClass<E>,
        recursiveRef: KRecursiveRef<B>,
        weakJoinType: KClass<out KPropsWeakJoin<KNonNullTable<E>, B>>,
        block: KMutableRecursiveBaseQuery<E, B>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B>

    fun <E : Any> createUpdate(
        entityType: KClass<E>,
        block: KMutableUpdate<E>.() -> Unit
    ): KExecutable<Int>

    fun <E : Any, R> createUpdateReturning(
        entityType: KClass<E>,
        block: KMutableUpdateReturning<E>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R>

    fun <E : Any, B : KPropsLike> createInsert(
        entityType: KClass<E>,
        source: KBaseTableSymbol<B>,
        block: KMutableInsert<E, B>.() -> Unit
    ): KExecutable<Int>

    fun <E : Any, B : KPropsLike, R> createInsertReturning(
        entityType: KClass<E>,
        source: KBaseTableSymbol<B>,
        block: KMutableInsertReturning<E, B>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R>

    fun <S : Any, T : Any, B : KPropsLike> createInsertForReference(
        prop: KProperty1<S, T?>,
        source: KBaseTableSymbol<B>,
        block: KMutableInsert<Association<S, T>, B>.() -> Unit
    ): KExecutable<Int>

    fun <S : Any, T : Any, B : KPropsLike, R> createInsertReturningForReference(
        prop: KProperty1<S, T?>,
        source: KBaseTableSymbol<B>,
        block: KMutableInsertReturning<Association<S, T>, B>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R>

    fun <S : Any, T : Any, B : KPropsLike> createInsertForList(
        prop: KProperty1<S, List<T>>,
        source: KBaseTableSymbol<B>,
        block: KMutableInsert<Association<S, T>, B>.() -> Unit
    ): KExecutable<Int>

    fun <S : Any, T : Any, B : KPropsLike, R> createInsertReturningForList(
        prop: KProperty1<S, List<T>>,
        source: KBaseTableSymbol<B>,
        block: KMutableInsertReturning<Association<S, T>, B>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R>

    fun <E : Any, B : KPropsLike> createUpsert(
        entityType: KClass<E>,
        source: KBaseTableSymbol<B>,
        block: KMutableUpsert<E, B>.() -> Unit
    ): KExecutable<Int>

    fun <E : Any, B : KPropsLike, R> createUpsertReturning(
        entityType: KClass<E>,
        source: KBaseTableSymbol<B>,
        block: KMutableUpsertReturning<E, B>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R>

    fun <E : Any> createDelete(
        entityType: KClass<E>,
        block: KMutableDelete<E>.() -> Unit
    ): KExecutable<Int>

    fun <E : Any, R> executeQuery(
        entityType: KClass<E>,
        limit: Int? = null,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> KConfigurableRootQuery<KNonNullTable<E>, R>
    ): List<R> = queries
        .forEntity(entityType, block)
        .let { q -> limit?.let { q.limit(it) } ?: q }
        .execute(con)

    fun <E : Any> executeUpdate(
        entityType: KClass<E>,
        con: SqlConnection? = null,
        block: KMutableUpdate<E>.() -> Unit
    ): Int = createUpdate(entityType, block).execute(con)

    fun <E : Any, R> executeUpdateReturning(
        entityType: KClass<E>,
        con: SqlConnection? = null,
        block: KMutableUpdateReturning<E>.() -> KSelectionExecutable<R>
    ): List<R> = createUpdateReturning(entityType, block).execute(con)

    fun <E : Any, B : KPropsLike> executeInsert(
        entityType: KClass<E>,
        source: KBaseTableSymbol<B>,
        con: SqlConnection? = null,
        block: KMutableInsert<E, B>.() -> Unit
    ): Int = createInsert(entityType, source, block).execute(con)

    fun <E : Any, B : KPropsLike, R> executeInsertReturning(
        entityType: KClass<E>,
        source: KBaseTableSymbol<B>,
        con: SqlConnection? = null,
        block: KMutableInsertReturning<E, B>.() -> KSelectionExecutable<R>
    ): List<R> = createInsertReturning(entityType, source, block).execute(con)

    fun <E : Any, B : KPropsLike> executeUpsert(
        entityType: KClass<E>,
        source: KBaseTableSymbol<B>,
        con: SqlConnection? = null,
        block: KMutableUpsert<E, B>.() -> Unit
    ): Int = createUpsert(entityType, source, block).execute(con)

    fun <E : Any, B : KPropsLike, R> executeUpsertReturning(
        entityType: KClass<E>,
        source: KBaseTableSymbol<B>,
        con: SqlConnection? = null,
        block: KMutableUpsertReturning<E, B>.() -> KSelectionExecutable<R>
    ): List<R> = createUpsertReturning(entityType, source, block).execute(con)

    fun <E : Any> executeDelete(
        entityType: KClass<E>,
        con: SqlConnection? = null,
        block: KMutableDelete<E>.() -> Unit
    ): Int = createDelete(entityType, block).execute(con)

    val queries: KQueries

    val entities: KEntities

    val caches: KCaches

    val triggers: KTriggers

    fun getTriggers(transaction: Boolean): KTriggers

    val filters: KFilters

    val loaders: KLoaders

    val entityManager: EntityManager

    val binLog: BinLog

    fun getAssociations(prop: KProperty1<*, *>): KAssociations

    fun caches(block: KCacheDisableDsl.() -> Unit): KSqlClient

    fun filters(block: KFilterDsl.() -> Unit): KSqlClient

    fun disableSlaveConnectionManager(): KSqlClient

    fun executor(executor: Executor?): KSqlClient

    fun <R> transaction(
        propagation: Propagation = Propagation.REQUIRED,
        block: () -> R
    ): R

    fun validateDatabase(): DatabaseValidationException?

    val javaClient: SqlClientImplementor

    fun <T : Any> findById(type: KClass<T>, id: Any): T? =
        entities.findById(type, id)

    fun <T : Any> findByIds(type: KClass<T>, ids: Iterable<*>): List<T> =
        entities.findByIds(type, ids)

    fun <K, T : Any> findMapByIds(type: KClass<T>, ids: Iterable<K>): Map<K, T> =
        entities.findMapByIds(type, ids)

    fun <T : Any> findOneById(type: KClass<T>, id: Any): T =
        entities.findOneById(type, id)

    fun <T : Any> findAll(type: KClass<T>): List<T> =
        entities.findAll(type)

    fun <E : Any> findById(fetcher: Fetcher<E>, id: Any): E? =
        entities.findById(fetcher, id)

    fun <E : Any> findOneById(fetcher: Fetcher<E>, id: Any): E =
        entities.findOneById(fetcher, id)

    fun <E : Any> findByIds(fetcher: Fetcher<E>, ids: Iterable<*>): List<E> =
        entities.findByIds(fetcher, ids)

    fun <ID, E : Any> findMapByIds(fetcher: Fetcher<E>, ids: Iterable<ID>): Map<ID, E> =
        entities.findMapByIds(fetcher, ids)

    fun <E : Any> findAll(
        fetcher: Fetcher<E>,
        limit: Int? = null,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> Unit = {}
    ): List<E> {
        @Suppress("UNCHECKED_CAST")
        val entityType = fetcher.immutableType.kotlinClass as KClass<E>
        return executeQuery(entityType, limit, con) {
            block()
            select(table.fetch(fetcher))
        }
    }

    fun <E : Any> findOne(
        fetcher: Fetcher<E>,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> Unit
    ): E = findAll(fetcher, 2, con, block).let {
        when (it.size) {
            0 -> throw EmptyResultException()
            1 -> it[0]
            else -> throw TooManyResultsException()
        }
    }

    fun <E : Any> findOneOrNull(
        fetcher: Fetcher<E>,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> Unit
    ): E? = findAll(fetcher, 2, con, block).let {
        when (it.size) {
            0 -> null
            1 -> it[0]
            else -> throw TooManyResultsException()
        }
    }

    fun <E : Any, V : View<E>> findAll(
        metadata: DtoMetadata<E, V>,
        limit: Int? = null,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> Unit = {}
    ): List<V> =
        findAll(metadata.fetcher, limit, con, block).map { metadata.converter.apply(it) }

    fun <E : Any, V : View<E>> findAll(
        viewType: KClass<V>,
        limit: Int? = null,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> Unit = {}
    ): List<V> {
        val metadata: DtoMetadata<E, V> = DtoMetadata.of(viewType)
        return findAll(metadata, limit, con, block)
    }

    fun <E : Any, V : View<E>> findOne(
        metadata: DtoMetadata<E, V>,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> Unit
    ): V = findOne(metadata.fetcher, con, block).let { metadata.converter.apply(it) }

    fun <E : Any, V : View<E>> findOne(
        viewType: KClass<V>,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> Unit
    ): V {
        val metadata: DtoMetadata<E, V> = DtoMetadata.of(viewType)
        return findOne(metadata, con, block)
    }

    fun <E : Any, V : View<E>> findOneOrNull(
        metadata: DtoMetadata<E, V>,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> Unit
    ): V? = findOneOrNull(metadata.fetcher, con, block)?.let { metadata.converter.apply(it) }

    fun <E : Any, V : View<E>> findOneOrNull(
        viewType: KClass<V>,
        con: SqlConnection? = null,
        block: KMutableRootQuery.ForEntity<E>.() -> Unit
    ): V? {
        val metadata: DtoMetadata<E, V> = DtoMetadata.of(viewType)
        return findOneOrNull(metadata, con, block)
    }

    fun <E : Any> deleteById(
        type: KClass<E>,
        id: Any,
        mode: DeleteMode = DeleteMode.AUTO
    ): KDeleteResult = entities.delete(type, id) { setMode(mode) }

    fun <E : Any> deleteById(
        type: KClass<E>,
        id: Any,
        block: KDeleteCommandDsl.() -> Unit
    ): KDeleteResult = entities.delete(type, id, block = block)

    fun <E : Any> deleteByIds(
        type: KClass<E>,
        ids: Iterable<*>,
        mode: DeleteMode = DeleteMode.AUTO
    ): KDeleteResult = entities.deleteAll(type, ids) { setMode(mode) }

    fun <E : Any> deleteByIds(
        type: KClass<E>,
        ids: Iterable<*>,
        block: KDeleteCommandDsl.() -> Unit
    ): KDeleteResult = entities.deleteAll(type, ids, block = block)
}
