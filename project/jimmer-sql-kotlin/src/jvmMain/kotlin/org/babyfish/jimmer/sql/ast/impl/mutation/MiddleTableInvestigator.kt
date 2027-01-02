package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.MutationPath
import java.sql.Connection
import java.sql.SQLException
import java.util.Collections
import java.util.LinkedHashSet

class MiddleTableInvestigator(
    private val ex: SQLException,
    private val rowCounts: IntArray,
    private val sqlClient: JSqlClientImplementor,
    private val con: Connection,
    private val path: MutationPath,
    private val idTuples: Collection<Tuple2<Any?, Any?>>
) {

    private val targetType: ImmutableType = path.prop!!.targetType

    @Suppress("UNCHECKED_CAST")
    private val targetIdFetcher: Fetcher<ImmutableSpi> =
        FetcherImpl(targetType.javaClass as Class<ImmutableSpi>)

    fun investigate(): Exception {
        val dialect = sqlClient.dialect
        if (dialect.isBatchDumb() || dialect.isBatchUpdateExceptionUnreliable()) {
            val translated = translateAll()
            if (translated != null) {
                return translated
            }
        } else {
            val rowCounts = this.rowCounts
            var index = 0
            for (idTuple in idTuples) {
                if (index >= rowCounts.size || rowCounts[index++] < 0) {
                    val translated = translateOne(idTuple)
                    if (translated != null) {
                        return translated
                    }
                }
            }
        }
        return ex
    }

    private fun translateOne(idTuple: Tuple2<Any?, Any?>): Exception? {
        val targets = Rows.findRows(
            sqlClient,
            con,
            targetType,
            QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,
            targetIdFetcher
        ) { q, t ->
            q.where(t.getId<Any?>().eq(idTuple._2))
        }
        if (targets.isEmpty()) {
            return MutationContext.createIllegalTargetId(path, Collections.singleton(idTuple._2))
        }
        return null
    }

    private fun translateAll(): Exception? {
        val targetIds = Tuple2.projection2(idTuples)
        val existingTargets = Rows.findRows(
            sqlClient,
            con,
            targetType,
            QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,
            targetIdFetcher
        ) { q, t ->
            q.where(t.getId<Any?>().`in`(targetIds))
        }
        val existingTargetIds = LinkedHashSet<Any?>(
            (existingTargets.size * 4 + 2) / 3
        )
        val targetIdPropId: PropId = targetType.idProp.id
        for (target in existingTargets) {
            existingTargetIds.add(target.__get(targetIdPropId))
        }
        for (targetId in targetIds) {
            if (!existingTargetIds.contains(targetId)) {
                return MutationContext.createIllegalTargetId(path, Collections.singleton(targetId))
            }
        }
        return null
    }
}
