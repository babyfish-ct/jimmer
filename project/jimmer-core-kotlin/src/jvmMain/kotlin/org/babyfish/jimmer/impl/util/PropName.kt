package org.babyfish.jimmer.impl.util

import java.lang.reflect.Method
import java.lang.reflect.Modifier

class PropName private constructor(
    val text: String,
    val isRecordStyle: Boolean
) {

    companion object {

        @JvmStatic
        fun fromBeanGetter(getter: Method): PropName? {
            val returnType = getter.returnType
            if (returnType == Void.TYPE ||
                Modifier.isStatic(getter.modifiers) ||
                getter.parameters.isNotEmpty()
            ) {
                return null
            }
            return fromBeanGetterName(
                getter.name,
                returnType == Boolean::class.javaPrimitiveType
            )
        }

        @JvmStatic
        fun fromBeanGetterName(getterName: String, isBoolean: Boolean): PropName {
            if (isBoolean && getterName.startsWith("is") && getterName.length > 2) {
                return PropName(lowercaseHead(getterName.substring(2)), false)
            }
            if (getterName.startsWith("get") && getterName.length > 3) {
                return PropName(lowercaseHead(getterName.substring(3)), false)
            }
            return PropName(getterName, true)
        }

        private fun lowercaseHead(name: String): String {
            val arr = name.toCharArray()
            for (i in arr.indices) {
                val c = arr[i]
                if (Character.isUpperCase(c)) {
                    arr[i] = Character.toLowerCase(c)
                } else {
                    break
                }
            }
            return String(arr)
        }
    }
}
