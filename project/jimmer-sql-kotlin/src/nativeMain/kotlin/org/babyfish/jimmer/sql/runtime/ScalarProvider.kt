package org.babyfish.jimmer.sql.runtime

import kotlin.jvm.JvmField
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.compat.PlatformClass

/**
 * Native scalar provider contract. JVM exposes java.lang.reflect.Type for the
 * scalar type; Native uses the platform-neutral [PlatformClass] token.
 */
interface ScalarProvider<T, S> {

    val scalarType: PlatformClass<*>
    val sqlType: PlatformClass<S>

    fun toScalar(sqlValue: S): T
    fun toSql(scalarValue: T): S

    fun getHandledProps(): Collection<ImmutableProp>? = null

    fun isJsonScalar(): Boolean = false

    fun reader(): Reader<S>? = null
}

abstract class AbstractScalarProvider<T, S>(
    final override val scalarType: PlatformClass<*>,
    final override val sqlType: PlatformClass<S>
) : ScalarProvider<T, S> {

    init {
        if (isJsonScalar() && sqlType.getName() != String::class.qualifiedName) {
            throw IllegalArgumentException(
                "Illegal sql type \"${sqlType.getName()}\", json scalar provider must have String sql type"
            )
        }
    }
}
