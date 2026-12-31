package org.babyfish.jimmer.json.converter

actual open class LongListToStringListConverter actual constructor() :
    Converter<List<Long>, List<String>> {

    actual override fun output(value: List<Long>): List<String> {
        val list = ArrayList<String>(value.size)
        for (l in value) {
            list.add(l.toString())
        }
        return list
    }

    actual override fun input(jsonValue: List<String>): List<Long> {
        val list = ArrayList<Long>(jsonValue.size)
        for (s in jsonValue) {
            list.add(s.toLong())
        }
        return list
    }
}
