package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.lang.Generics
import java.lang.reflect.Type
import java.util.ArrayList
import java.util.HashMap
import java.util.HashSet

class RuntimeExceptionTranslator private constructor(
    private val items: Array<Item>,
) : ExceptionTranslator<Exception> {

    override fun translate(exception: Exception, args: ExceptionTranslator.Args?): Exception? {
        val handledTypes = HashSet<Class<*>>()
        var current = exception
        while (true) {
            val translated = translate(current, args, handledTypes)
            if (translated === current) {
                return translated
            }
            current = translated
        }
    }

    private fun translate(
        exception: Exception,
        args: ExceptionTranslator.Args?,
        handledTypes: MutableSet<Class<*>>,
    ): Exception {
        val type = exception.javaClass
        for (item in items) {
            if (item.type.isAssignableFrom(type) && handledTypes.add(type)) {
                val translated = item.translator.translate(exception, args)
                if (translated != null && translated !== exception) {
                    return translated
                }
            }
        }
        return exception
    }

    private class Item(
        val type: Class<out Exception>,
        val translator: ExceptionTranslator<Exception>,
    )

    companion object {

        @JvmStatic
        fun of(translators: Collection<ExceptionTranslator<*>>?): RuntimeExceptionTranslator? {
            if (translators == null) {
                return null
            }
            val nonNullTranslators = ArrayList<ExceptionTranslator<*>>()
            for (translator in translators) {
                if (translator is RuntimeExceptionTranslator) {
                    for (item in translator.items) {
                        nonNullTranslators.add(item.translator)
                    }
                } else if (translator != null) {
                    nonNullTranslators.add(translator)
                }
            }
            if (nonNullTranslators.isEmpty()) {
                return null
            }
            // Don't optimize when size is `1` because only `RuntimeExceptionTranslator` has type checking
            val itemMap = HashMap<Class<*>, Item>()
            for (translator in nonNullTranslators) {
                if (translator is RuntimeExceptionTranslator) {
                    for (oldItem in translator.items) {
                        itemMap[oldItem.type] = oldItem
                    }
                } else {
                    val item = Item(
                        exceptionType(translator),
                        translator as ExceptionTranslator<Exception>
                    )
                    itemMap[item.type] = item
                }
            }
            val items = itemMap.values.toTypedArray()
            val size = items.size
            for (i in 0 until size) {
                for (ii in i + 1 until size) {
                    if (items[i].type.isAssignableFrom(items[ii].type)) {
                        val item = items[i]
                        items[i] = items[ii]
                        items[ii] = item
                    }
                }
            }
            return RuntimeExceptionTranslator(items)
        }

        private fun exceptionType(translator: ExceptionTranslator<*>): Class<out Exception> {
            val types: Array<Type> =
                Generics.getTypeArguments(translator.javaClass, ExceptionTranslator::class.java)
            if (types.isEmpty()) {
                throw IllegalArgumentException(
                    "Illegal exception translator type \"" +
                        translator.javaClass.name +
                        "\", it does not specify the type argument of \"" +
                        ExceptionTranslator::class.java.name +
                        "\""
                )
            }
            val type = types[0]
            if (type !is Class<*>) {
                throw IllegalArgumentException(
                    "Illegal exception translator type \"" +
                        translator.javaClass.name +
                        "\", it specifies the type argument of \"" +
                        ExceptionTranslator::class.java.name +
                        "\" but that type is not class type"
                )
            }
            val exceptionType = type
            if (!Exception::class.java.isAssignableFrom(exceptionType)) {
                throw IllegalArgumentException(
                    "Illegal exception translator type \"" +
                        translator.javaClass.name +
                        "\", it specifies the type argument of \"" +
                        ExceptionTranslator::class.java.name +
                        "\" as \"" +
                        exceptionType.name +
                        "\", but it is not derived type of \"" +
                        RuntimeException::class.java.name +
                        "\""
                )
            }
            if (exceptionType == Exception::class.java || exceptionType == RuntimeException::class.java) {
                throw IllegalArgumentException(
                    "Illegal exception translator type \"" +
                        translator.javaClass.name +
                        "\", it specifies the type argument of \"" +
                        ExceptionTranslator::class.java.name +
                        "\" as \"" +
                        exceptionType.name +
                        "\", that type is too general, please specify a more specific exception type"
                )
            }
            @Suppress("UNCHECKED_CAST")
            return exceptionType as Class<out Exception>
        }
    }
}
