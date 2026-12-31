package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.collection.TypedList
import org.babyfish.jimmer.sql.dialect.Dialect
import java.sql.Time
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.HashMap
import java.util.Map

internal abstract class PrettySqlAppender {

    abstract fun append(
        builder: StringBuilder,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>,
    )

    open fun append(
        builder: StringBuilder,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>,
        dialect: Dialect?,
    ) {
        append(builder, sql, variables, variablePositions)
    }

    private class Comment(maxVariableContentLengthArg: Int) : PrettySqlAppender() {

        private val maxVariableContentLength: Int = maxVariableContentLengthArg.coerceAtLeast(10)

        override fun append(
            builder: StringBuilder,
            sql: String,
            variables: List<@JvmSuppressWildcards Any?>,
            variablePositions: List<@JvmSuppressWildcards Int>,
        ) {
            var cloneFrom = 0
            var paramIndex = 0
            for (index in variablePositions) {
                builder.append(sql, cloneFrom, index)
                cloneFrom = index
                builder.append(" /* ")
                val variable = variables[paramIndex]
                paramIndex++
                appendVariable(builder, variable)
                builder.append(" */")
            }
            val len = sql.length
            if (cloneFrom < len) {
                builder.append(sql, cloneFrom, len)
            }
        }

        private fun appendVariable(builder: StringBuilder, variable: Any?) {
            if (variable is DbLiteral) {
                variable.renderToComment(builder)
            } else if (variable is String) {
                val text = variable
                if (text.length > maxVariableContentLength) {
                    builder.append(text, 0, maxVariableContentLength - 3).append("...")
                } else {
                    builder.append(text)
                }
            } else if (variable is ByteArray) {
                val arr = variable
                val len = if (arr.size > maxVariableContentLength) maxVariableContentLength - 3 else arr.size
                builder.append("bytes[")
                for (i in 0 until len) {
                    if (i != 0) {
                        builder.append(", ")
                    }
                    builder.append(arr[i])
                }
                if (arr.size > maxVariableContentLength) {
                    builder.append(", ...")
                }
                builder.append(']')
            } else {
                builder.append(variable)
            }
        }

        override fun hashCode(): Int = maxVariableContentLength

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Comment
            return maxVariableContentLength == other.maxVariableContentLength
        }

