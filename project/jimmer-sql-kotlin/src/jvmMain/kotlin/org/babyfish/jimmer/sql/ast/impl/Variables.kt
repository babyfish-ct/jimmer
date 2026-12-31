package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ScalarProviderUtils.getSqlType
import org.babyfish.jimmer.sql.ScalarProviderUtils.toSql
import org.babyfish.jimmer.sql.ast.impl.util.ArrayUtils
import org.babyfish.jimmer.sql.collection.TypedList
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.meta.Storage
import org.babyfish.jimmer.sql.runtime.DbLiteral
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.lang.reflect.Array as ReflectArray
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object Variables {

    @JvmStatic
    fun process(
        value: Any?,
        prop: ImmutableProp,
        sqlClient: JSqlClientImplementor
    ): Any =
        process(value, prop, true, sqlClient)

    @JvmStatic
    fun process(
        value: Any?,
        prop: ImmutableProp,
        applyScalarProvider: Boolean,
        sqlClient: JSqlClientImplementor
    ): Any {
        var actualValue = value
        var actualProp = prop
        if (actualValue is DbLiteral) {
            return actualValue
        }
        if (actualProp.isReference(TargetLevel.ENTITY)) {
            if (actualValue != null) {
                actualValue = (actualValue as ImmutableSpi).__get(actualProp.targetType.idProp!!.id)
            }
            actualProp = actualProp.targetType.idProp!!
        }
        if (actualProp.isEmbedded(EmbeddedLevel.SCALAR)) {
            return DbLiteral.DbValue(
                actualProp,
                handleDateTime(actualValue, sqlClient.zoneId),
                false
            )
        }
        if (applyScalarProvider) {
            val scalarProvider = sqlClient.getScalarProvider<Any, Any>(actualProp)
            val scalarValue = actualValue
            if (scalarProvider != null && scalarValue != null) {
                try {
                    actualValue = toSql(scalarValue, scalarProvider, sqlClient.dialect)
                } catch (ex: Exception) {
                    throw ExecutionException(
                        "The value \"" +
                            scalarValue +
                            "\" cannot be converted by the scalar provider \"" +
                            scalarProvider +
                            "\""
                    )
                }
            }
            if (actualValue == null) {
                return DbLiteral.DbNull(
                    if (scalarProvider != null) {
                        getSqlType(scalarProvider, sqlClient.dialect)
                    } else {
                        actualProp.returnClass
                    }
                )
            }
            if (scalarProvider != null) {
                val current = actualValue
                return if (scalarProvider.isJsonScalar()) {
                    DbLiteral.DbValue(actualProp, current, true)
                } else {
                    handleDateTime(handleArray(current, actualProp, sqlClient), sqlClient.zoneId)!!
                }
            }
        }
        if (actualValue == null) {
            return DbLiteral.DbNull(actualProp.returnClass)
        }
        var current: Any = actualValue
        if (current is Collection<*> && actualProp.isScalar(TargetLevel.ENTITY)) {
            val collection = current
            val arr = ReflectArray.newInstance(
                Classes.boxTypeOf(actualProp.elementClass),
                collection.size
            ) as Array<Any?>
            var index = 0
            for (item in collection) {
                arr[index++] = item
            }
            current = arr
        }
        return handleDateTime(handleArray(current, actualProp, sqlClient), sqlClient.zoneId)!!
    }

    private fun handleArray(
        value: Any,
        prop: ImmutableProp,
        sqlClient: JSqlClientImplementor
    ): Any {
        if (value.javaClass.isArray) {
            val storage = prop.getStorage<Storage>(sqlClient.metadataStrategy)
            if (storage is SingleColumn) {
                val sqlElementType = storage.sqlElementType
                if (sqlElementType != null) {
                    return TypedList(sqlElementType, ArrayUtils.toObject(value))
                }
            }
        }
        return value
    }

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun process(
        value: Any?,
        type: Class<*>,
        sqlClient: JSqlClientImplementor
    ): Any? {
        val scalarProvider = sqlClient.getScalarProvider<Any, Any>(type as Class<Any>)
        if (value == null) {
            return DbLiteral.DbNull(
                if (scalarProvider != null) {
                    getSqlType(scalarProvider, sqlClient.dialect)
                } else {
                    type
                }
            )
        }
        if (scalarProvider != null) {
            try {
                return toSql(value, scalarProvider, sqlClient.dialect)
            } catch (e: Exception) {
                throw ExecutionException(
                    "Cannot convert \"" +
                        value +
                        "\" by \"" +
                        scalarProvider.javaClass.name +
                        "\""
                )
            }
        }
        return handleDateTime(value, sqlClient.zoneId)!!
    }

    private fun handleDateTime(value: Any?, zoneId: ZoneId): Any? {
        if (value is Instant) {
            return Timestamp.from(value)
        }
        if (value is LocalDateTime) {
            return Timestamp.from(value.atZone(zoneId).toInstant())
        }
        if (value is LocalDate) {
            return java.sql.Date.valueOf(value)
        }
        if (value is LocalTime) {
            return java.sql.Time.valueOf(value)
        }
        if (value is java.util.Date) {
            return Timestamp(value.time)
        }
        return value
    }
}
