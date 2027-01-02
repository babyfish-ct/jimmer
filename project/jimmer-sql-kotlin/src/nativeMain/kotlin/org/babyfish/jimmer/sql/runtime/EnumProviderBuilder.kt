package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf
import kotlin.reflect.KClass

class EnumProviderBuilder<E : Enum<E>, S : Any> constructor(
    private val enumType: KClass<E>,
    private val enumValues: List<E>,
    private val sqlType: PlatformClass<S>,
    private val defaultSqlValueMapper: (E) -> S
) {

    private val sqlMap: MutableMap<E, S> = linkedMapOf()

    fun map(enumValue: E, sqlValue: S): EnumProviderBuilder<E, S> {
        if (sqlMap.containsKey(enumValue)) {
            throw IllegalStateException("'$enumValue' has been mapped")
        }
        sqlMap[enumValue] = sqlValue
        return this
    }

    fun build(): EnumProvider<E, S> {
        val resolvedSqlMap = linkedMapOf<E, S>()
        for (enumValue in enumValues) {
            resolvedSqlMap[enumValue] = sqlMap[enumValue] ?: defaultSqlValueMapper(enumValue)
        }
        val enumMap = linkedMapOf<S, E>()
        for ((enumValue, sqlValue) in resolvedSqlMap) {
            val conflict = enumMap.put(sqlValue, enumValue)
            if (conflict != null) {
                throw IllegalStateException(
                    "Both '$enumValue' and '$conflict' are mapped as '$sqlValue'"
                )
            }
        }
        return EnumProvider(
            enumType,
            sqlType,
            enumMap,
            resolvedSqlMap
        )
    }

    class EnumProvider<E : Enum<E>, S : Any>(
        enumType: KClass<E>,
        sqlType: PlatformClass<S>,
        private val enumMap: Map<S, E>,
        private val sqlMap: Map<E, S>
    ) : AbstractScalarProvider<E, S>(
        @Suppress("UNCHECKED_CAST")
        (platformClassOf(enumType) as PlatformClass<*>),
        sqlType
    ) {
        override fun toScalar(sqlValue: S): E =
            enumMap[sqlValue] ?: throw IllegalArgumentException(
                "Cannot resolve '${scalarType.getName()}' by the value '$sqlValue'"
            )

        override fun toSql(scalarValue: E): S =
            sqlMap[scalarValue] ?: throw AssertionError(
                "Internal bug: Enum can be converted to sql value absolutely"
            )
    }

    companion object {
        inline fun <reified E : Enum<E>, S : Any> of(
            enumType: KClass<E>,
            sqlType: PlatformClass<*>,
            noinline defaultSqlValueMapper: (E) -> S
        ): EnumProviderBuilder<E, S> =
            EnumProviderBuilder(
                enumType,
                enumValues<E>().toList(),
                @Suppress("UNCHECKED_CAST")
                (sqlType as PlatformClass<S>),
                defaultSqlValueMapper
            )

        inline fun <reified E : Enum<E>, S : Any> of(
            enumType: KClass<E>,
            sqlType: KClass<S>,
            noinline defaultSqlValueMapper: (E) -> S
        ): EnumProviderBuilder<E, S> =
            of(
                enumType,
                @Suppress("UNCHECKED_CAST")
                (platformClassOf(sqlType) as PlatformClass<S>),
                defaultSqlValueMapper
            )
    }
}
