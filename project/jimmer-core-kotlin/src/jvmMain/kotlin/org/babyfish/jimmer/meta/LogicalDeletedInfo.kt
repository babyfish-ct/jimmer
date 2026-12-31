package org.babyfish.jimmer.meta

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.impl.util.GenericValidator
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.sql.Default
import org.babyfish.jimmer.sql.JoinTable
import org.babyfish.jimmer.sql.LogicalDeleted
import org.babyfish.jimmer.sql.meta.LogicalDeletedLongGenerator
import org.babyfish.jimmer.sql.meta.LogicalDeletedUUIDGenerator
import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator
import org.babyfish.jimmer.sql.meta.impl.MetadataLiterals
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.Objects
import java.util.UUID
import java.util.function.Supplier

actual class LogicalDeletedInfo private constructor(
    val prop: ImmutableProp,
    val columnName: String?,
    val type: Class<*>,
    val action: Action,
    private val value: Any?,
    val generatorType: Class<out LogicalDeletedValueGenerator<*>>?,
    val generatorRef: String?,
    private val initializedValueRef: Ref<Any?>?
) {

    private constructor(base: LogicalDeletedInfo, prop: ImmutableProp) : this(
        prop,
        base.columnName,
        base.type,
        base.action,
        base.value,
        base.generatorType,
        base.generatorRef,
        base.initializedValueRef
    ) {
        if (base.prop.name != prop.name ||
            !base.prop.declaringType.isAssignableFrom(prop.declaringType)
        ) {
            throw IllegalArgumentException("\"$prop\" does not hide \"${base.prop}\"")
        }
    }

    fun to(prop: ImmutableProp): LogicalDeletedInfo {
        if (this.prop === prop) {
            return this
        }
        return LogicalDeletedInfo(this, prop)
    }

    fun isDeleted(value: Any?): Boolean {
        return when (val reversedAction = action.reversed()) {
            is Action.Eq -> reversedAction.value!!.equals(value)
            is Action.Ne -> !reversedAction.value!!.equals(value)
            is Action.IsNull -> value == null
            is Action.IsNotNull -> value != null
            else -> throw AssertionError("Internal bug: Unexpected logical deletion action: $reversedAction")
        }
    }

    fun generateValue(): Any? {
        if (generatorType != null || generatorRef != null) {
            throw AssertionError("Internal bug, cannot generate value, please use generator")
        }
        if (value is Supplier<*>) {
            return value.get()
        }
        return value
    }

    val isInitializedValueSupported: Boolean
        get() = initializedValueRef != null

    fun allocateInitializedValue(): Any? {
        val ref = initializedValueRef ?: throw IllegalArgumentException(
            "The initialized value of the logical deleted column for \"" +
                (if (columnName != null) "The middle table of \"$prop\"" else prop.toString()) +
                "\" is not supported"
        )
        val value = ref.value
        return if (value is Supplier<*>) value.get() else value
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as LogicalDeletedInfo
        if (prop != other.prop) return false
        if (columnName != other.columnName) return false
        if (action != other.action) return false
        if (value != other.value) return false
        if (generatorType != other.generatorType) return false
        return generatorRef == other.generatorRef
    }

    override fun hashCode(): Int {
        var result = prop.hashCode()
        result = 31 * result + (columnName?.hashCode() ?: 0)
        result = 31 * result + action.hashCode()
        result = 31 * result + (value?.hashCode() ?: 0)
        result = 31 * result + (generatorType?.hashCode() ?: 0)
        result = 31 * result + (generatorRef?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        "LogicalDeletedInfo{prop=$prop, columnName='$columnName', action=$action, " +
            "value=$value, generatorType=$generatorType, generatorRef='$generatorRef'}"

    abstract class Action {

        abstract fun reversed(): Action

        class Eq(val value: Any?) : Action() {
            private var reversed: Action? = null

            override fun reversed(): Action =
                reversed ?: Ne(value).also { reversed = it }
        }

        class Ne(val value: Any?) : Action() {
            private var reversed: Action? = null

            override fun reversed(): Action =
                reversed ?: Eq(value).also { reversed = it }
        }

        class IsNull private constructor() : Action() {
            override fun reversed(): Action = IsNotNull.INSTANCE

            companion object {
                @JvmField
                val INSTANCE: IsNull = IsNull()
            }
        }

        class IsNotNull private constructor() : Action() {
            override fun reversed(): Action = IsNull.INSTANCE

            companion object {
                @JvmField
                val INSTANCE: IsNotNull = IsNotNull()
            }
        }
    }

    companion object {

        private val NOW_SUPPLIER_MAP: Map<Class<*>, Supplier<Any>> = mapOf<Class<*>, Supplier<Any>>(
            java.util.Date::class.java to Supplier<Any> { java.util.Date() },
            java.sql.Date::class.java to Supplier<Any> { java.sql.Date(System.currentTimeMillis()) },
            java.sql.Time::class.java to Supplier<Any> { java.sql.Timestamp(System.currentTimeMillis()) },
            java.sql.Timestamp::class.java to Supplier<Any> { java.sql.Timestamp(System.currentTimeMillis()) },
            LocalDateTime::class.java to Supplier<Any> { LocalDateTime.now() },
            LocalDate::class.java to Supplier<Any> { LocalDate.now() },
            LocalTime::class.java to Supplier<Any> { LocalTime.now() },
            OffsetDateTime::class.java to Supplier<Any> { OffsetDateTime.now() },
            ZonedDateTime::class.java to Supplier<Any> { ZonedDateTime.now() },
            Instant::class.java to Supplier<Any> { Instant.now() }
        )

        @JvmStatic
        fun of(prop: ImmutableProp): LogicalDeletedInfo? {
            val deleted = prop.getAnnotation(LogicalDeleted::class.java)
            var deletedFilter: JoinTable.LogicalDeletedFilter? = null
            val filteredProp = prop.mappedBy ?: prop
            val joinTable = filteredProp.getAnnotation(JoinTable::class.java)
            if (joinTable != null) {
                val df = joinTable.logicalDeletedFilter
                if (df.columnName == "<illegal-column-name>") {
                    deletedFilter = null
                } else if (df.columnName.isEmpty()) {
                    throw ModelException(
                        prefix(prop, deleted) +
                            "the \"columnName\" of " +
                            annotation(deleted) +
                            "cannot be empty"
                    )
                } else {
                    deletedFilter = df
                }
            }
            val filter = deletedFilter
            if (deleted == null && filter == null) {
                return null
            }
            val returnType: Class<*> = if (filter != null) filter.type.java else prop.elementClass
            if (filter != null) {
                if (returnType.isPrimitive && filter.nullable) {
                    throw ModelException(
                        prefix(prop, deleted) +
                            type(deleted) +
                            "is primitive type so that the `nullable` of " +
                            annotation(deleted) +
                            "must be false"
                    )
                }
                if (Classes.primitiveTypeOf(returnType) != returnType && !filter.nullable) {
                    throw ModelException(
                        prefix(prop, deleted) +
                            type(deleted) +
                            "is boxed type so that the `nullable` of " +
                            annotation(deleted) +
                            "must be true"
                    )
                }
            }
            val isNullable = if (deleted != null) prop.isNullable else filter!!.nullable
            if (returnType != Boolean::class.javaPrimitiveType &&
                returnType != Int::class.javaPrimitiveType &&
                returnType != Long::class.javaPrimitiveType &&
                returnType != Long::class.javaObjectType &&
                returnType != UUID::class.java &&
                !returnType.isEnum &&
                !NOW_SUPPLIER_MAP.containsKey(returnType)
            ) {
                throw ModelException(
                    prefix(prop, deleted) +
                        type(deleted) +
                        "must be boolean, int, enum, long, Long, uuid or time"
                )
            }
            if (!isNullable && NOW_SUPPLIER_MAP.containsKey(returnType)) {
                throw ModelException(
                    prefix(prop, deleted) +
                        type(deleted) +
                        "is " +
                        returnType.name +
                        "\" so that the argument `nullable` must be true"
                )
            }
            var initializedText: String? = null
            if (filter != null) {
                val v = filter.initializedValue
                if (v.isNotEmpty()) {
                    initializedText = v
                }
            } else {
                val dft = prop.getAnnotation(Default::class.java)
                if (dft != null && dft.value.isNotEmpty()) {
                    initializedText = dft.value
                }
            }

            var valueText: String? = if (deleted != null) deleted.value else filter!!.value
            if (valueText!!.isEmpty()) {
                valueText = null
            } else if (initializedText != null && initializedText == valueText) {
                throw ModelException(
                    prefix(prop, deleted) +
                        type(deleted) +
                        "is " +
                        returnType.name +
                        "\" so that it cannot be nullable"
                )
            }

            var generatorType: Class<out LogicalDeletedValueGenerator<*>>? =
                if (deleted != null) deleted.generatorType.java else filter!!.generatorType.java
            if (generatorType == LogicalDeletedValueGenerator.None::class.java) {
                generatorType = null
            }
            var generatorRef: String? =
                if (deleted != null) deleted.generatorRef else filter!!.generatorRef
            if (generatorRef!!.isEmpty()) {
                generatorRef = null
            }

            if (valueText != null && generatorType != null) {
                throw ModelException(
                    prefix(prop, deleted) +
                        "`value` and `generatorType` of " +
                        annotation(deleted) +
                        "cannot be specified at the same time"
                )
            }
            if (valueText != null && generatorRef != null) {
                throw ModelException(
                    prefix(prop, deleted) +
                        "`value` and `generatorRef` of " +
                        annotation(deleted) +
                        "cannot be specified at the same time"
                )
            }
            if (generatorType != null && generatorRef != null) {
                throw ModelException(
                    prefix(prop, deleted) +
                        "`generatorType` and `generatorRef` of " +
                        annotation(deleted) +
                        "cannot be specified at the same time"
                )
            }

            val value = if (valueText != null) parseValue(prop, valueText!!, returnType) else null
            var initializeValueRef: Ref<Any?>? = if (initializedText != null) {
                Ref.of<Any?>(MetadataLiterals.valueOf(returnType, true, initializedText))
            } else {
                null
            }
            if (initializeValueRef == null) {
                if (value != null) {
                    if (value is Boolean) {
                        initializeValueRef = Ref.of<Any?>(!value)
                    } else if (value is Int && value != 0) {
                        initializeValueRef = Ref.of<Any?>(0)
                    } else if (value is Long && value != 0L) {
                        initializeValueRef = Ref.of<Any?>(0L)
                    } else if (value is Enum<*> && value.javaClass.enumConstants?.size == 2) {
                        val name = value.name
                        val constants = value.javaClass.enumConstants!!
                        for (constant in constants) {
                            if ((constant as Enum<*>).name != name) {
                                initializeValueRef = Ref.of<Any?>(constant)
                                break
                            }
                        }
                    } else if (valueText == "null" && NOW_SUPPLIER_MAP.containsKey(returnType)) {
                        initializeValueRef = Ref.of<Any?>(MetadataLiterals.valueOf(returnType, isNullable, "now"))
                    } else if (valueText == "now" && isNullable) {
                        initializeValueRef = Ref.of<Any?>(null)
                    }
                } else {
                    if (isNullable) {
                        initializeValueRef = Ref.of<Any?>(null)
                    } else if (returnType == Boolean::class.javaPrimitiveType) {
                        initializeValueRef = Ref.of<Any?>(false)
                    } else if (returnType == Int::class.javaPrimitiveType) {
                        initializeValueRef = Ref.of<Any?>(0)
                    } else if (returnType == Long::class.javaPrimitiveType) {
                        initializeValueRef = Ref.of<Any?>(0L)
                    } else if (returnType == UUID::class.java) {
                        initializeValueRef = Ref.of<Any?>(UUID.fromString("00000000-0000-0000-0000-000000000000"))
                    }
                }
            }
            val finalInitializeValueRef = initializeValueRef ?: throw ModelException(
                prefix(prop, deleted) +
                    "The initialized value of " +
                    annotation(deleted) +
                    "must be specified because it cannot be determined automatically"
            )

            if (returnType == Long::class.javaPrimitiveType ||
                returnType == Long::class.javaObjectType ||
                returnType == UUID::class.java
            ) {
                if (valueText != null) {
                    throw ModelException(
                        prefix(prop, deleted) +
                            ", " +
                            type(deleted) +
                            " is " +
                            returnType +
                            " so that the `value` of " +
                            annotation(deleted) +
                            "cannot be specified"
                    )
                }
                val generatorTypeToValidate = generatorType
                if (generatorTypeToValidate != null) {
                    GenericValidator(
                        prop,
                        if (filter != null) JoinTable.LogicalDeletedFilter::class.java else LogicalDeleted::class.java,
                        generatorTypeToValidate,
                        LogicalDeletedValueGenerator::class.java
                    )
                        .expect(0, returnType)
                        .validate()
                }
                if (generatorType == null && generatorRef == null) {
                    if (returnType == Long::class.javaPrimitiveType) {
                        generatorType = LogicalDeletedLongGenerator::class.java
                    } else if (returnType == UUID::class.java) {
                        generatorType = LogicalDeletedUUIDGenerator::class.java
                    } else {
                        throw ModelException(
                            prefix(prop, deleted) +
                                ", " +
                                type(deleted) +
                                " is " +
                                returnType +
                                " so that the `generatorType` or `generatorRef` of " +
                                annotation(deleted) +
                                "must be specified"
                        )
                    }
                }
                if (isNullable) {
                    return LogicalDeletedInfo(
                        if (filter != null) filteredProp else prop,
                        if (filter != null) filter.columnName else null,
                        if (filter != null) filter.type.java else prop.returnClass,
                        Action.IsNull.INSTANCE,
                        null,
                        generatorType,
                        generatorRef,
                        finalInitializeValueRef
                    )
                }
                return LogicalDeletedInfo(
                    if (filter != null) filteredProp else prop,
                    if (filter != null) filter.columnName else null,
                    if (filter != null) filter.type.java else prop.returnClass,
                    Action.Eq(finalInitializeValueRef.value),
                    null,
                    generatorType,
                    generatorRef,
                    finalInitializeValueRef
                )
            }

            if (valueText == null) {
                throw ModelException(
                    prefix(prop, deleted) +
                        ", " +
                        type(deleted) +
                        " is " +
                        returnType +
                        " so that the `value` of " +
                        annotation(deleted) +
                        "must be specified"
                )
            }
            val action: Action = if (isNullable) {
                if (value != null) Action.IsNull.INSTANCE else Action.IsNotNull.INSTANCE
            } else {
                Action.Ne(value)
            }
            return LogicalDeletedInfo(
                if (filter != null) filteredProp else prop,
                if (filter != null) filter.columnName else null,
                if (filter != null) filter.type.java else prop.returnClass,
                action,
                value,
                null,
                null,
                finalInitializeValueRef
            )
        }

        @Suppress("UNCHECKED_CAST")
        private fun parseValue(prop: ImmutableProp, value: String, type: Class<*>): Any? {
            if (type == Boolean::class.javaPrimitiveType) {
                return when (value) {
                    "true" -> true
                    "false" -> false
                    else -> throw ModelException(
                        "Illegal property \"" +
                            prop +
                            "\", it is decorated by `@" +
                            LogicalDeleted::class.java.name +
                            "` and its type is boolean, but the `value` is \"" +
                            value +
                            "\" is neither \"true\" nor \"false\""
                    )
                }
            } else if (type == Int::class.javaPrimitiveType) {
                try {
                    return Integer.parseInt(value)
                } catch (ex: NumberFormatException) {
                    throw ModelException(
                        "Illegal property \"" +
                            prop +
                            "\", it is decorated by `@" +
                            LogicalDeleted::class.java.name +
                            "` and its type is int, but the `value` is \"" +
                            value +
                            "\" which is not a valid integer"
                    )
                }
            } else if (type.isEnum) {
                val constants = type.enumConstants
                if (constants != null) {
                    for (constant in constants) {
                        if ((constant as Enum<*>).name == value) {
                            return constant
                        }
                    }
                }
                val constantNames = if (constants != null) {
                    constants.map { (it as Enum<*>).name }
                } else {
                    emptyList<String>()
                }
                throw ModelException(
                    "Illegal property \"" +
                        prop +
                        "\", it is decorated by `@" +
                        LogicalDeleted::class.java.name +
                        "` and its type is the enum type \"" +
                        type.name +
                        "\", but the `value` is \"" +
                        value +
                        "\" which is not any one of: " +
                        constantNames
                )
            } else {
                return when (value) {
                    "null" -> null
                    "now" -> NOW_SUPPLIER_MAP[type]
                    else -> throw ModelException(
                        "Illegal property \"" +
                            prop +
                            "\", it is decorated by `@" +
                            LogicalDeleted::class.java.name +
                            "` and its type is the time type \"" +
                            type.name +
                            "\", but the `value` is \"" +
                            value +
                            "\" which is neither \"null\" or \"now\""
                    )
                }
            }
        }

        private fun prefix(prop: ImmutableProp, deleted: LogicalDeleted?): String {
            if (deleted != null) {
                return "Illegal property \"" +
                    prop +
                    "\", it is decorated by \"@" +
                    LogicalDeleted::class.java.name +
                    "\", "
            }
            return "Illegal property \"" +
                (prop.mappedBy ?: prop) +
                "\", it is decorated by \"@" +
                JoinTable::class.java.name +
                "\" whose argument `logicalDeletedFilter` is specified as an annotation \"@" +
                JoinTable.LogicalDeletedFilter::class.java.name +
                "\", "
        }

        private fun type(deleted: LogicalDeleted?): String {
            if (deleted != null) {
                return "the return type of the property "
            }
            return "the type of the filtered column "
        }

        private fun annotation(deleted: LogicalDeleted?): String {
            return "\"@" +
                (if (deleted != null) LogicalDeleted::class.java else JoinTable.LogicalDeletedFilter::class.java) +
                "\" "
        }
    }
}
