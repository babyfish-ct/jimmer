package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.Dto
import org.babyfish.jimmer.EmbeddableDto
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.FetcherSelectionImpl
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.time.LocalDate
import java.time.temporal.Temporal
import java.util.Date

open class PropExpressionImpl<T> private constructor(
    override val table: Table<*>,
    override val prop: ImmutableProp,
    override val deepestProp: ImmutableProp,
    override val base: EmbeddedImpl<*>?,
    override val path: String?,
    override val isRawId: Boolean
) : AbstractExpression<T>(), PropExpressionImplementor<T> {

    @Suppress("UNCHECKED_CAST")
    override val type: Class<T>
        get() = deepestProp.elementClass as Class<T>

    internal constructor(table: Table<*>, prop: ImmutableProp, rawId: Boolean) : this(
        table,
        prop,
        prop,
        null,
        null,
        rawId && prop.isId
    ) {
        if (prop.isAssociation(TargetLevel.PERSISTENT)) {
            throw IllegalArgumentException(
                "The property '$prop' cannot be association property"
            )
        }
        if (!prop.isColumnDefinition && prop.sqlTemplate !is FormulaTemplate) {
            throw IllegalArgumentException(
                "The property '$prop' is not selectable"
            )
        }
    }

    internal constructor(base: EmbeddedImpl<*>, prop: ImmutableProp) : this(
        base.table,
        base.prop,
        prop,
        base,
        if (base.path == null) prop.name else "${base.path}.${prop.name}",
        base.isRawId
    ) {
        if (prop.isAssociation(TargetLevel.PERSISTENT)) {
            throw IllegalArgumentException(
                "prop '$prop' cannot be association property"
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun getPartial(strategy: MetadataStrategy): EmbeddedColumns.Partial? {
        if (base != null || prop.isEmbedded(EmbeddedLevel.SCALAR)) {
            return prop.getStorage<EmbeddedColumns>(strategy).partial(path)
        }
        return null
    }

    override fun accept(visitor: AstVisitor) {
        val ctx = visitor.astContext
        val replacement = ctx.getMutationExpressionReplacement(table)
        val actualTable = if (replacement is Table<*>) replacement else table
        val tableImplementor = TableProxies.resolve(actualTable, ctx)
        visitor.visitPropExpression(visitor.realTableForAnalysis(tableImplementor), this)
    }

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        if (builder is BatchSqlBuilder) {
            renderTo(builder)
        } else {
            renderTo(builder, false)
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
        val expressionReplacement = builder.getMutationExpressionReplacement(this)
        if (expressionReplacement is Ast) {
            expressionReplacement.renderTo(builder)
            return
        }
        if (expressionReplacement is String) {
            val sql = expressionReplacement
            builder.sql(
                if (ignoreBrackets && sql.startsWith("(")) {
                    sql.substring(1, sql.length - 1)
                } else {
                    sql
                }
            )
            return
        }
        if (builder.renderValueGetter(this)) {
            return
        }
        val replacement = builder.getMutationExpressionReplacement(table)
        val actualTable = if (replacement is Table<*>) replacement else table
        val simpleBuilder = builder.assertSimple()
        val ctx = simpleBuilder.astContext
        val tableImplementor = TableProxies.resolve(actualTable, ctx)
        val partial = getPartial(simpleBuilder.astContext.sqlClient.metadataStrategy)
        if (partial != null) {
            if (ignoreBrackets || partial.size() == 1) {
                tableImplementor.renderSelection(
                    prop,
                    isRawId,
                    simpleBuilder,
                    if (path != null) partial else null
                )
            } else {
                simpleBuilder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
                tableImplementor.renderSelection(
                    prop,
                    isRawId,
                    simpleBuilder,
                    if (path != null) partial else null
                )
                simpleBuilder.leave()
            }
        } else {
            tableImplementor.renderSelection(
                prop,
                isRawId,
                simpleBuilder,
                null
            )
        }
    }

    private fun renderTo(builder: BatchSqlBuilder) {
        val getters = ValueGetter.valueGetters(builder.sqlClient(), this, null)
        if (getters.size != 1) {
            throw IllegalStateException(
                "The type fo \"" +
                    PropExpression::class.java.name +
                    "\" rendered by \"" +
                    BatchSqlBuilder::class.java.name +
                    "\" cannot be tuple or embeddable type"
            )
        }
        val getter = getters[0]
        builder.sql(getter)
    }

    override fun precedence(): Int = 0

    override fun equals(other: Any?): Boolean =
        PropExpressionEquality.equals(this, other)

    override fun hashCode(): Int =
        PropExpressionEquality.hashCode(this)

    override fun toString(): String =
        if (path == null) {
            "$table.${prop.name}"
        } else {
            "$table.${prop.name}.$path"
        }

    override fun unwrap(): PropExpressionImpl<T> = this

    private class StrImpl : PropExpressionImpl<String>, PropExpression.Str {

        override val type: Class<String>
            get() = String::class.java

        constructor(table: Table<*>, prop: ImmutableProp, rawId: Boolean) :
            super(table, prop, rawId)

        constructor(base: EmbeddedImpl<*>, prop: ImmutableProp) :
            super(base, prop)
    }

    private class NumImpl<N> : PropExpressionImpl<N>, PropExpression.Num<N>
        where N : Number, N : Comparable<N> {

        constructor(table: Table<*>, prop: ImmutableProp, rawId: Boolean) :
            super(table, prop, rawId)

        constructor(base: EmbeddedImpl<*>, prop: ImmutableProp) :
            super(base, prop)
    }

    private class DtImpl<T> : PropExpressionImpl<T>, PropExpression.Dt<T>
        where T : Date, T : Comparable<Date> {

        constructor(table: Table<*>, prop: ImmutableProp, rawId: Boolean) :
            super(table, prop, rawId)

        constructor(base: EmbeddedImpl<*>, prop: ImmutableProp) :
            super(base, prop)
    }

    private class TpImpl<T> : PropExpressionImpl<T>, PropExpression.Tp<T>
        where T : Temporal, T : Comparable<*> {

        constructor(table: Table<*>, prop: ImmutableProp, rawId: Boolean) :
            super(table, prop, rawId)

        constructor(base: EmbeddedImpl<*>, prop: ImmutableProp) :
            super(base, prop)
    }

    private class CmpImpl<T : Comparable<*>> : PropExpressionImpl<T>, PropExpression.Cmp<T> {

        constructor(table: Table<*>, prop: ImmutableProp, rawId: Boolean) :
            super(table, prop, rawId)

        constructor(base: EmbeddedImpl<*>, prop: ImmutableProp) :
            super(base, prop)
    }

    open class EmbeddedImpl<T> :
        PropExpressionImpl<T>, PropExpression.Embedded<T> {

        internal constructor(table: Table<*>, prop: ImmutableProp, rawId: Boolean) :
            super(table, prop, rawId)

        internal constructor(base: EmbeddedImpl<*>, prop: ImmutableProp) :
            super(base, prop)

        @Suppress("UNCHECKED_CAST")
        override fun <XE : Expression<*>> get(prop: String): XE {
            val deeperProp = deepestProp.targetType.getProp(prop)
            return PropExpressionImpl.of(this, deeperProp) as XE
        }

        @Suppress("UNCHECKED_CAST")
        override fun <XE : Expression<*>> get(prop: ImmutableProp): XE {
            if (prop.declaringType != deepestProp.targetType) {
                throw IllegalArgumentException(
                    "The property \"" +
                        prop +
                        "\" does not belong to the current embeddable type \"" +
                        deepestProp.targetType +
                        "\""
                )
            }
            return PropExpressionImpl.of(this, prop) as XE
        }

        override fun fetch(fetcher: Fetcher<T>): Selection<T> =
            FetcherSelectionImpl(this, fetcher)

        @Suppress("UNCHECKED_CAST")
        override fun <D : EmbeddableDto<T & Any>> fetch(dtoType: Class<D>?): Selection<D> {
            if (dtoType == null) {
                throw IllegalArgumentException("The argument `valueType` cannot be null")
            }
            val metadata = DtoMetadata.of<kotlin.Any, Dto<kotlin.Any>>(
                dtoType as Class<Dto<kotlin.Any>>
            ) as DtoMetadata<T & Any, D>
            val fetcher = metadata.getFetcher()
            if (deepestProp.targetType != fetcher.immutableType) {
                throw IllegalArgumentException(
                    "Illegal fetcher type, the embeddable type of current prop expression is \"" +
                        deepestProp.targetType +
                        "\" but the static type is based on \"" +
                        fetcher.immutableType +
                        "\""
                )
            }
            return FetcherSelectionImpl<D>(this, metadata)
        }

        final override fun coalesce(defaultValue: T): Expression<T> =
            super<PropExpression.Embedded>.coalesce(defaultValue)

        final override fun coalesce(defaultExpr: Expression<T>): Expression<T> =
            super<PropExpression.Embedded>.coalesce(defaultExpr)

        final override fun coalesceBuilder(): CoalesceBuilder<T> =
            super<PropExpression.Embedded>.coalesceBuilder()
    }

    companion object {

        @JvmStatic
        fun of(base: EmbeddedImpl<*>, prop: ImmutableProp): PropExpressionImpl<*> {
            if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                return EmbeddedImpl<kotlin.Any>(base, prop)
            }
            val elementClass = prop.elementClass
            if (String::class.java.isAssignableFrom(elementClass)) {
                return StrImpl(base, prop)
            }
            if (elementClass.isPrimitive || Number::class.java.isAssignableFrom(elementClass)) {
                return NumImpl<Int>(base, prop)
            }
            if (Date::class.java.isAssignableFrom(elementClass)) {
                return DtImpl<Date>(base, prop)
            }
            if (Temporal::class.java.isAssignableFrom(elementClass)) {
                return TpImpl<LocalDate>(base, prop)
            }
            if (Comparable::class.java.isAssignableFrom(elementClass)) {
                return CmpImpl<String>(base, prop)
            }
            return PropExpressionImpl<kotlin.Any>(base, prop)
        }

        @JvmStatic
        fun of(table: Table<*>, prop: ImmutableProp, rawId: Boolean): PropExpressionImpl<*> {
            if (prop.isTransient) {
                throw IllegalArgumentException(
                    "Cannot create prop expression for transient property \"" +
                        prop +
                        "\""
                )
            }
            if (prop.isView) {
                throw IllegalArgumentException(
                    "Cannot create prop expression for view property \"" +
                        prop +
                        "\""
                )
            }
            if (prop.dependencies.isNotEmpty()) {
                throw IllegalArgumentException(
                    "Cannot create prop expression for java/kotlin based calculated property \"" +
                        prop +
                        "\""
                )
            }
            if (prop.isAssociation(TargetLevel.PERSISTENT)) {
                throw IllegalArgumentException(
                    "Cannot create prop expression for java/kotlin based association property \"" +
                        prop +
                        "\""
                )
            }
            if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                return EmbeddedImpl<kotlin.Any>(table, prop, rawId)
            }
            val elementClass = prop.elementClass
            if (String::class.java.isAssignableFrom(elementClass)) {
                return StrImpl(table, prop, rawId)
            }
            if (elementClass.isPrimitive || Number::class.java.isAssignableFrom(elementClass)) {
                return NumImpl<Int>(table, prop, rawId)
            }
            if (Date::class.java.isAssignableFrom(elementClass)) {
                return DtImpl<Date>(table, prop, rawId)
            }
            if (Temporal::class.java.isAssignableFrom(elementClass)) {
                return TpImpl<LocalDate>(table, prop, rawId)
            }
            if (Comparable::class.java.isAssignableFrom(elementClass)) {
                return CmpImpl<String>(table, prop, rawId)
            }
            return PropExpressionImpl<kotlin.Any>(table, prop, rawId)
        }
    }
}
