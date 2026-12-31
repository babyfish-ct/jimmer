package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.runtime.SqlBuilder

object SaveReturningSql {

    @JvmStatic
    fun appendSourceTuples(
        returning: SaveReturning,
        builder: SqlBuilder,
        entities: EntityCollection<DraftSpi>
    ) {
        appendSourceTuples(returning, builder, entities, null)
    }

    @JvmStatic
    fun appendSourceTuples(
        returning: SaveReturning,
        builder: SqlBuilder,
        entities: EntityCollection<DraftSpi>,
        castTypes: Array<out String?>?
    ) {
        var addComma = false
        for (draft in entities) {
            if (addComma) {
                builder.sql(", ")
            } else {
                addComma = true
            }
            builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            appendSourceValues(returning, builder, draft, castTypes)
            builder.leave()
        }
    }

    @JvmStatic
    fun appendSourceValues(
        returning: SaveReturning,
        builder: SqlBuilder,
        draft: DraftSpi
    ) {
        appendSourceValues(returning, builder, draft, null)
    }

    private fun appendSourceValues(
        returning: SaveReturning,
        builder: SqlBuilder,
        draft: DraftSpi,
        castTypes: Array<out String?>?
    ) {
        var index = 0
        for (sourceValue in returning.sourceValues) {
            builder.separator()
            val castType = castTypes?.get(index)
            if (castType != null) {
                builder.sql("cast(")
                sourceValue.appendValue(builder, draft)
                builder.sql(" as ").sql(castType).sql(")")
            } else {
                sourceValue.appendValue(builder, draft)
            }
            index++
        }
    }

    @JvmStatic
    fun sourceCastTypes(returning: SaveReturning, dialect: Dialect): Array<String?>? {
        var castTypes: Array<String?>? = null
        var index = 0
        for (sourceValue in returning.sourceValues) {
            if (sourceValue.mode != SaveReturningValueMode.SEQUENCE) {
                val castType = dialect.getUpdateByValuesSourceCastType(sourceValue.getter)
                if (castType != null) {
                    val types = castTypes ?: arrayOfNulls<String>(returning.sourceValues.size)
                    castTypes = types
                    types[index] = castType
                }
            }
            index++
        }
        return castTypes
    }

    @JvmStatic
    fun appendSourceColumns(returning: SaveReturning, builder: SqlBuilder) {
        for (sourceValue in returning.sourceValues) {
            builder.separator().sql(sourceValue.getter)
        }
    }

    @JvmStatic
    fun appendReturning(returning: SaveReturning, builder: SqlBuilder, prefix: String) {
        var addComma = false
        for (getter in returning.returningGetters) {
            if (addComma) {
                builder.sql(", ")
            } else {
                addComma = true
            }
            builder.sql(prefix).sql(getter)
        }
    }
}
