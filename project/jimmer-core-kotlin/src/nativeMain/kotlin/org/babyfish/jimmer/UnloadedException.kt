package org.babyfish.jimmer

import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.compat.platformClassSimpleName
import kotlin.reflect.KClass

actual open class UnloadedException actual constructor(
    actual open val type: PlatformClass<*>,
    actual open val prop: String
) : RuntimeException("Property \"$prop\" of \"${platformClassSimpleName(type)}\" is not loaded") {

    constructor(type: KClass<*>, prop: String) : this(platformClassOf(type), prop)
}
