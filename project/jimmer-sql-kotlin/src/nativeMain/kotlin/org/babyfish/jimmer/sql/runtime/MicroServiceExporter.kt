package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.NativeSqlClientImpl
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.InPredicate
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.kt.KEntities
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode
import org.babyfish.jimmer.sql.kt.ast.query.KConfigurableRootQuery
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTable
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTableEx
import org.babyfish.jimmer.sql.kt.impl.NativeKSqlClientImpl
import kotlin.reflect.KClass

open class MicroServiceExporter(
    sqlClient: SqlClientImplementor
) {
    private val client: NativeKSqlClientImpl =
        (sqlClient as? NativeSqlClientImpl)?.attachedKSqlClient as? NativeKSqlClientImpl
            ?: throw IllegalArgumentException("The Native SqlClient is not attached to a KSqlClient")

    @Suppress("UNCHECKED_CAST")
    fun findByIds(
        ids: Collection<*>,
        fetcher: Fetcher<*>
    ): List<ImmutableSpi> {
        if (ids.isEmpty()) return emptyList()
        val typedFetcher = fetcher as Fetcher<Any>
        return client.entities.findByIds(typedFetcher, ids).map { it as ImmutableSpi }
    }

    @Suppress("UNCHECKED_CAST")
    fun findByAssociatedIds(
        prop: ImmutableProp,
        targetIds: Collection<*>,
        fetcher: Fetcher<*>
    ): List<Tuple2<Any?, ImmutableSpi>> {
        if (targetIds.isEmpty()) return emptyList()
        val rootType = fetcher.immutableType
        val rootClass = rootType.kotlinClass as KClass<Any>
        val targetIdProp = prop.targetType.idProp
        val targetIdList = targetIds.map { it as Any }
        @Suppress("UNCHECKED_CAST")
        val query: KConfigurableRootQuery<KNonNullTable<Any>, Tuple2<Any?, Any>> =
            client.createQuery(rootClass) {
                val joined: KNonNullTableEx<Any> = table.asTableEx().join(prop.name)
                val targetIdExpr = joined.get<Any>(targetIdProp.name)
                @Suppress("UNCHECKED_CAST")
                val idNode = targetIdExpr.nativeNode as ExpressionNode<Any>
                val idSelection = NativeNonNullKExpression<Any>(idNode)
                where(
                    NativeNonNullKExpression<Boolean>(
                        InPredicate(
                            idNode,
                            targetIdList.map { ConstantExpression<Any>(it) }
                        )
                    )
                )
                select(
                    idSelection,
                    table.fetch(fetcher as Fetcher<Any>)
                )
            }
        return query.execute(null).map { tuple ->
            Tuple2(
                tuple._1,
                tuple._2 as ImmutableSpi
            )
        }
    }
}
