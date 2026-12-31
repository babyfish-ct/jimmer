package org.babyfish.jimmer.json.converter

actual open class LongListToStringListConverter actual constructor() :
    Converter<List<@JvmSuppressWildcards Long>, List<@JvmSuppressWildcards String>> {

    actual override fun output(
        value: List<@JvmSuppressWildcards Long>
    ): List<@JvmSuppressWildcards String> {
        val list = ArrayList<String>(value.size)
        for (l in value) {
            list.add(l.toString())
        }
        return list
    }

    actual override fun input(
        jsonValue: List<@JvmSuppressWildcards String>
    ): List<@JvmSuppressWildcards Long> {
        val list = ArrayList<Long>(jsonValue.size)
        for (s in jsonValue) {
            list.add(s.toLong())
        }
        return list
    }
}
