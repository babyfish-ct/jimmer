package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ScalarProviderUtils.getSqlType
import org.babyfish.jimmer.sql.ScalarProviderUtils.toSql
import org.babyfish.jimmer.sql.exception.ExecutionException
import java.sql.PreparedStatement
import java.util.Objects

interface DbLiteral {

    val type: Class<*>

    fun render(builder: StringBuilder, sqlClient: JSqlClientImplementor) {
        builder.append('?')
    }

    fun renderValue(builder: StringBuilder)

    fun renderToComment(builder: StringBuilder)

    @Throws(Exception::class)
    fun setParameter(stmt: PreparedStatement, index: ParameterIndex, sqlClient: JSqlClientImplementor)

    open class DbNull(override val type: Class<*>) : DbLiteral {

        open override fun renderValue(builder: StringBuilder) {
            builder.append("null")
        }

        override fun renderToComment(builder: StringBuilder) {
            builder.append("<null: ").append(type.simpleName).append('>')
        }

        @Throws(Exception::class)
        override fun setParameter(stmt: PreparedStatement, index: ParameterIndex, sqlClient: JSqlClientImplementor) {
            stmt.setNull(index.get(), JdbcTypes.toJdbcType(type, sqlClient.dialect))
        }

        override fun hashCode(): Int = Objects.hash(type)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            val dbNull = other as DbNull
            return type == dbNull.type
        }

        override fun toString(): String = "DbNull{type=${type.name}}"
    }

    class DbValue(
        private val prop: ImmutableProp,
        internal val value: Any?,
        private val converted: Boolean
    ) : DbLiteral {

        init {
            if (value is DbLiteral) {
                throw IllegalArgumentException("value cannot be DbLiteral")
            }
        }

        override val type: Class<*>
            get() = value?.javaClass ?: prop.returnClass

        open override fun renderValue(builder: StringBuilder) {
            if (value is Number) {
                builder.append("null")
            } else {
                builder
                    .append('\'')
                    .append(value!!.toString().replace("'", "''"))
                    .append('\'')
            }
        }

        override fun renderToComment(builder: StringBuilder) {
            builder.append(value!!.toString())
        }

        @Throws(Exception::class)
        override fun setParameter(stmt: PreparedStatement, index: ParameterIndex, sqlClient: JSqlClientImplementor) {
            var value = this.value
            var scalarProvider: ScalarProvider<Any, Any>? = null
            if (value != null && !converted) {
                val provider = sqlClient.getScalarProvider<Any, Any>(prop)
                scalarProvider = provider
                if (provider != null) {
                    try {
                        value = toSql(value!!, provider, sqlClient.dialect)
                    } catch (ex: Exception) {
                        throw ExecutionException(
                            "The value \"" +
                                value +
                                "\" cannot be converted by the scalar provider \"" +
                                provider +
                                "\""
                        )
                    }
                }
            }
            if (value == null) {
                stmt.setNull(
                    index.get(),
                    JdbcTypes.toJdbcType(
                        if (scalarProvider != null) {
                            getSqlType(scalarProvider, sqlClient.dialect)
                        } else {
                            prop.returnClass
                        },
                        sqlClient.dialect
                    )
                )
            } else {
                stmt.setObject(
                    index.get(),
                    value,
                    JdbcTypes.toJdbcType(value.javaClass, sqlClient.dialect)
                )
            }
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            val dbValue = other as DbValue
            if (converted != dbValue.converted) return false
            if (prop != dbValue.prop) return false
            return value!!.equals(dbValue.value)
        }

        override fun hashCode(): Int {
            var result = prop.hashCode()
            result = 31 * result + value!!.hashCode()
            result = 31 * result + if (converted) 1 else 0
            return result
        }

        override fun toString(): String =
            "DbValue{prop=$prop, value=$value, converted=$converted}"
    }

    companion object {

        @JvmStatic
        fun unwrap(value: Any?): Any? = when (value) {
            is DbNull -> null
            is DbValue -> value.value
            else -> value
        }
    }
}
