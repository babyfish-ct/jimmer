package org.babyfish.jimmer.sql.kt

import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.kt.ast.KExecutable
import org.babyfish.jimmer.sql.kt.ast.KSelectionExecutable
import org.babyfish.jimmer.sql.kt.ast.expression.constant
import org.babyfish.jimmer.sql.kt.ast.mutation.*
import org.babyfish.jimmer.sql.kt.ast.query.*
import org.babyfish.jimmer.sql.kt.ast.table.*
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.reflect.KClass

inline fun <reified E : Any, R> KSqlClient.createQuery(
    noinline block: KMutableRootQuery.ForEntity<E>.() -> KConfigurableRootQuery<KNonNullTable<E>, R>
): KConfigurableRootQuery<KNonNullTable<E>, R> =
    createQuery(E::class, block)

inline fun <reified E : Any, R> KSqlClient.executeQuery(
    limit: Int? = null,
    con: SqlConnection? = null,
    noinline block: KMutableRootQuery.ForEntity<E>.() -> KConfigurableRootQuery<KNonNullTable<E>, R>
): List<R> = executeQuery(E::class, limit, con, block)

inline fun <reified E : Any, B : KPropsLike> KSqlClient.createBaseQuery(
    noinline block: KMutableBaseQuery<E>.() -> KConfigurableBaseQuery<B>
): KConfigurableBaseQuery<B> = createBaseQuery(E::class, block)

inline fun <reified E : Any> KSqlClient.createUpdate(
    noinline block: KMutableUpdate<E>.() -> Unit
): KExecutable<Int> = createUpdate(E::class, block)

inline fun <reified E : Any> KSqlClient.executeUpdate(
    con: SqlConnection? = null,
    noinline block: KMutableUpdate<E>.() -> Unit
): Int = executeUpdate(E::class, con, block)

inline fun <reified E : Any, B : KPropsLike> KSqlClient.createInsert(
    source: KBaseTableSymbol<B>,
    noinline block: KMutableInsert<E, B>.() -> Unit
): KExecutable<Int> = createInsert(E::class, source, block)

inline fun <reified E : Any, B : KPropsLike> KSqlClient.executeInsert(
    source: KBaseTableSymbol<B>,
    con: SqlConnection? = null,
    noinline block: KMutableInsert<E, B>.() -> Unit
): Int = executeInsert(E::class, source, con, block)

inline fun <reified E : Any, B : KPropsLike, R> KSqlClient.createInsertReturning(
    source: KBaseTableSymbol<B>,
    noinline block: KMutableInsertReturning<E, B>.() -> KSelectionExecutable<R>
): KSelectionExecutable<R> = createInsertReturning(E::class, source, block)

inline fun <reified E : Any, B : KPropsLike, R> KSqlClient.executeInsertReturning(
    source: KBaseTableSymbol<B>,
    con: SqlConnection? = null,
    noinline block: KMutableInsertReturning<E, B>.() -> KSelectionExecutable<R>
): List<R> = executeInsertReturning(E::class, source, con, block)

inline fun <reified E : Any, B : KPropsLike> KSqlClient.createUpsert(
    source: KBaseTableSymbol<B>,
    noinline block: KMutableUpsert<E, B>.() -> Unit
): KExecutable<Int> = createUpsert(E::class, source, block)

inline fun <reified E : Any, B : KPropsLike> KSqlClient.executeUpsert(
    source: KBaseTableSymbol<B>,
    con: SqlConnection? = null,
    noinline block: KMutableUpsert<E, B>.() -> Unit
): Int = executeUpsert(E::class, source, con, block)

inline fun <reified E : Any, B : KPropsLike, R> KSqlClient.createUpsertReturning(
    source: KBaseTableSymbol<B>,
    noinline block: KMutableUpsertReturning<E, B>.() -> KSelectionExecutable<R>
): KSelectionExecutable<R> = createUpsertReturning(E::class, source, block)

inline fun <reified E : Any, B : KPropsLike, R> KSqlClient.executeUpsertReturning(
    source: KBaseTableSymbol<B>,
    con: SqlConnection? = null,
    noinline block: KMutableUpsertReturning<E, B>.() -> KSelectionExecutable<R>
): List<R> = executeUpsertReturning(E::class, source, con, block)

inline fun <reified E : Any, R> KSqlClient.executeUpdateReturning(
    con: SqlConnection? = null,
    noinline block: KMutableUpdateReturning<E>.() -> KSelectionExecutable<R>
): List<R> = executeUpdateReturning(E::class, con, block)

inline fun <reified E : Any, R> KSqlClient.createUpdateReturning(
    noinline block: KMutableUpdateReturning<E>.() -> KSelectionExecutable<R>
): KSelectionExecutable<R> = createUpdateReturning(E::class, block)

inline fun <reified E : Any> KSqlClient.createDelete(
    noinline block: KMutableDelete<E>.() -> Unit
): KExecutable<Int> = createDelete(E::class, block)

inline fun <reified E : Any> KSqlClient.executeDelete(
    con: SqlConnection? = null,
    noinline block: KMutableDelete<E>.() -> Unit
): Int = executeDelete(E::class, con, block)

fun <E : Any> KSqlClient.exists(
    type: KClass<E>,
    block: KMutableRootQuery.ForEntity<E>.() -> Unit = {}
): Boolean = queries.forEntity(type) {
    block()
    select(constant(1))
}.limit(1).execute().isNotEmpty()

inline fun <reified E : Any> KSqlClient.exists(
    noinline block: KMutableRootQuery.ForEntity<E>.() -> Unit = {}
): Boolean = exists(E::class, block)

inline fun <reified E : Any> KSqlClient.findById(id: Any): E? =
    findById(E::class, id)

inline fun <reified E : Any> KSqlClient.findOneById(id: Any): E =
    findOneById(E::class, id)

inline fun <reified E : Any> KSqlClient.findAll(): List<E> =
    findAll(E::class)

inline fun <reified E : Any> KSqlClient.findByIds(ids: Iterable<*>): List<E> =
    entities.findByIds(E::class, ids)

inline fun <reified E : Any, ID> KSqlClient.findMapByIds(ids: Iterable<ID>): Map<ID, E> =
    entities.findMapByIds(E::class, ids)

inline fun <reified E : Any> KSqlClient.deleteById(
    id: Any,
    mode: DeleteMode = DeleteMode.AUTO
): KDeleteResult = deleteById(E::class, id, mode)

inline fun <reified E : Any> KSqlClient.deleteById(
    id: Any,
    noinline block: KDeleteCommandDsl.() -> Unit
): KDeleteResult = deleteById(E::class, id, block)

inline fun <reified E : Any> KSqlClient.deleteByIds(
    ids: Iterable<*>,
    mode: DeleteMode = DeleteMode.AUTO
): KDeleteResult = deleteByIds(E::class, ids, mode)

inline fun <reified E : Any> KSqlClient.deleteByIds(
    ids: Iterable<*>,
    noinline block: KDeleteCommandDsl.() -> Unit
): KDeleteResult = deleteByIds(E::class, ids, block)
