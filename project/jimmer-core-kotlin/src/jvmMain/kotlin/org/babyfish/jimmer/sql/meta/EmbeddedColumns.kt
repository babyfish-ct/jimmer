package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import java.util.ArrayList
import java.util.Arrays
import java.util.Collections
import java.util.HashMap
import java.util.Objects
import java.util.regex.Pattern

open class EmbeddedColumns(
    pathDataMap: Map<String, @JvmSuppressWildcards PathData>,
    type: ImmutableType
) : MultipleColumns(pathDataMap[""]!!.columnNames.toTypedArray(), true) {

    private val terminatorMap: Map<String, List<ImmutableProp>>

    private val propsArr: Array<List<ImmutableProp>?>

    private val _partialMap: Map<String, Partial>

    init {
        val map = HashMap<String, Partial>()
        val terminatorMap = HashMap<String, List<ImmutableProp>>()
        for ((key, pathData) in pathDataMap) {
            map[key] = Partial(key, pathData.columnNames, pathData.isTerminal)
            if (pathData.isTerminal) {
                val propNames = DOT_PATTERN.split(key)
                val props = ArrayList<ImmutableProp>(propNames.size)
                var t: ImmutableType? = type
                for (propName in propNames) {
                    val prop = t!!.getProp(propName)
                    props.add(prop)
                    t = prop.targetType
                }
                terminatorMap[pathData.columnNames[0]] = Collections.unmodifiableList(props)
            }
        }
        val propsArr = arrayOfNulls<List<ImmutableProp>>(size())
        for (i in propsArr.indices) {
            propsArr[i] = terminatorMap[name(i)]
        }
        this.terminatorMap = terminatorMap
        this.propsArr = propsArr
        this._partialMap = map
    }

    open fun path(columnName: String?): List<ImmutableProp>? =
        if (columnName == null) null else terminatorMap[columnName]

    open fun path(index: Int): List<ImmutableProp>? = propsArr[index]

    open fun partial(path: String?): Partial {
        val actualPath = path ?: ""
        val partial = _partialMap[actualPath]
        if (partial == null) {
            throw IllegalArgumentException(
                "Illegal embedded path \"$actualPath\""
            )
        }
        return partial
    }

    open val partialMap: Map<String, Partial>
        get() = Collections.unmodifiableMap(_partialMap)

    override val isForeignKey: Boolean
        get() = false

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        if (!super.equals(other)) return false
        other as EmbeddedColumns
        return _partialMap == other._partialMap
    }

    override fun hashCode(): Int = Objects.hash(super.hashCode(), _partialMap)

    override fun toString(): String =
        "EmbeddedColumns{" +
            "partialMap=$_partialMap, " +
            "arr=${Arrays.toString(arr)}, " +
            "embedded=$embedded" +
            "}"

    open class Partial(
        private val path: String,
        columns: List<String>,
        isTerminal: Boolean
    ) : MultipleColumns(columns.toTypedArray(), !isTerminal) {

        open fun path(): String = path

        override val isForeignKey: Boolean
            get() = false

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            if (!super.equals(other)) return false
            other as Partial
            return path == other.path
        }

        override fun hashCode(): Int = Objects.hash(super.hashCode(), path)

        override fun toString(): String =
            "Partial{" +
                "path='$path', " +
                "arr=${Arrays.toString(arr)}, " +
                "embedded=$embedded" +
                "}"
    }

    open class PathData(
        @JvmField val isTerminal: Boolean
    ) {

        @JvmField
        val columnNames: MutableList<String> = ArrayList()

        override fun toString(): String =
            (if (isTerminal) "column" else "embedded") + columnNames
    }

    companion object {

        private val DOT_PATTERN = Pattern.compile("\\.")
    }
}
