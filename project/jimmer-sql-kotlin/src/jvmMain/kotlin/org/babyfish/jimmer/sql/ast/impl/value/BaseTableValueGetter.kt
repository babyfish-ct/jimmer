package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryRead
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import java.util.ArrayList

class BaseTableValueGetter(
    private val owner: BaseTableOwner,
    private val expression: PropExpressionImplementor<*>,
    private val raw: ValueGetter
) : ValueGetter, GetterMetadata {

    override fun get(value: Any?): Any? = raw.get(value)

    override fun metadata(): GetterMetadata = this

    override val valueProp: ImmutableProp?
        get() = raw.metadata().valueProp

    override val columnName: String?
        get() = raw.metadata().columnName

    override val isForeignKey: Boolean
        get() = raw.metadata().isForeignKey

    override val isNullable: Boolean
        get() = raw.metadata().isNullable

    override val isJson: Boolean
        get() = raw.metadata().isJson

    override val hasDefaultValue: Boolean
        get() = raw.metadata().hasDefaultValue

    override val defaultValue: Any?
        get() = raw.metadata().defaultValue

    override val sqlType: Class<*>?
        get() = raw.metadata().sqlType

    override val sqlTypeName: String?
        get() = raw.metadata().sqlTypeName

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val ctx = builder.assertSimple().astContext
        val renderContext = builder.assertSimple().queryRenderContext!!
        ctx.pushStatement(owner.baseTable.query.mutableQuery)
        try {
            val realTable = TableProxies
                .resolve(expression.table, ctx)
                .realTable(renderContext)
            val read = renderContext.getBaseQueryReadSupport().valueGetter(
                owner,
                expression,
                realTable,
                valueProp!!,
                columnName,
                isForeignKey,
                builder.sqlClient()
            )
            if (read != null) {
                builder
                    .sql(builder.assertSimple().alias(read.realBaseTable))
                    .sql(".c")
                    .sql(read.index(0).toString())
                return
            }
            raw.metadata().renderTo(builder)
        } finally {
            ctx.popStatement()
        }
    }

    companion object {

        @JvmStatic
        fun wrap(
            owner: BaseTableOwner,
            expression: PropExpressionImplementor<*>,
            rawGetters: List<ValueGetter>
        ): List<ValueGetter> {
            val getters = ArrayList<ValueGetter>(rawGetters.size)
            for (rawGetter in rawGetters) {
                getters.add(BaseTableValueGetter(owner, expression, rawGetter))
            }
            return getters
        }
    }
}
