package org.babyfish.jimmer.sql.ast.impl.render

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.collection.TypedList
import org.babyfish.jimmer.sql.runtime.DbLiteral
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlFormatter
import java.lang.reflect.Array as ReflectArray
import java.util.ArrayList
import java.util.function.Function

open class BatchSqlBuilder(
    private val client: JSqlClientImplementor,
    recordPosition: Boolean
) : AbstractSqlBuilder<BatchSqlBuilder>() {

    private val scopeManagerField: AbstractSqlBuilder.ScopeManager = AbstractSqlBuilder.ScopeManager()

    private val templateVariables: MutableList<TemplateVariable> = ArrayList()

    private val variablePositions: MutableList<Int>?

    init {
        variablePositions = if (recordPosition && client.sqlFormatter.isPretty) {
            ArrayList()
        } else {
            null
        }
    }

    constructor(sqlClient: JSqlClientImplementor) : this(sqlClient, true)

    override fun sqlClient(): JSqlClientImplementor = client

    open fun variable(getter: ValueGetter): BatchSqlBuilder {
        sql(client.dialect.jdbcParameter(getter.metadata().sqlType!!))
        templateVariables.add(GetterVariable(getter))
        variablePositions?.add(builder.length)
        return this
    }

    open fun defaultVariable(getter: ValueGetter): BatchSqlBuilder {
        sql(client.dialect.jdbcParameter(getter.metadata().sqlType!!))
        templateVariables.add(DefaultVariable(getter))
        variablePositions?.add(builder.length)
        return this
    }

    open fun variable(getter: Function<Any?, Any?>): BatchSqlBuilder {
        sql("?")
        templateVariables.add(LambdaVariable(getter))
        variablePositions?.add(builder.length)
        return this
    }

    override fun rawVariable(value: Any?): BatchSqlBuilder {
        if (value is ImmutableProp) {
            throw IllegalArgumentException("value cannot property")
        }
        if (value == null) {
            throw IllegalArgumentException(
                "The \"" +
                    BatchSqlBuilder::class.java.name +
                    "\" does not accept null value"
            )
        }
        if (value is TupleImplementor) {
            throw IllegalArgumentException(
                "The \"" +
                    BatchSqlBuilder::class.java.name +
                    "\" does not accept tuple value"
            )
        }
        if (value is ImmutableSpi) {
            throw IllegalArgumentException(
                "The \"" +
                    BatchSqlBuilder::class.java.name +
                    "\" does not accept embeddable value"
            )
        }

        sql(
            client.dialect.jdbcParameter(
                if (value is DbLiteral) value.type else value.javaClass
            )
        )
        templateVariables.add(LiteralVariable(value))
        variablePositions?.add(builder.length)
        return this
    }

    open fun value(prop: ImmutableProp): BatchSqlBuilder {
        if (prop.isEmbedded(EmbeddedLevel.BOTH)) {
            throw IllegalArgumentException(
                "The \"" +
                    BatchSqlBuilder::class.java.name +
                    "\" does not accept embeddable property \"" +
                    prop +
                    "\""
            )
        }
        return variable(PropertyGetter.propertyGetters(client, prop)[0])
    }

    open fun build(): Tuple3<String, VariableMapper, List<Int>?> {
        if (scopeManager().current != null) {
            throw IllegalStateException("Internal bug: Did not leave all scopes")
        }
        val positions: List<Int>? = variablePositions
        return Tuple3(
            builder.toString(),
            VariableMapper(templateVariables),
            positions
        )
    }

    class VariableMapper internal constructor(
        private val templateVariables: List<TemplateVariable>
    ) {

        @Suppress("UNCHECKED_CAST")
        fun variables(row: Any?): MutableList<Any?> {
            val variables = ArrayList<Any?>(templateVariables.size)
            for (templateVariable in templateVariables) {
                var value = templateVariable.get(row)
                if (value != null) {
                    val converter = AbstractSqlBuilder.ARRAY_CONVERTER_MAP[value.javaClass]
                        as AbstractSqlBuilder.Converter<Any, *>?
                    if (converter != null) {
                        value = converter.convert(value)
                    }
                }
                variables.add(value)
            }
            return variables
        }
    }

    internal abstract class TemplateVariable {
        abstract fun get(row: Any?): Any?
    }

    private class GetterVariable(
        private val getter: ValueGetter
    ) : TemplateVariable() {

        override fun get(row: Any?): Any? {
            val value = getter.get(row)
            if (value is Collection<*> &&
                value !is TypedList<*> &&
                getter.metadata().valueProp!!.isScalarList
            ) {
                val list = value as List<*>
                val componentType = Classes.boxTypeOf(
                    getter.metadata().valueProp!!.elementClass
                )
                @Suppress("UNCHECKED_CAST")
                val arr = ReflectArray.newInstance(componentType, list.size) as Array<Any?>
                for (i in 0 until list.size) {
                    arr[i] = list[i]
                }
                return arr
            }
            return value ?: DbLiteral.DbNull(getter.metadata().sqlType!!)
        }
    }

    private class DefaultVariable(
        getter: ValueGetter
    ) : TemplateVariable() {

        private val value: Any? = getter.metadata().defaultValue
            ?: DbLiteral.DbNull(getter.metadata().sqlType!!)

        override fun get(row: Any?): Any? = value
    }

    private class LiteralVariable(
        private val value: Any?
    ) : TemplateVariable() {

        override fun get(row: Any?): Any? = value
    }

    private class LambdaVariable(
        private val getter: Function<Any?, Any?>
    ) : TemplateVariable() {

        override fun get(row: Any?): Any? = getter.apply(row)
    }

    override fun scopeManager(): AbstractSqlBuilder.ScopeManager = scopeManagerField

    override fun formatter(): SqlFormatter = client.sqlFormatter
}
