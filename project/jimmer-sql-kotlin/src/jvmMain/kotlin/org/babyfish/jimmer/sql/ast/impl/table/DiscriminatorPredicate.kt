package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.sql.ast.impl.AbstractPredicate
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.runtime.SqlBuilder

class DiscriminatorPredicate(
    private val table: TableImplementor<*>,
    private val prop: ImmutableProp,
    private val values: List<Any?>
) : AbstractPredicate() {

    constructor(table: TableImplementor<*>, prop: ImmutableProp, value: Any?) :
        this(table, prop, java.util.Collections.singletonList(value))

    override fun accept(visitor: AstVisitor) {
        visitor.visitTableReference(
            visitor.realTableForAnalysis(table),
            null,
            false
        )
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val storage = prop.getStorage<SingleColumn>(builder.astContext!!.sqlClient.metadataStrategy)
        render(
            builder,
            table.realTableForRender(builder),
            (storage as SingleColumn).name,
            prop,
            values
        )
    }

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

    override fun precedence(): Int = ExpressionPrecedences.COMPARISON

    companion object {

        @JvmStatic
        fun values(inheritanceInfo: InheritanceInfo, targetType: ImmutableType): List<Any> {
            val values = ArrayList<Any>()
            for (concreteType in inheritanceInfo.getConcreteTypes(targetType)) {
                val value = inheritanceInfo.getDiscriminatorValue(concreteType)
                if (value != null) {
                    values.add(value)
                }
            }
            return values
        }

        @JvmStatic
        fun render(
            builder: AbstractSqlBuilder<*>,
            table: RealTable,
            columnName: String,
            prop: ImmutableProp,
            values: List<Any?>
        ) {
            val sqlBuilder = builder.assertSimple()
            table.renderColumn(
                builder,
                columnName,
                false,
                null,
                null
            )
            if (values.size == 1) {
                sqlBuilder
                    .sql(" = ")
                    .variable(Variables.process(values[0], prop, builder.astContext!!.sqlClient))
            } else {
                sqlBuilder.sql(" in ")
                sqlBuilder.enter(AbstractSqlBuilder.ScopeType.LIST)
                for (value in values) {
                    sqlBuilder
                        .separator()
                        .variable(Variables.process(value, prop, builder.astContext!!.sqlClient))
                }
                sqlBuilder.leave()
            }
        }
    }
}
