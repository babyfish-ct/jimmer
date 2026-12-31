package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.dialect.Dialect
import java.math.BigDecimal
import java.math.BigInteger
import java.sql.Types
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime

open class JdbcTypes {

    companion object {

        private val SQL_TYPE_MAP: Map<Class<*>, Int>

        @JvmStatic
        fun toJdbcType(type: Class<*>, dialect: Dialect): Int {
            val jdbcType = dialect.resolveJdbcType(type)
            if (jdbcType == Types.OTHER) {
                val standardJdbcType = SQL_TYPE_MAP[type]
                if (standardJdbcType != null) {
                    return standardJdbcType
                }
            }
            return jdbcType
        }

        init {
            val map = HashMap<Class<*>, Int>()
            map.put(String::class.java, Types.VARCHAR)
            map.put(Boolean::class.java, Types.BOOLEAN)
            map.put(Boolean::class.javaObjectType, Types.BOOLEAN)
            map.put(Char::class.java, Types.CHAR)
            map.put(Char::class.javaObjectType, Types.CHAR)
            map.put(Byte::class.java, Types.TINYINT)
            map.put(Byte::class.javaObjectType, Types.TINYINT)
            map.put(Short::class.java, Types.SMALLINT)
            map.put(Short::class.javaObjectType, Types.SMALLINT)
            map.put(Int::class.java, Types.INTEGER)
            map.put(Int::class.javaObjectType, Types.INTEGER)
            map.put(Long::class.java, Types.BIGINT)
            map.put(Long::class.javaObjectType, Types.BIGINT)
            map.put(Float::class.java, Types.FLOAT)
            map.put(Float::class.javaObjectType, Types.FLOAT)
            map.put(Double::class.java, Types.DOUBLE)
            map.put(Double::class.javaObjectType, Types.DOUBLE)
            map.put(BigInteger::class.java, Types.DECIMAL)
            map.put(BigDecimal::class.java, Types.DECIMAL)
            map.put(java.sql.Date::class.java, Types.DATE)
            map.put(java.sql.Time::class.java, Types.TIME)
            map.put(java.util.Date::class.java, Types.TIMESTAMP)
            map.put(LocalDate::class.java, Types.DATE)
            map.put(LocalTime::class.java, Types.TIME)
            map.put(LocalDateTime::class.java, Types.TIMESTAMP)
            map.put(OffsetDateTime::class.java, Types.TIMESTAMP_WITH_TIMEZONE)
            map.put(ZonedDateTime::class.java, Types.TIMESTAMP_WITH_TIMEZONE)
            map.put(ByteArray::class.java, Types.BINARY)
            SQL_TYPE_MAP = map
        }
    }
}
