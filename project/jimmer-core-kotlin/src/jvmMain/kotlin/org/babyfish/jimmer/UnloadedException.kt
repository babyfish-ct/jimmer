package org.babyfish.jimmer

import org.babyfish.jimmer.compat.PlatformClass

/**
 * When getting the property value of an immutable object,
 * if the property is not loaded, this exception will be thrown.
 */
actual open class UnloadedException actual constructor(
    actual open val type: PlatformClass<*>,
    actual open val prop: String
) : RuntimeException("The property \"${type.name}.$prop\" is unloaded")
