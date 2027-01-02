package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.JSqlClient
import java.util.ArrayList
import java.util.Arrays
import java.util.Collections

actual class ExecutorContext private constructor(
    val primaryElement: StackTraceElement,
    val matchedElements: List<StackTraceElement>,
    val elements: List<StackTraceElement>
) {

    companion object {

        @JvmStatic
        fun create(sqlClient: JSqlClient): ExecutorContext? {
            val prefixes: List<String>? = (sqlClient as JSqlClientImplementor).executorContextPrefixes
            if (prefixes == null) {
                return null
            }
            val elements = Thread.currentThread().stackTrace
            val matchedElements = ArrayList<StackTraceElement>()
            for (element in elements) {
                if (element.lineNumber >= 0) {
                    for (prefix in prefixes) {
                        if (element.className.startsWith(prefix)) {
                            matchedElements.add(element)
                            break
                        }
                    }
                }
            }
            if (matchedElements.isEmpty()) {
                return null
            }
            return ExecutorContext(
                matchedElements[0],
                Collections.unmodifiableList(matchedElements),
                Collections.unmodifiableList(
                    Arrays.asList(*elements)
                )
            )
        }
    }
}
