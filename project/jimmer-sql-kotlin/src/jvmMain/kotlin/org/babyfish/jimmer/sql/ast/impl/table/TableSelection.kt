package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import java.util.function.Function

/**
 * Selection based on real table implementation except table wrapper
 */
interface TableSelection : TableTypeProvider {

    val isRemote: Boolean

    fun renderSelection(
        prop: ImmutableProp,
        rawId: Boolean,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?
    ) {
        renderSelection(prop, rawId, builder, optionalDefinition, true, null)
    }

    fun renderSelection(
        prop: ImmutableProp,
        rawId: Boolean,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?,
        withPrefix: Boolean
    ) {
        renderSelection(prop, rawId, builder, optionalDefinition, withPrefix, null, true)
    }

    fun renderSelection(
        prop: ImmutableProp,
        rawId: Boolean,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?,
        idViewAllowed: Boolean
    )

    fun renderSelection(
        prop: ImmutableProp,
        rawId: Boolean,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?
    ) {
        renderSelection(prop, rawId, builder, optionalDefinition, withPrefix, asBlock, true)
    }
}
