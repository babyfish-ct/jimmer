@file:Suppress("INCONSISTENT_TYPE_PARAMETER_VALUES")
package org.babyfish.jimmer.sql.kt.ast.expression.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ScalarProviderUtils.toSql
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.*
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression
import org.babyfish.jimmer.sql.runtime.DbLiteral.DbNull
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.ScalarProvider

internal class LiteralExpression<T: Any>(
    private val value: T
) : AbstractKExpression<T>(), KNonNullExpression<T>, LiteralExpressionImplementor<T> {

    private var matchedProp: ImmutableProp? = null

    private var matchedProps: Array<ImmutableProp?>? = null

    @Suppress("UNCHECKED_CAST")
    override val type: Class<T> = value::class.java as Class<T>

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {}

    override fun getValue(): T = value

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val sqlClient = builder.sqlClient()
        val matchedProp = this.matchedProp
        if (matchedProp != null) {
            val scalarProvider = sqlClient.getScalarProvider<Any, Any>(matchedProp)
            if (scalarProvider !== null) {
                builder.assertSimple().variable(
                    try {
                        toSql(value, scalarProvider, sqlClient.dialect)
                    } catch (ex: Exception) {
                        throw ExecutionException(
                            "Cannot convert the value\"" +
                                value +
                                "\" of prop \"" +
                                matchedProp +
                                "\" by scalar provider \"" +
                                scalarProvider::class.qualifiedName +
                                "\"",
                            ex
                        )
                    }
                )
                return
            }
        } else if (matchedProps !== null) {
            val scalarProviders = matchedProps!!
                .map { it?.let { prop -> sqlClient.getScalarProvider<Any, Any>(prop) } }
                .takeIf { it.any { v -> v !== null } }
            if (scalarProviders !== null) {
                val newTuple = (value as TupleImplementor).convert { value, index ->
                    val provider = scalarProviders[index]
                    if (value != null && provider != null) {
                        try {
                            toSql(value, provider, sqlClient.dialect)
                        } catch (ex: Exception) {
                            throw ExecutionException(
                                "Cannot convert the tuple item[" +
                                    index +
                                    "] of prop \"" +
                                    matchedProps!![index] +
                                    "\" by scalar provider \"" +
                                    provider::class.qualifiedName +
                                    "\"",
                                ex
                            )
                        }
                    } else {
                        value
                    }
                }
                builder.assertSimple().variable(newTuple)
                return
            }
        }
        builder.assertSimple().variable(Variables.process(value, type, sqlClient))
    }

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

    override fun bindProp(prop: ImmutableProp) {
        if (matchedProp !== null && matchedProp !== prop) {
            throw IllegalStateException(
                "The matched property of the current literal has already been set, " +
                    "is the current literal expression is shared by difference parts of SQL DSL"
            )
        }
        matchedProp = prop
    }

    override fun bindProps(props: Array<ImmutableProp?>) {
        if (matchedProps !== null && matchedProps !== props) {
            throw IllegalStateException(
                "The matched properties of the current literal has already been set, " +
                    "is the current literal expression is shared by difference parts of SQL DSL"
            )
        }
        matchedProps = props
    }

    companion object {

        @JvmStatic
        fun bind(mayBeLiteral: KExpression<*>, expression: KExpression<*>) {
            Literals.bind(mayBeLiteral as Expression<*>, expression as Expression<*>)
        }

        @JvmStatic
        fun convert(literals: Collection<*>, expression: KExpression<*>, sqlClient: JSqlClientImplementor): Collection<*> {
            if (literals.isEmpty()) {
                return literals
            }
            return when (expression) {
                is PropExpression<*> -> {
                    val prop = (expression as PropExpressionImplementor<*>).prop
                    val scalarProvider = sqlClient.getScalarProvider<Any, Any>(prop) ?: return literals
                    val newLiterals: MutableList<Any?> = ArrayList(literals.size)
                    for (literal in literals) {
                        try {
                            newLiterals.add(literal?.let { toSql(it, scalarProvider, sqlClient.dialect) })
                        } catch (ex: Exception) {
                            throw ExecutionException(
                                "Cannot convert the value \"" +
                                    literal +
                                    "\" of prop \"" +
                                    prop +
                                    "\" by scalar provider \"" +
                                    scalarProvider.javaClass.name +
                                    "\"",
                                ex
                            )
                        }
                    }
                    newLiterals
                }
                is TupleExpressionImplementor<*> -> {
                    val size = expression.size()
                    val props = arrayOfNulls<ImmutableProp>(size)
                    val scalarProviders = arrayOfNulls<ScalarProvider<Any, Any>?>(size)
                    var hasScalarProvider = false
                    for (i in 0 until size) {
                        val expr = expression[i]
                        if (expr is PropExpression<*>) {
                            val prop = (expr as PropExpressionImplementor<*>).prop
                            val scalarProvider = sqlClient.getScalarProvider<Any, Any>(prop)
                            if (scalarProvider != null) {
                                props[i] = prop
                                scalarProviders[i] = scalarProvider
                                hasScalarProvider = true
                            }
                        }
                    }
                    if (!hasScalarProvider) {
                        return literals
                    }
                    val newLiterals: MutableList<Any> = ArrayList(literals.size)
                    for (literal in literals) {
                        newLiterals.add(
                            (literal as TupleImplementor).convert { value: Any?, index: Int ->
                                if (value != null) {
                                    val scalarProvider =
                                        scalarProviders[index]
                                    if (scalarProvider != null) {
                                        try {
                                            return@convert toSql(value, scalarProvider, sqlClient.dialect)
                                        } catch (ex: Exception) {
                                            throw ExecutionException(
                                                "Cannot convert the tuple item[" +
                                                    "index" +
                                                    "] of prop \"" +
                                                    props[index] +
                                                    "\" by scalar provider \"" +
                                                    scalarProvider.javaClass.name +
                                                    "\"",
                                                ex
                                            )
                                        }
                                    }
                                }
                                value
                            }
                        )
                    }
                    newLiterals
                }
                else -> literals
            }
        }
    }
}

internal class NullExpression<T: Any>(
    type: Class<T>
): AbstractKExpression<T>(), KNullableExpression<T> {

    override val type: Class<T> = type

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {}

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.rawVariable(DbNull(type))
    }

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this
}

internal class EnumConstantExpression<T: Enum<T>>(
    private val value: T
) : AbstractKExpression<T>(), KNonNullExpression<T> {

    @Suppress("UNCHECKED_CAST")
    override val type: Class<T> = value::class.java as Class<T>

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {}

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql("'${value.name}'")
    }

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this
}

internal class NumberConstantExpression<T: Number>(
    private val value: T
) : AbstractKExpression<T>(), KNonNullExpression<T>, ConstantExpressionImplementor<T> {

    @Suppress("UNCHECKED_CAST")
    override val type: Class<T> = value::class.java as Class<T>

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {}

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql(value.toString())
    }

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

    override fun getValue(): T = value
}

internal class StringConstantExpression(
    value: String
) : AbstractKExpression<String>(), KNonNullExpression<String> {

    private val value = "'${value.replace("'", "''")}'"

    override val type: Class<String> = String::class.java

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {}

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql(value)
    }

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this
}
