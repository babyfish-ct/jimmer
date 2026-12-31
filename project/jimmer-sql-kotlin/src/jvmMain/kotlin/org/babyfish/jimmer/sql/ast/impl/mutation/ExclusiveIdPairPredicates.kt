package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.ComparisonPredicates
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.collection.TypedList
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.LinkedHashSet

object ExclusiveIdPairPredicates {

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun addPredicates(
        builder: BatchSqlBuilder,
        sourceGetters: List<ValueGetter>,
        targetGetters: List<ValueGetter>
    ) {
        for (sourceGetter in sourceGetters) {
            builder.separator()
                .sql(sourceGetter)
                .sql(" = ")
                .variable { row ->
                    val idTuple = row as Tuple2<Any?, Collection<Any?>>
                    sourceGetter.get(idTuple._1)
                }
        }
        val targetGetter = targetGetters[0]
        builder.separator()
            .sql("not ")
            .enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
            .sql(targetGetter)
            .sql(" = any(")
            .variable { row ->
                val idTuple = row as Tuple2<Any?, Collection<Any?>>
                val values = LinkedHashSet<Any?>()
                for (value in idTuple._2) {
                    values.add(targetGetter.get(value))
                }
                TypedList(targetGetter.metadata().sqlTypeName!!, values.toTypedArray())
            }
            .sql(")")
            .leave()
    }

    @JvmStatic
    fun addPredicates(
        builder: SqlBuilder,
        sourceGetters: List<ValueGetter>,
        targetGetters: List<ValueGetter>,
        sourceId: Any?,
        targetIds: Collection<*>
    ) {
        builder.separator()
        ComparisonPredicates.renderCmp(
            "=",
            sourceGetters,
            sourceId,
            builder
        )
        if (!targetIds.isEmpty()) {
            builder.separator()
            ComparisonPredicates.renderIn(
                true,
                targetGetters,
                targetIds,
                builder
            )
        }
    }

    @JvmStatic
    fun addPredicates(
        builder: SqlBuilder,
        sourceGetters: List<ValueGetter>,
        targetGetters: List<ValueGetter>,
        idPairs: IdPairs
    ) {
        builder.separator()
        ComparisonPredicates.renderIn(
            false,
            sourceGetters,
            Tuple2.projection1(idPairs.entries()),
            builder
        )
        if (!idPairs.tuples().isEmpty()) {
            builder.separator()
            ComparisonPredicates.renderIn(
                true,
                ValueGetter.tupleGetters(
                    sourceGetters,
                    targetGetters
                ),
                idPairs.tuples(),
                builder
            )
        }
    }
}
