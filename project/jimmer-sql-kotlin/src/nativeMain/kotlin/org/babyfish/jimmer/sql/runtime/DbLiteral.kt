package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbType

interface DbLiteral {
    val type: PlatformClass<*>

    fun render(builder: StringBuilder, sqlClient: SqlClientImplementor) {
        builder.append('?')
    }

    fun renderValue(builder: StringBuilder)

    fun renderToComment(builder: StringBuilder)

    fun setParameter(stmt: DbPreparedStatement, index: ParameterIndex, sqlClient: SqlClientImplementor)

    class DbNull(override val type: PlatformClass<*>) : DbLiteral {
        override fun renderValue(builder: StringBuilder) {
            builder.append("null")
        }

        override fun renderToComment(builder: StringBuilder) {
            builder.append("<null: ").append(type.getName()).append('>')
        }

        override fun setParameter(
            stmt: DbPreparedStatement,
            index: ParameterIndex,
            sqlClient: SqlClientImplementor
        ) {
            stmt.bind(index.get(), null, dbTypeOf(type))
        }

        override fun hashCode(): Int = type.hashCode()

        override fun equals(other: Any?): Boolean =
            other is DbNull && type == other.type

        override fun toString(): String = "DbNull{type=${type.getName()}}"
    }

    class DbValue(
        private val prop: ImmutableProp,
        internal val value: Any?,
        private val converted: Boolean
    ) : DbLiteral {
        init {
            require(value !is DbLiteral) { "value cannot be DbLiteral" }
        }

        override val type: PlatformClass<*>
            get() = value?.let { platformClassOf(it::class) }
                ?: platformClassOf(prop.elementClass)

        override fun renderValue(builder: StringBuilder) {
            if (value is Number) {
                builder.append(value)
            } else {
                builder.append('\'').append(value!!.toString().replace("'", "''")).append('\'')
            }
        }

        override fun renderToComment(builder: StringBuilder) {
            builder.append(value!!.toString())
        }

        override fun setParameter(
            stmt: DbPreparedStatement,
            index: ParameterIndex,
            sqlClient: SqlClientImplementor
        ) {
            stmt.bind(index.get(), value, dbTypeOf(type))
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is DbValue) return false
            return converted == other.converted &&
                prop == other.prop &&
                value == other.value
        }

        override fun hashCode(): Int {
            var result = prop.hashCode()
            result = 31 * result + (value?.hashCode() ?: 0)
            result = 31 * result + if (converted) 1 else 0
            return result
        }

        override fun toString(): String =
            "DbValue{prop=$prop, value=$value, converted=$converted}"
    }

    companion object {
        fun unwrap(value: Any?): Any? = when (value) {
            is DbNull -> null
            is DbValue -> value.value
            else -> value
        }

        private fun dbTypeOf(type: PlatformClass<*>): DbType =
            when (type.getName()) {
                "kotlin.Boolean", "java.lang.Boolean" -> DbType.BOOLEAN
                "kotlin.Byte", "java.lang.Byte" -> DbType.BYTE
                "kotlin.Short", "java.lang.Short" -> DbType.SHORT
                "kotlin.Int", "java.lang.Integer" -> DbType.INT
                "kotlin.Long", "java.lang.Long" -> DbType.LONG
                "kotlin.Float", "java.lang.Float" -> DbType.FLOAT
                "kotlin.Double", "java.lang.Double" -> DbType.DOUBLE
                "kotlin.String", "java.lang.String" -> DbType.STRING
                "kotlin.ByteArray" -> DbType.BYTES
                else -> DbType.OTHER
            }
    }
}
