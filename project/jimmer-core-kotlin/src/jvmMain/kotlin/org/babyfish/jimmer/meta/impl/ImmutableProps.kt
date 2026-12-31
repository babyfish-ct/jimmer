package org.babyfish.jimmer.meta.impl

import org.babyfish.jimmer.impl.util.StringUtil
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import java.lang.reflect.Method

class ImmutableProps private constructor() {

    companion object {

        @JvmStatic
        fun get(type: ImmutableType, method: Method): ImmutableProp {
            val prop = tryGet(type, method)
            if (prop == null) {
                throw IllegalArgumentException("There is no jimmer property for $method")
            }
            return prop
        }

        @JvmStatic
        fun tryGet(type: ImmutableType, method: Method): ImmutableProp? {
            val initialName = StringUtil.propName(method.name, false) ?: method.name
            var propName: String? = initialName
            var prop: ImmutableProp? = type.props[initialName]
            if (prop == null && (method.returnType == Boolean::class.javaPrimitiveType || method.returnType == Boolean::class.javaObjectType)) {
                propName = StringUtil.propName(method.name, true)
                val name = propName
                prop = if (name != null) type.props[name] else null
            }
            val searchName = propName
            if (prop == null && searchName != null) {
                var conflict = false
                for (p in type.props.values) {
                    if (p.name.equals(searchName, ignoreCase = true)) {
                        if (prop == null) {
                            prop = p
                        } else {
                            conflict = true
                        }
                    }
                }
                if (conflict) {
                    prop = null
                }
            }
            return prop
        }
    }
}
