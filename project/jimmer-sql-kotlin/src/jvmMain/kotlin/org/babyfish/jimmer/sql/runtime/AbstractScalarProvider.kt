package org.babyfish.jimmer.sql.runtime

import java.lang.reflect.Type
import java.nio.ByteBuffer
import java.util.UUID

abstract class AbstractScalarProvider<T, S> : ScalarProvider<T, S> {

    final override val scalarType: Type

    final override val sqlType: Class<S>

    constructor(scalarType: Class<T>, sqlType: Class<S>) {
        ScalarProvider.Meta.validateScalarType(scalarType)
        validateSqlType(sqlType)
        this.scalarType = scalarType
        this.sqlType = sqlType
    }

    @Suppress("UNCHECKED_CAST")
    protected constructor() {
        val meta = ScalarProvider.Meta.create(javaClass)
        this.scalarType = meta.scalarType
        this.sqlType = meta.sqlType as Class<S>
    }

    private fun validateSqlType(sqlType: Class<S>) {
        if (isJsonScalar() && String::class.java != sqlType) {
            throw IllegalArgumentException(
                "Illegal sql type \"" +
                    sqlType.name +
                    "\", json scalar provider must have String sql type"
            )
        }
    }

    internal companion object {

        @JvmField
        val UUID_BY_BYTE_ARRAY: ScalarProvider<UUID, ByteArray> =
            object : AbstractScalarProvider<UUID, ByteArray>() {
                override fun toScalar(sqlValue: ByteArray): UUID {
                    val byteBuffer = ByteBuffer.wrap(sqlValue)
                    val high = byteBuffer.long
                    val low = byteBuffer.long
                    return UUID(high, low)
                }

                override fun toSql(scalarValue: UUID): ByteArray {
                    val byteBuffer = ByteBuffer.wrap(ByteArray(16))
                    byteBuffer.putLong(scalarValue.mostSignificantBits)
                    byteBuffer.putLong(scalarValue.leastSignificantBits)
                    return byteBuffer.array()
                }

                override fun toString(): String = "ScalarProvider.UUID_BY_BYTE_ARRAY"
            }

        @JvmField
        val UUID_BY_STRING: ScalarProvider<UUID, String> =
            object : AbstractScalarProvider<UUID, String>() {
                override fun toScalar(sqlValue: String): UUID = UUID.fromString(sqlValue)

                override fun toSql(scalarValue: UUID): String = scalarValue.toString()

                override fun toString(): String = "ScalarProvider.UUID_BY_STRING"
            }
    }
}
