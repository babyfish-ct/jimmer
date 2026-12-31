package org.babyfish.jimmer

/**
 * When getting the property value of an immutable object,
 * if the property is not loaded, this exception will be thrown.
 */
open class UnloadedException(
    open val type: Class<*>,
    open val prop: String
) : RuntimeException("The property \"${type.name}.$prop\" is unloaded")
