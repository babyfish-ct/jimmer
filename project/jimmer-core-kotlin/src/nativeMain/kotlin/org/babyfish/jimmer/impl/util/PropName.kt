package org.babyfish.jimmer.impl.util
import kotlin.jvm.JvmStatic

/**
 * Native subset of PropName. JVM additionally exposes Method-based bean getter
 * inspection through reflection.
 */
class PropName private constructor(
    val text: String,
    val isRecordStyle: Boolean
) {

    companion object {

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
            val chars = name.toCharArray()
            for (i in chars.indices) {
                val c = chars[i]
                if (c in 'A'..'Z') {
                    chars[i] = c.lowercaseChar()
                } else {
                    break
                }
            }
            return chars.concatToString()
        }
    }
}
