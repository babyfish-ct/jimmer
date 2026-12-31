package org.babyfish.jimmer

import org.babyfish.jimmer.compat.PlatformClass

/**
 * When getting the property value of an immutable object,
 * if the property is not loaded, this exception will be thrown.
 */
expect open class UnloadedException {
    open val type: PlatformClass<*>
    open val prop: String

    constructor(type: PlatformClass<*>, prop: String)
}
