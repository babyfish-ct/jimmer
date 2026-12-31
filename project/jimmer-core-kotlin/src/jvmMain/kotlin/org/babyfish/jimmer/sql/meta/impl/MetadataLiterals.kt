package org.babyfish.jimmer.sql.meta.impl

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.lang.Ref
import java.lang.reflect.Type
import java.text.ParseException
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.HashMap
import java.util.UUID
import java.util.function.Function
import java.util.function.Supplier

object MetadataLiterals {

    private val ZONED_DATE_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss[XXX][X]")
            .withZone(ZoneId.systemDefault())

    private val LOCAL_DATE_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    private val DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd")

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss")

    private val DEFAULT_VALUE_PARSER_MAP: Map<Class<*>, Function<String, Any?>> =
        HashMap<Class<*>, Function<String, Any?>>().apply {
            put(Boolean::class.java, Function { "true" == it })
            put(Char::class.java, Function { it[0] })
            put(Byte::class.java, Function { java.lang.Byte.parseByte(it) })
            put(Short::class.java, Function { java.lang.Short.parseShort(it) })
            put(Int::class.java, Function { Integer.parseInt(it) })
            put(Long::class.java, Function { java.lang.Long.parseLong(it) })
            put(Float::class.java, Function { java.lang.Float.parseFloat(it) })
            put(Double::class.java, Function { java.lang.Double.parseDouble(it) })
            put(Boolean::class.javaObjectType, Function { "true" == it })
            put(Char::class.javaObjectType, Function { it[0] })
            put(Byte::class.javaObjectType, Function { java.lang.Byte.parseByte(it) })
            put(Short::class.javaObjectType, Function { java.lang.Short.parseShort(it) })
            put(Int::class.javaObjectType, Function { Integer.parseInt(it) })
            put(Long::class.javaObjectType, Function { java.lang.Long.parseLong(it) })
            put(Float::class.javaObjectType, Function { java.lang.Float.parseFloat(it) })
            put(Double::class.javaObjectType, Function { java.lang.Double.parseDouble(it) })
            put(String::class.java, Function { it })
            put(
                UUID::class.java,
                Function {
                    if ("randomUUID" == it) {
                        Supplier<UUID> { UUID.randomUUID() }
                    } else {
                        UUID.fromString(it)
                    }
                }
            )
            put(
                java.sql.Date::class.java,
                Function {
                    if ("now" == it) {
                        Supplier<java.sql.Date> { java.sql.Date(Date().time) }
                    } else {
                        java.sql.Date(parseDate(it, "yyyy-MM-dd").time)
                    }
                }
            )
            put(
                java.sql.Time::class.java,
                Function {
                    if ("now" == it) {
                        Supplier<java.sql.Time> { java.sql.Time(Date().time) }
                    } else {
                        java.sql.Time(parseDate(it, "HH:mm:ss").time)
                    }
                }
            )
            put(
                Date::class.java,
                Function {
                    if ("now" == it) {
                        Supplier<Date> { Date() }
                    } else {
                        parseDate(it, "yyyy-MM-dd HH:mm:ss")
                    }
                }
            )
            put(
                LocalTime::class.java,
                Function {
                    if ("now" == it) {
                        Supplier<LocalTime> { LocalTime.now() }
                    } else {
                        TIME_FORMATTER.parse(it, LocalTime::from)
                    }
                }
            )
            put(
                LocalDate::class.java,
                Function {
                    if ("now" == it) {
                        Supplier<LocalDate> { LocalDate.now() }
                    } else {
                        DATE_FORMATTER.parse(it, LocalDate::from)
                    }
                }
            )
            put(
                LocalDateTime::class.java,
                Function {
                    if ("now" == it) {
                        Supplier<LocalDateTime> { LocalDateTime.now() }
                    } else {
                        LOCAL_DATE_TIME_FORMATTER.parse(it, LocalDateTime::from)
                    }
                }
            )
            put(
                OffsetDateTime::class.java,
                Function {
                    if ("now" == it) {
                        Supplier<OffsetDateTime> { OffsetDateTime.now() }
                    } else {
                        ZONED_DATE_TIME_FORMATTER.parse(it, OffsetDateTime::from)
                    }
                }
            )
            put(
                ZonedDateTime::class.java,
                Function {
                    if ("now" == it) {
                        Supplier<ZonedDateTime> { ZonedDateTime.now() }
                    } else {
                        ZONED_DATE_TIME_FORMATTER.parse(it, ZonedDateTime::from)
                    }
                }
            )
            put(
                Instant::class.java,
                Function {
                    if ("now" == it) {
                        Supplier<Instant> { Instant.now() }
                    } else {
                        ZONED_DATE_TIME_FORMATTER.parse(it, Instant::from)
                    }
                }
            )
        }

    @JvmStatic
    fun valueOf(type: Type?, nullable: Boolean, value: String): Any? {
        val literal = parse(type, nullable, value)
        return if (literal is JsonLiteral) literal.read(JsonCodec.jsonCodec()) else literal
    }

    @JvmStatic
    fun parse(type: Type?, nullable: Boolean, value: String): Any? {
        if ("null" == value) {
            if (!nullable) {
                throw IllegalArgumentException("The default value of non-null type cannot be null")
            }
            return null
        }
        if (type is Class<*>) {
            val parser = DEFAULT_VALUE_PARSER_MAP[type]
            if (parser != null) {
                return parser.apply(value)
            }
            if (type.isEnum) {
                val constants = type.enumConstants
                if (constants != null) {
                    for (constant in constants) {
                        val enumValue = constant as Enum<*>
                        if (enumValue.name == value) {
                            return enumValue
                        }
                    }
                }
            }
        }
        return JsonLiteral(type, value)
    }

    open class JsonLiteral internal constructor(
        private val type: Type?,
        private val value: String
    ) {

        open fun defaultValue(): Ref<Any?> =
            Ref.of(read(JsonCodec.jsonCodec()))

        open fun read(codec: JsonCodec): Any? {
            try {
                return codec.readerFor<Any?>(type).read(value)
            } catch (ex: Exception) {
                throw IllegalArgumentException(
                    "The value \"$value\" cannot be parsed as JSON",
                    ex
                )
            }
        }
    }

    private fun parseDate(value: String, format: String): Date {
        try {
            return SimpleDateFormat(format).parse(value)
        } catch (ex: ParseException) {
            throw IllegalArgumentException(
                "The value \"" +
                    value +
                    "\" cannot be parsed by date/time format \"" +
                    format +
                    "\"",
                ex
            )
        }
    }
}
