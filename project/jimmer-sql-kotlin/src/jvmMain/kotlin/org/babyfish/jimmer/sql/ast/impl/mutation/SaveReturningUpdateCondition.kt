package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.AbstractExpression
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder

interface SaveReturningUpdateCondition {

    fun addSourceValues(sourceValues: MutableList<SaveReturningColumnValue>)

    fun isSourceValueReady(sourceValues: MutableList<SaveReturningColumnValue>): Boolean = true

    fun append(
        builder: SqlBuilder,
        targetPrefix: String,
        targetSuffix: String,
        sourcePrefix: String,
        sourceSuffix: String
    )

    companion object {

        @JvmStatic
        fun and(
            left: SaveReturningUpdateCondition?,
            right: SaveReturningUpdateCondition
        ): SaveReturningUpdateCondition {
            if (left == null) {
                return right
            }
            return And(left, right)
        }

        @JvmStatic
        fun discriminatorGuard(
            sqlClient: JSqlClientImplementor,
            type: ImmutableType,
            value: Any?
        ): SaveReturningUpdateCondition {
            val prop = type.inheritanceInfo!!.getDiscriminatorProp(type)
            return DiscriminatorGuard(
                PropertyGetter.propertyGetters(sqlClient, prop)[0],
                value
            )
        }

        @JvmStatic
        fun joinedChildGuard(
            sqlClient: JSqlClientImplementor,
            rootType: ImmutableType,
            childType: ImmutableType,
            inheritanceInfo: InheritanceInfo
        ): SaveReturningUpdateCondition {
            return JoinedChildGuard(
                rootType,
                Shape.fullOf(sqlClient, childType.javaClass).idGetters[0],
                PropertyGetter
                    .propertyGetters(sqlClient, inheritanceInfo.getDiscriminatorProp(childType))[0],
                inheritanceInfo
            )
        }

        @JvmStatic
        fun logicalDeletedGuard(logicalDeletedInfo: LogicalDeletedInfo): SaveReturningUpdateCondition =
            LogicalDeletedGuard(logicalDeletedInfo)

        @JvmStatic
        fun fromPredicate(
            sqlClient: JSqlClientImplementor,
            predicate: Predicate
        ): SaveReturningUpdateCondition? {
            val newValueGetters = ArrayList<PropertyGetter>()
            var valid = true
            (predicate as Ast).accept(object : AstVisitor(AstContext(sqlClient)) {

                override fun visitTableReference(
                    table: RealTable,
                    prop: ImmutableProp?,
                    rawId: Boolean
                ) {
                    if (prop == null || SaveExpressionUtils.singleColumnGetter(sqlClient, prop) == null) {
                        valid = false
                    }
                }

                override fun visitSaveInputValue(prop: ImmutableProp) {
                    val getter = SaveExpressionUtils.singleColumnGetter(sqlClient, prop)
                    if (getter == null) {
                        valid = false
                    } else if (!containsProp(newValueGetters, getter.prop())) {
                        newValueGetters.add(getter)
                    }
                }
            })
            if (!valid) {
                return null
            }
            return PredicateCondition(predicate, newValueGetters)
        }

        @JvmStatic
        fun containsProp(getters: List<PropertyGetter>, prop: ImmutableProp): Boolean {
            val originalProp = prop.toOriginal()
            for (getter in getters) {
                if (getter.prop().toOriginal() === originalProp) {
                    return true
                }
            }
            return false
        }
    }

    class And internal constructor(
        private val left: SaveReturningUpdateCondition,
        private val right: SaveReturningUpdateCondition
    ) : SaveReturningUpdateCondition {

        override fun addSourceValues(sourceValues: MutableList<SaveReturningColumnValue>) {
            left.addSourceValues(sourceValues)
            right.addSourceValues(sourceValues)
        }

        override fun isSourceValueReady(sourceValues: MutableList<SaveReturningColumnValue>): Boolean =
            left.isSourceValueReady(sourceValues) &&
                right.isSourceValueReady(sourceValues)

        override fun append(
            builder: SqlBuilder,
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ) {
            left.append(builder, targetPrefix, targetSuffix, sourcePrefix, sourceSuffix)
            builder.sql(" and ")
            right.append(builder, targetPrefix, targetSuffix, sourcePrefix, sourceSuffix)
        }
    }

