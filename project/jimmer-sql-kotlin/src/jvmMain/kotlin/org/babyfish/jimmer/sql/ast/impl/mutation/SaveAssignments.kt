package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.*
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.mutation.SaveAssignmentExpression
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor

object SaveAssignments {

    private const val DISABLED_JOIN_REASON =
        "Joining is disabled for save assignment expressions"

    @JvmStatic
    fun of(
        ctx: SaveContext,
        shape: Shape,
        tableType: ImmutableType,
        targets: MutableList<PropertyGetter>
    ): List<SaveAssignment> {
        val lambdaMap = ctx.options.assignments
        val columnMap = ctx.options.columnAssignments
        // Include unloaded update-only columns in the caller's update, version, and fake-update bookkeeping.
        for (target in columnMap.keys) {
            if (columnMap.getValue(target).type.isAssignableFrom(shape.type) &&
                SaveExpressionUtils.belongsToTable(target.prop(), tableType) && !targets.contains(target)
            ) {
                targets.add(target)
            }
        }
        if (lambdaMap.isEmpty() && columnMap.isEmpty()) {
            return SaveAssignment.defaults(targets)
        }
        val matchedProps = LinkedHashSet<ImmutableProp>()
        val assignments = ArrayList<SaveAssignment>(targets.size)
        for (target in targets) {
            var lambda = columnMap[target]
            if (lambda == null) {
                lambda = lambdaMap[target.prop()]
            }
            if (lambda == null) {
                assignments.add(SaveAssignment.defaultOf(target))
            } else {
                matchedProps.add(target.prop())
                assignments.add(compile(ctx, shape, tableType, target, lambda))
            }
        }
        for ((prop, lambda) in lambdaMap) {
            if (lambda.type.isAssignableFrom(shape.type) &&
                SaveExpressionUtils.belongsToTable(prop, tableType) &&
                !matchedProps.contains(prop)
            ) {
                throw IllegalArgumentException(
                    "The save assignment target \"" +
                        prop +
                        "\" is not selected for update by the current save shape or upsert mask"
                )
            }
        }
        return java.util.Collections.unmodifiableList(assignments)
    }

    @Suppress("UNCHECKED_CAST")
    private fun compile(
        ctx: SaveContext,
        shape: Shape,
        tableType: ImmutableType,
        target: PropertyGetter,
        lambda: SaveAssignmentLambda
    ): SaveAssignment {
        val targetProp = target.prop()
        val lambdaType = lambda.type
        if (lambdaType !== targetProp.declaringType) {
            throw IllegalArgumentException(
                "The table type of the save assignment for \"" +
                    targetProp +
                    "\" does not match its declaring type"
            )
        }
        val sqlClient = ctx.options.sqlClient
        val table = SaveExpressionUtils.table(sqlClient, lambdaType, DISABLED_JOIN_REASON)
        val value: Expression<*>? = (lambda.expression as SaveAssignmentExpression<Any, Table<Any>, Any>).value(
            table as Table<Any>,
            ValueExpressionFactories.of()
        )
        if (value == null) {
            throw IllegalArgumentException(
                "The save assignment expression for \"" + targetProp + "\" cannot be null"
            )
        }
        val valueType = (value as ExpressionImplementor<*>).type
        if (!Classes.matches(target.metadata().valueProp!!.returnClass, valueType)) {
            throw IllegalArgumentException(
                "The save assignment expression for \"" +
                    targetProp +
                    "\" has incompatible type \"" +
                    valueType.name +
                    "\""
            )
        }
        val inputGetters = SaveExpressionUtils.validate(
            value as Ast,
            sqlClient,
            tableType,
            shape,
            "The save assignment expression for \"" + targetProp + "\"",
            "the save assignment for \"" + targetProp + "\""
        )
        return SaveAssignment.custom(target, value, inputGetters)
    }
}
