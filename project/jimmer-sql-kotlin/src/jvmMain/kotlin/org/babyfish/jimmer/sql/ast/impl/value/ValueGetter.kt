package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.TupleExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.Collections

interface ValueGetter {

    fun get(value: Any?): Any?

    fun metadata(): GetterMetadata

    companion object {

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T> valueGetters(
            sqlClient: JSqlClientImplementor,
            expression: Expression<T>,
            value: T?
        ): List<ValueGetter> {
            if (expression is PropExpression<*>) {
                return valueGetters(sqlClient, expression as PropExpression<T>, value)
            }
            if (expression is TupleExpressionImplementor<*>) {
                val tupleExpressionImplementor =
                    expression as TupleExpressionImplementor<*>
                val tupleImplementor = value as TupleImplementor?
                val size = tupleExpressionImplementor.size()
                if (tupleImplementor != null && tupleExpressionImplementor.size() != tupleImplementor.size()) {
                    throw IllegalArgumentException(
                        "The size of tuple expression is " +
                            size +
                            ", but the size of the tuple value is " +
                            tupleImplementor.size()
                    )
                }
                val gettersArr = arrayOfNulls<List<ValueGetter>>(size)
                for (i in 0 until size) {
                    val selection = tupleExpressionImplementor.get(i)
                    if (selection !is Expression<*>) {
                        throw IllegalArgumentException(
                            "The TupleExpression[" +
                                i +
                                "] is not expression"
                        )
                    }
                    gettersArr[i] = valueGetters(
                        sqlClient,
                        selection as Expression<Any?>,
                        if (tupleImplementor != null) tupleImplementor.get(i) else null
                    )
                }
                return tupleGetters(gettersArr as Array<List<ValueGetter>>)
            }
            val expressionImplementor = expression as ExpressionImplementor<*>
            if (ImmutableType.tryGet(expressionImplementor.type) != null) {
                throw IllegalArgumentException(
                    "The expression whose type is embeddable type must be prop expression"
                )
            }
            return Collections.singletonList(
                NonColumnDefinitionValueGetter(sqlClient, expressionImplementor)
            )
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T> valueGetters(
            sqlClient: JSqlClientImplementor,
            propExpression: PropExpression<T>,
            value: T?
        ): List<ValueGetter> {
            val propExpressionImplementor = propExpression as PropExpressionImplementor<T>
            val deepestProp = propExpressionImplementor.deepestProp
            if (!deepestProp.isColumnDefinition) {
                return Collections.singletonList(
                    NonColumnDefinitionValueGetter(
                        sqlClient,
                        propExpressionImplementor
                    )
                )
            }
            val props = ArrayList<ImmutableProp>()
            var pei: PropExpressionImplementor<*>? = propExpressionImplementor
            while (pei != null) {
                props.add(0, pei.deepestProp)
                pei = pei.base
            }
            val table = propExpressionImplementor.table
            var baseTableOwner = BaseTableOwner.of(propExpression)
            if (baseTableOwner == null) {
                baseTableOwner = BaseTableOwner.of(table)
            }
            var rawId = propExpressionImplementor.isRawId
            if (props[0].isId) {
                var joinProp: ImmutableProp?
                val inverse: Boolean
                if (table is TableProxy<*>) {
                    joinProp = table.__prop()
                    inverse = table.__isInverse()
                } else {
                    joinProp = (table as TableImplementor<*>).joinProp
                    inverse = (table as TableImplementor<*>).isInverse
                }
                var isAddable = false
                if (joinProp != null) {
                    if (!inverse) {
                        isAddable = true
                    } else {
                        if (joinProp.isMiddleTableDefinition) {
                            isAddable = true
                        } else {
                            val mappedBy = joinProp.mappedBy
                            isAddable = mappedBy != null && mappedBy.isMiddleTableDefinition
                        }
                    }
                }
                if (isAddable) {
                    props.add(0, joinProp!!)
                } else {
                    rawId = false
                }
            }
            val getters = AbstractValueGetter.createValueGetters(
                sqlClient,
                table,
                rawId,
                props,
                value
            )
            if (baseTableOwner != null) {
                return BaseTableValueGetter.wrap(baseTableOwner, propExpressionImplementor, getters)
            }
            return getters
        }

        @JvmStatic
        fun valueGetters(
            sqlClient: JSqlClientImplementor,
            prop: ImmutableProp
        ): List<ValueGetter> =
            AbstractValueGetter.createValueGetters(sqlClient, prop, null)

        @JvmStatic
        fun tupleGetters(
            leftGetters: List<ValueGetter>,
            rightGetters: List<ValueGetter>
        ): List<ValueGetter> {
            val getters = ArrayList<ValueGetter>(leftGetters.size + rightGetters.size)
            for (leftGetter in leftGetters) {
                getters.add(TupleValueGetter(0, leftGetter))
            }
            for (rightGetter in rightGetters) {
                getters.add(TupleValueGetter(1, rightGetter))
            }
            return getters
        }

        @JvmStatic
        fun tupleGetters(
            gettersArr: Array<List<ValueGetter>>
        ): List<ValueGetter> {
            val getters = ArrayList<ValueGetter>()
            for (i in gettersArr.indices) {
                for (getter in gettersArr[i]) {
                    getters.add(TupleValueGetter(i, getter))
                }
            }
            return getters
        }

        @JvmStatic
        fun alias(alias: String?, getters: List<ValueGetter>): List<ValueGetter> {
            if (alias == null) {
                return getters
            }
            val aliasGetters = ArrayList<ValueGetter>(getters.size)
            for (i in getters.indices) {
                aliasGetters.add(AliasValueGetter(alias, getters[i]))
            }
            return aliasGetters
        }
    }
}
