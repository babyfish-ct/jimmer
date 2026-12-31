package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.meta.impl.SequenceIdGenerator
import org.babyfish.jimmer.sql.runtime.SqlBuilder

class SaveReturningColumnValue(
    @JvmField val getter: PropertyGetter,
    @JvmField val mode: SaveReturningValueMode,
    @JvmField val sequenceIdGenerator: SequenceIdGenerator?
) {

    fun appendValue(builder: SqlBuilder, draft: DraftSpi) {
        when (mode) {
            SaveReturningValueMode.VALUE -> {
                val value = getter.get(draft)
                if (value != null) {
                    builder.variable(value)
                } else {
                    builder.nullVariable(getter.prop())
                }
            }
            SaveReturningValueMode.DEFAULT -> {
                val defaultValue = getter.metadata().defaultValue
                if (defaultValue != null) {
                    builder.variable(defaultValue)
                } else {
                    builder.nullVariable(getter.prop())
                }
            }
            SaveReturningValueMode.NULL -> builder.sql("null")
            SaveReturningValueMode.SEQUENCE -> builder.sql("(")
                .sql(
                    builder.sqlClient()
                        .dialect
                        .getSelectIdFromSequenceSql(sequenceIdGenerator!!.sequenceName)
                )
                .sql(")")
            else -> throw AssertionError("Internal bug: Unexpected source value mode: $mode")
        }
    }

    companion object {

        @JvmStatic
        fun addIfAbsent(
            sourceValues: MutableList<SaveReturningColumnValue>,
            getter: PropertyGetter,
            mode: SaveReturningValueMode
        ) {
            if (contains(sourceValues, getter)) {
                return
            }
            sourceValues.add(SaveReturningColumnValue(getter, mode, null))
        }

        @JvmStatic
        fun contains(
            sourceValues: List<SaveReturningColumnValue>,
            getter: PropertyGetter
        ): Boolean {
            for (sourceValue in sourceValues) {
                if (sourceValue.getter.prop().toOriginal() === getter.prop().toOriginal()) {
                    return true
                }
            }
            return false
        }
    }
}
