package org.babyfish.jimmer.client.meta

import java.util.ArrayList
import java.util.Arrays
import java.util.Collections
import java.util.regex.Pattern

@Suppress("UNCHECKED_CAST")
open class TypeName private constructor(
    rawPackageName: String?,
    rawSimpleNames: List<String>,
    rawTypeVariable: String?
) : Comparable<TypeName> {

    private constructor(packageName: String?, simpleName: String) :
        this(packageName, Collections.singletonList(simpleName), null)

    private constructor(packageName: String?, simpleNames: List<@JvmSuppressWildcards String>) :
        this(packageName, simpleNames, null)

    open val packageName: String? =
        if (rawPackageName != null && rawPackageName.isNotEmpty()) rawPackageName else null

    open val simpleNames: List<String> =
        Collections.unmodifiableList(rawSimpleNames as MutableList<String>)

    open val typeVariable: String? = rawTypeVariable

    private var javaString: String? = null

    private var jvmString: String? = null

    open val isPrimitive: Boolean
        get() {
            if (packageName == null && simpleNames.size == 1) {
                when (simpleNames[0]) {
                    "boolean",
                    "char",
                    "byte",
                    "short",
                    "int",
                    "long",
                    "float",
                    "double" -> return true
                }
            }
            return false
        }

    open val isGenerationRequired: Boolean
        get() {
            val text = toString()
            return when (text) {
                "boolean",
                "char",
                "byte",
                "short",
                "int",
                "long",
                "float",
                "double",
                "java.lang.Object",
                "java.io.Closeable",
                "java.lang.AutoCloseable",
                "java.lang.Enum",
                "java.lang.Class",
                "java.math.BigDecimal",
                "java.math.BigInteger",
                "java.util.Iterable",
                "java.util.Collection",
                "java.util.List",
                "java.util.Set",
                "java.util.SortedSet",
                "java.util.NavigableSet",
                "java.util.SequencedSet",
                "java.util.Map",
                "java.util.SortedMap",
                "java.util.NavigableMap",
                "java.util.SequencedMap",
                "java.lang.String",
                "java.util.UUID",
                "java.util.Date",
                "java.sql.Date",
                "java.sql.Time",
                "java.sql.Timestamp",
                "java.time.Instant",
                "java.time.LocalTime",
                "java.time.LocalDate",
                "java.time.LocalDateTime",
                "java.time.OffsetDateTime",
                "java.time.ZonedDateTime" -> false
                else -> !text.startsWith("<")
            }
        }

    open fun typeVariable(typeVariable: String): TypeName =
        TypeName(packageName, ArrayList(simpleNames), typeVariable)

    open fun box(): TypeName = this

    override fun compareTo(other: TypeName): Int = toString().compareTo(other.toString())

    override fun hashCode(): Int = toString().hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        val typeName = other as TypeName
        return toString() == typeName.toString()
    }

    override fun toString(): String = toString(false)

    open fun toString(jvmStyle: Boolean): String {
        return if (jvmStyle) {
            jvmString ?: toStringImpl(true).also { jvmString = it }
        } else {
            javaString ?: toStringImpl(false).also { javaString = it }
        }
    }

    private fun toStringImpl(jvmStyle: Boolean): String {
        val builder = StringBuilder()
        if (typeVariable != null) {
            builder.append('<')
        }
        if (packageName != null && packageName!!.isNotEmpty()) {
            builder.append(packageName)
            builder.append('.')
        }
        var addDot = false
        for (simpleName in simpleNames) {
            if (addDot) {
                builder.append(if (jvmStyle) '$' else '.')
            } else {
                addDot = true
            }
            builder.append(simpleName)
        }
        if (typeVariable != null) {
            builder.append("::").append(typeVariable).append('>')
        }
        return builder.toString()
    }

    companion object {

        @JvmField
        val VOID: TypeName = TypeName(null, "void")

        @JvmField
        val BOOLEAN: TypeName = object : TypeName(null, "boolean") {
            override fun box(): TypeName = TypeName("java.lang", "Boolean")
        }

        @JvmField
        val CHAR: TypeName = object : TypeName(null, "char") {
            override fun box(): TypeName = TypeName("java.lang", "Character")
        }

        @JvmField
        val BYTE: TypeName = object : TypeName(null, "byte") {
            override fun box(): TypeName = TypeName("java.lang", "Byte")
        }

        @JvmField
        val SHORT: TypeName = object : TypeName(null, "short") {
            override fun box(): TypeName = TypeName("java.lang", "Short")
        }

        @JvmField
        val INT: TypeName = object : TypeName(null, "int") {
            override fun box(): TypeName = TypeName("java.lang", "Integer")
        }

        @JvmField
        val LONG: TypeName = object : TypeName(null, "long") {
            override fun box(): TypeName = TypeName("java.lang", "Long")
        }

        @JvmField
        val FLOAT: TypeName = object : TypeName(null, "float") {
            override fun box(): TypeName = TypeName("java.lang", "Float")
        }

        @JvmField
        val DOUBLE: TypeName = object : TypeName(null, "double") {
            override fun box(): TypeName = TypeName("java.lang", "Double")
        }

        @JvmField
        val OBJECT: TypeName = TypeName("java.lang", "Object")

        @JvmField
        val STRING: TypeName = TypeName("java.lang", "String")

        @JvmField
        val LIST: TypeName = TypeName("java.util", "List")

        @JvmField
        val MAP: TypeName = TypeName("java.util", "Map")

        @JvmField
        val OPTIONAL: TypeName = TypeName("java.util", "Optional")

        private val DOLLAR_PATTERN: Pattern = Pattern.compile("""\$""")

        @JvmStatic
        fun of(packageName: String?, simpleNames: List<@JvmSuppressWildcards String>): TypeName {
            if (packageName != null && packageName.isNotEmpty() && simpleNames.size == 1) {
                when (packageName + '.' + simpleNames[0]) {
                    "void",
                    "kotlin.Unit",
                    "kotlin.Nothing" -> return VOID
                    "boolean",
                    "java.lang.Boolean",
                    "kotlin.Boolean" -> return BOOLEAN
                    "char",
                    "java.lang.Character",
                    "kotlin.Char" -> return CHAR
                    "byte",
                    "java.lang.Byte",
                    "kotlin.Byte" -> return BYTE
                    "short",
                    "java.lang.Short",
                    "kotlin.Short" -> return SHORT
                    "int",
                    "java.lang.Integer",
                    "kotlin.Int" -> return INT
                    "long",
                    "java.lang.Long",
                    "kotlin.Long" -> return LONG
                    "float",
                    "java.lang.Float",
                    "kotlin.Float" -> return FLOAT
                    "double",
                    "java.lang.Double",
                    "kotlin.Double" -> return DOUBLE
                    "java.lang.Object",
                    "kotlin.Any" -> return OBJECT
                    "java.lang.String",
                    "kotlin.String" -> return STRING
                    "java.util.Iterable",
                    "java.util.Collection",
                    "java.util.List",
                    "java.util.Set",
                    "java.util.SortedSet",
                    "java.util.NavigableSet",
                    "java.util.SequencedSet",
                    "kotlin.collections.Iterable",
                    "kotlin.collections.Collection",
                    "kotlin.collections.List",
                    "kotlin.collections.Set",
                    "kotlin.collections.MutableIterable",
                    "kotlin.collections.MutableCollection",
                    "kotlin.collections.MutableList",
                    "kotlin.collections.MutableSet",
                    "kotlin.Array" -> return LIST
                    "java.util.Map",
                    "java.util.SortedMap",
                    "java.util.NavigableMap",
                    "java.util.SequencedMap",
                    "kotlin.collections.Map",
                    "kotlin.collections.MutableMap" -> return MAP
                }
            }
            return TypeName(packageName, simpleNames)
        }

        @JvmStatic
        fun of(type: Class<*>): TypeName {
            val pkg = type.`package`
            val simpleNames = ArrayList<String>()
            var current: Class<*>? = type
            while (current != null) {
                simpleNames.add(0, current.simpleName)
                current = current.declaringClass
            }
            return of(pkg?.name, simpleNames)
        }

        @JvmStatic
        fun parse(value: String): TypeName {
            var text = value
            val typeVariable: String?
            if (text.startsWith("<")) {
                val scopeIndex = text.lastIndexOf("::")
                typeVariable = text.substring(scopeIndex + 2, text.length - 1)
                text = text.substring(1, scopeIndex)
            } else {
                typeVariable = null
            }

            val packageName: String?
            val lastDotIndex = text.lastIndexOf('.')
            if (lastDotIndex != -1) {
                packageName = text.substring(0, lastDotIndex)
                text = text.substring(lastDotIndex + 1)
            } else {
                packageName = null
            }

            val simpleNames = Collections.unmodifiableList(
                Arrays.asList(*DOLLAR_PATTERN.split(text))
            )
            return TypeName(packageName, simpleNames, typeVariable)
        }
    }
}
