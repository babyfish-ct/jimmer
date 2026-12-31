package org.babyfish.jimmer.sql.event.binlog.impl

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.Node
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.event.binlog.BinLogPropReader
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.runtime.ScalarProvider
import java.time.temporal.Temporal
import java.util.Date

internal class ValueParser private constructor() {

    companion object {

        private val ILLEGAL_VALUE = Any()

        @JvmStatic
        fun addEntityProp(
            spi: DraftSpi,
            chain: List<ImmutableProp>,
            node: Node,
            parser: BinLogParser
        ) {
            val entityProp = chain[0]
            if (entityProp.isEmbedded(EmbeddedLevel.BOTH)) {
                var draft = spi
                for (prop in chain) {
                    val propId = prop.id
                    val targetType: ImmutableType? = prop.targetType
                    if (targetType != null) {
                        if (!draft.__isLoaded(propId)) {
                            draft.__set(propId, Internal.produce(targetType, null, null))
                        }
                        draft = draft.__get(propId) as DraftSpi
                    } else {
                        val value = parseSingleValue(
                            parser,
                            node,
                            prop,
                            true
                        )
                        if (value != null || prop.isNullable) {
                            draft.__set(propId, value)
                        }
                    }
                }
            } else {
                val value: Any?
                if (entityProp.isAssociation(TargetLevel.PERSISTENT)) {
                    val targetIdProp = entityProp.targetType.idProp
                    val valueId = parseSingleValue(
                        parser,
                        node,
                        targetIdProp,
                        false
                    )
                    value = if (valueId == null) {
                        null
                    } else {
                        Internal.produce(
                            entityProp.targetType,
                            null
                        ) { targetDraft ->
                            (targetDraft as DraftSpi).__set(
                                targetIdProp.id,
                                valueId
                            )
                        }
                    }
                } else {
                    value = parseSingleValue(
                        parser,
                        node,
                        entityProp,
                        true
                    )
                }
                if (value !== ILLEGAL_VALUE) {
                    spi.__set(entityProp.id, value)
                }
            }
        }

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun parseSingleValue(
            parser: BinLogParser,
            node: Node,
            prop: ImmutableProp,
            useScalarProvider: Boolean
        ): Any? {
            if (node.isNull()) {
                return null
            }
            val reader = parser.reader(prop)
            if (reader != null) {
                return reader.read(prop, node)
            }
            val provider: ScalarProvider<Any?, Any?>? =
                if (useScalarProvider) parser.sqlClient().getScalarProvider<Any?, Any?>(prop) else null
            if (provider != null && provider.isJsonScalar()) {
                // CDC connectors may deliver a JSON column as a document or as its database text.
                val raw = node.toJavaValue()
                try {
                    val json: String = if (raw is String) raw else parser.codec().writer().writeAsString(raw)
                    return provider.toScalar(json)
                } catch (ex: Exception) {
                    throw ExecutionException("Cannot read binlog JSON column for \"" + prop + "\"", ex)
                }
            }
            val sqlType: Class<*> = provider?.sqlType ?: prop.elementClass
            if (Date::class.java.isAssignableFrom(sqlType) || Temporal::class.java.isAssignableFrom(sqlType)) {
                return ILLEGAL_VALUE
            }
            val value = valueOf(parser.codec(), node, sqlType)
            if (provider != null && value != null) {
                try {
                    return provider.toScalar(value)
                } catch (ex: Exception) {
                    throw ExecutionException(
                        "Cannot convert the value \"" +
                            value +
                            "\" to the jvm type \"" +
                            provider.scalarType +
                            "\"",
                        ex
                    )
                }
            }
            return value
        }

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun valueOrError(codec: JsonCodec, node: Node, type: Class<*>): Any? {
            if (node.isNull()) {
                return null
            }
            if (node.canCastTo(type)) {
                return node.castTo<Any?>(type as Class<Any?>)
            }
            try {
                return node.convertTo<Any?>(type, codec.converter())
            } catch (ex: Exception) {
                throw IllegalArgumentException(
                    "Cannot convert  \"" +
                        node +
                        "\" to value whose type is \"" +
                        type.name +
                        "\""
                )
            }
        }

        @Suppress("UNCHECKED_CAST")
        private fun valueOf(codec: JsonCodec, node: Node, type: Class<*>): Any? {
            if (node.isNull()) {
                return null
            }
            if (node.canCastTo(type)) {
                return node.castTo<Any?>(type as Class<Any?>)
            }
            try {
                return node.convertTo<Any?>(type, codec.converter())
            } catch (ex: Exception) {
                return ILLEGAL_VALUE
            }
        }
    }
}
