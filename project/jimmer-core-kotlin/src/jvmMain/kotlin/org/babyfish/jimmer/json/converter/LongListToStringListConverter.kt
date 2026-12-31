package org.babyfish.jimmer.json.converter

open class LongListToStringListConverter : Converter<List<@JvmSuppressWildcards Long>, List<@JvmSuppressWildcards String>> {

    override fun output(value: List<@JvmSuppressWildcards Long>): List<@JvmSuppressWildcards String> {
        val list = ArrayList<String>(value.size)
        for (l in value) {
            list.add(java.lang.Long.toString(l))
        }
        return list
    }

    override fun input(jsonValue: List<@JvmSuppressWildcards String>): List<@JvmSuppressWildcards Long> {
        val list = ArrayList<Long>(jsonValue.size)
        for (s in jsonValue) {
            list.add(java.lang.Long.parseLong(s))
        }
        return list
    }
}
