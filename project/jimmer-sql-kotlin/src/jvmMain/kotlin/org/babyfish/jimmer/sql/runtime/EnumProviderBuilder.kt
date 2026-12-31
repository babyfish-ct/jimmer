package org.babyfish.jimmer.sql.runtime

import java.util.HashMap
import java.util.function.Function

class EnumProviderBuilder<E : Enum<E>, S : Any> private constructor(
    private val enumType: Class<E>,
    private val sqlType: Class<S>,
    private val defaultSqlValueMapper: Function<E, S>
) {

    private val sqlMap: MutableMap<E, S> = HashMap<E, S>()

    fun map(enumValue: E, sqlValue: S): EnumProviderBuilder<E, S> {
        if ((sqlMap as java.util.Map<E, S>).containsValue(enumValue)) {
            throw IllegalStateException("'\${enumValue}' has been mapped")
        }
        sqlMap[enumValue] = sqlValue
        return this
    }

    fun build(): EnumProvider<E, S> {
        val sqlMap = HashMap(this.sqlMap)
        for (enumValue in enumType.enumConstants!!) {
            sqlMap.computeIfAbsent(enumValue, defaultSqlValueMapper)
        }
        val enumMap = HashMap<S, E>()
        for ((enumValue, sqlValue) in sqlMap) {
            val conflictEnum = enumMap.put(sqlValue, enumValue)
            if (conflictEnum != null) {
                throw IllegalStateException(
                    "Both '" +
                        enumValue +
                        "' and '" +
                        conflictEnum +
                        "' are mapped as '" +
                        sqlValue +
                        "'"
                )
            }
        }
        return EnumProvider(
            enumType,
            sqlType,
            enumMap,
            sqlMap
        )
    }

    class EnumProvider<E : Enum<E>, S : Any>(
        enumType: Class<E>,
        sqlType: Class<S>,
        private val enumMap: Map<S, E>,
        private val sqlMap: Map<E, S>
    ) : AbstractScalarProvider<E, S>(enumType, sqlType) {

        override fun toScalar(sqlValue: S): E {
            val scalarValue = enumMap[sqlValue]
            if (scalarValue == null) {
                throw IllegalArgumentException(
                    "Cannot resolve '" +
                        scalarType +
                        "' by the value '" +
                        sqlValue +
                        "'"
                )
            }
            return scalarValue
        }

        override fun toSql(enumValue: E): S {
            val sqlValue = sqlMap[enumValue]
            if (sqlValue == null) {
                throw AssertionError(
                    "Internal bug: Enum can be converted to sql value absolutely"
                )
            }
            return sqlValue
        }
    }

    companion object {

        @JvmStatic
        fun <E : Enum<E>, S : Any> of(
            enumType: Class<E>,
            sqlType: Class<S>,
            defaultSqlValueMapper: Function<E, S>
        ): EnumProviderBuilder<E, S> =
            EnumProviderBuilder(enumType, sqlType, defaultSqlValueMapper)
    }
}