        override fun toString(): String =
            "Comment{maxVariableContentLength=$maxVariableContentLength}"
    }

    private class Inline private constructor() : PrettySqlAppender() {

        override fun append(
            builder: StringBuilder,
            sql: String,
            variables: List<@JvmSuppressWildcards Any?>,
            variablePositions: List<@JvmSuppressWildcards Int>,
        ) {
            append(builder, sql, variables, variablePositions, null)
        }

        override fun append(
            builder: StringBuilder,
            sql: String,
            variables: List<@JvmSuppressWildcards Any?>,
            variablePositions: List<@JvmSuppressWildcards Int>,
            dialect: Dialect?,
        ) {
            var cloneFrom = 0
            var paramIndex = 0
            for (index in variablePositions) {
                builder.append(sql, cloneFrom, jdbcParamIndex(sql, cloneFrom, index))
                cloneFrom = index
                val variable = variables[paramIndex]
                paramIndex++
                resolveAppender(variable).append(builder, variable, dialect)
            }
            val len = sql.length
            if (cloneFrom < len) {
                builder.append(sql, cloneFrom, len)
            }
        }

        override fun hashCode(): Int = 2

        override fun equals(other: Any?): Boolean = other is Inline

        override fun toString(): String = "Inline"

        private interface VariableAppender<T> {

            fun append(builder: StringBuilder, variable: T)

            fun append(builder: StringBuilder, variable: T, dialect: Dialect?) {
                append(builder, variable)
            }
        }

        private class DbLiteralAppender : VariableAppender<DbLiteral> {

            override fun append(builder: StringBuilder, variable: DbLiteral) {
                variable.renderValue(builder)
            }
        }

        private class TypedListAppender : VariableAppender<TypedList<*>> {

            override fun append(builder: StringBuilder, variable: TypedList<*>) {
                builder.append('\'').append(variable).append('\'')
            }

            override fun append(builder: StringBuilder, variable: TypedList<*>, dialect: Dialect?) {
                if (dialect == null || !dialect.appendArrayLiteral(builder, variable)) {
                    append(builder, variable)
                }
            }
        }

        private class StringAppender : VariableAppender<String> {

            override fun append(builder: StringBuilder, variable: String) {
                builder
                    .append('\'')
                    .append(variable.replace("'", "''"))
                    .append('\'')
            }
        }

        private class BooleanAppender : VariableAppender<Boolean> {

            override fun append(builder: StringBuilder, variable: Boolean) {
                builder.append(if (variable) 1 else 0)
            }
        }

        private class CharAppender : VariableAppender<Char> {

            override fun append(builder: StringBuilder, variable: Char) {
                builder.append('\'').append(variable).append('\'')
            }
        }

        private class ByteAppender : VariableAppender<Byte> {

            override fun append(builder: StringBuilder, variable: Byte) {
                builder.append(variable.toInt())
            }
        }

        private class ShortAppender : VariableAppender<Short> {

            override fun append(builder: StringBuilder, variable: Short) {
                builder.append(variable.toInt())
            }
        }

        private class IntAppender : VariableAppender<Int> {

            override fun append(builder: StringBuilder, variable: Int) {
                builder.append(variable)
            }
        }

        private class LongAppender : VariableAppender<Long> {

            override fun append(builder: StringBuilder, variable: Long) {
                builder.append(variable)
            }
        }

        private class FloatAppender : VariableAppender<Float> {

            override fun append(builder: StringBuilder, variable: Float) {
                builder.append(variable)
            }
        }

        private class DoubleAppender : VariableAppender<Double> {

            override fun append(builder: StringBuilder, variable: Double) {
                builder.append(variable)
            }
        }

        private class DateAppender : VariableAppender<Date> {

            override fun append(builder: StringBuilder, variable: Date) {
                val format: DateFormat = SimpleDateFormat("yyyy-MM-dd HH:hh:ss")
                builder.append('\'').append(format.format(variable)).append('\'')
            }
        }

        private class SqlDateAppender : VariableAppender<java.sql.Date> {

            override fun append(builder: StringBuilder, variable: java.sql.Date) {
                val format: DateFormat = SimpleDateFormat("yyyy-MM-dd")
                builder.append('\'').append(format.format(variable)).append('\'')
            }
        }

        private class SqlTimeAppender : VariableAppender<Time> {

            override fun append(builder: StringBuilder, variable: Time) {
                val format: DateFormat = SimpleDateFormat("HH:mm:ss")
                builder.append('\'').append(format.format(variable)).append('\'')
            }
        }

        private class LocalDateAppender : VariableAppender<LocalDate> {

            override fun append(builder: StringBuilder, variable: LocalDate) {
                builder.append('\'').append(DATE_FORMATTER.format(variable)).append('\'')
            }
        }

        private class LocalDateTimeAppender : VariableAppender<LocalDateTime> {

            override fun append(builder: StringBuilder, variable: LocalDateTime) {
                builder.append('\'').append(DATE_TIME_FORMATTER.format(variable)).append('\'')
            }
        }

        private class OffsetDateTimeAppender : VariableAppender<OffsetDateTime> {

            override fun append(builder: StringBuilder, variable: OffsetDateTime) {
                builder.append('\'').append(DATE_TIME_FORMATTER.format(variable)).append('\'')
            }
        }

        private class ZonedDateTimeAppender : VariableAppender<ZonedDateTime> {

            override fun append(builder: StringBuilder, variable: ZonedDateTime) {
                builder.append('\'').append(DATE_TIME_FORMATTER.format(variable)).append('\'')
            }
        }

        private class ByteArrayAppender : VariableAppender<ByteArray> {

            override fun append(builder: StringBuilder, variable: ByteArray) {
                builder.append("0x")
                for (b in variable) {
                    builder.append(CHARS[(b.toInt() ushr 4) and 0xF])
                    builder.append(CHARS[b.toInt() and 0xF])
                }
            }

            companion object {

                private val CHARS = charArrayOf(
                    '0', '1', '2', '3', '4', '5', '6', '7', '8', '9',
                    'A', 'B', 'C', 'D', 'E', 'F',
                )
            }
        }

        companion object {

            private val APPENDER_MAP: HashMap<Class<*>, VariableAppender<*>>

            private val DATE_FORMATTER: DateTimeFormatter =
                DateTimeFormatter.ofPattern("yyyy-MM-dd")

            private val DATE_TIME_FORMATTER: DateTimeFormatter =
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

            private val ANY_APPENDER: VariableAppender<Any?> = object : VariableAppender<Any?> {
                override fun append(builder: StringBuilder, variable: Any?) {
                    builder.append('\'').append(variable).append('\'')
                }
            }

            private val DB_LITERAL_APPENDER: VariableAppender<DbLiteral> = DbLiteralAppender()

            val INSTANCE: Inline = Inline()

            init {
                val map = HashMap<Class<*>, VariableAppender<*>>()
                map[String::class.java] = StringAppender()
                map[Boolean::class.javaObjectType] = BooleanAppender()
                map[Char::class.javaObjectType] = CharAppender()
                map[Byte::class.javaObjectType] = ByteAppender()
                map[Short::class.javaObjectType] = ShortAppender()
                map[Int::class.javaObjectType] = IntAppender()
                map[Long::class.javaObjectType] = LongAppender()
                map[Float::class.javaObjectType] = FloatAppender()
                map[Double::class.javaObjectType] = DoubleAppender()
                map[Date::class.java] = DateAppender()
                map[java.sql.Date::class.java] = SqlDateAppender()
                map[java.sql.Time::class.java] = SqlTimeAppender()
                map[LocalDate::class.java] = LocalDateAppender()
                map[LocalDateTime::class.java] = LocalDateTimeAppender()
                map[OffsetDateTime::class.java] = OffsetDateTimeAppender()
                map[ZonedDateTime::class.java] = ZonedDateTimeAppender()
                map[ByteArray::class.java] = ByteArrayAppender()
                map[TypedList::class.java] = TypedListAppender()
                APPENDER_MAP = map
            }

            @Suppress("UNCHECKED_CAST")
            private fun resolveAppender(variable: Any?): VariableAppender<Any?> {
                val appender: VariableAppender<*> =
                    if (variable is DbLiteral) {
                        DB_LITERAL_APPENDER
                    } else {
                        APPENDER_MAP.getOrDefault(variable!!.javaClass, ANY_APPENDER)
                    }
                return appender as VariableAppender<Any?>
            }

            private fun jdbcParamIndex(sql: String, start: Int, stop: Int): Int {
                for (i in stop - 1 downTo start) {
                    if (sql[i] == '?') {
                        return i
                    }
                }
                return stop - 1
            }
        }
    }

    companion object {

        const val DEFAULT_MAX_VARIABLE_LENGTH: Int = 100

        private val DEAULT_COMMENT = Comment(DEFAULT_MAX_VARIABLE_LENGTH)

        @JvmStatic
        fun comment(maxVariableLength: Int): PrettySqlAppender =
            if (maxVariableLength == DEFAULT_MAX_VARIABLE_LENGTH) {
                DEAULT_COMMENT
            } else {
                Comment(maxVariableLength)
            }

        @JvmStatic
        fun inline(): PrettySqlAppender = Inline.INSTANCE
    }
}