    class DiscriminatorGuard internal constructor(
        private val getter: PropertyGetter,
        private val value: Any?
    ) : SaveReturningUpdateCondition {

        override fun addSourceValues(sourceValues: MutableList<SaveReturningColumnValue>) {
            if (value == null) {
                SaveReturningColumnValue.addIfAbsent(sourceValues, getter, SaveReturningValueMode.VALUE)
            }
        }

        override fun append(
            builder: SqlBuilder,
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ) {
            builder
                .sql(targetPrefix)
                .sql(getter)
                .sql(targetSuffix)
                .sql(" = ")
            val value = value
            if (value != null) {
                builder.variable(value)
            } else {
                builder.sql(sourcePrefix).sql(getter).sql(sourceSuffix)
            }
        }
    }

    class JoinedChildGuard internal constructor(
        private val rootType: ImmutableType,
        private val idGetter: PropertyGetter,
        private val discriminatorGetter: PropertyGetter,
        private val inheritanceInfo: InheritanceInfo
    ) : SaveReturningUpdateCondition {

        override fun addSourceValues(sourceValues: MutableList<SaveReturningColumnValue>) {
            SaveReturningColumnValue.addIfAbsent(sourceValues, discriminatorGetter, SaveReturningValueMode.VALUE)
        }

        override fun append(
            builder: SqlBuilder,
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ) {
            InheritanceMutationUtils.renderJoinedChildRootGuard(
                builder,
                rootType,
                inheritanceInfo,
                sourcePrefix,
                idGetter,
                discriminatorGetter
            )
        }
    }

    class LogicalDeletedGuard internal constructor(
        private val logicalDeletedInfo: LogicalDeletedInfo
    ) : SaveReturningUpdateCondition {

        override fun addSourceValues(sourceValues: MutableList<SaveReturningColumnValue>) {
        }

        override fun append(
            builder: SqlBuilder,
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ) {
            builder.logicalDeleteFilter(logicalDeletedInfo, alias(targetPrefix))
        }

        private fun alias(prefix: String): String? {
            if (prefix.isEmpty()) {
                return null
            }
            return if (prefix[prefix.length - 1] == '.') {
                prefix.substring(0, prefix.length - 1)
            } else {
                prefix
            }
        }
    }

    class PredicateCondition internal constructor(
        private val predicate: Predicate,
        private val newValueGetters: List<PropertyGetter>
    ) : SaveReturningUpdateCondition {

        override fun addSourceValues(sourceValues: MutableList<SaveReturningColumnValue>) {
            for (getter in newValueGetters) {
                SaveReturningColumnValue.addIfAbsent(sourceValues, getter, SaveReturningValueMode.VALUE)
            }
        }

        override fun isSourceValueReady(sourceValues: MutableList<SaveReturningColumnValue>): Boolean {
            for (getter in newValueGetters) {
                if (!SaveReturningColumnValue.contains(sourceValues, getter)) {
                    return false
                }
            }
            return true
        }

        override fun append(
            builder: SqlBuilder,
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ) {
            val tempBuilder = builder.createTempBuilder()
            tempBuilder.pushValueGetterRender(targetPrefix, targetSuffix)
            tempBuilder.pushSaveInputValueRender(sourcePrefix, sourceSuffix)
            try {
                AbstractExpression.renderChild(
                    predicate as Ast,
                    ExpressionPrecedences.AND,
                    tempBuilder
                )
            } finally {
                tempBuilder.popSaveInputValueRender()
                tempBuilder.popValueGetterRender()
            }
            builder.appendTempBuilder(tempBuilder)
        }
    }
}
