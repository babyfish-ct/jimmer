package org.babyfish.jimmer.sql.event.binlog.impl

import org.babyfish.jimmer.impl.util.PropCache
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.Node
import org.babyfish.jimmer.lang.Lazy
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.association.meta.AssociationProp
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.impl.mutation.EmbeddableObjects
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.event.binlog.BinLogPropReader
import org.babyfish.jimmer.sql.meta.JoinTableFilterInfo
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.meta.impl.DatabaseIdentifiers
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.HashMap

open class BinLogParser(
    private val jsonCodec: JsonCodec,
    propReaderMap: Map<ImmutableProp, BinLogPropReader>,
    typePropReaderMap: Map<Class<*>, BinLogPropReader>
) {

    private val readerMap = HashMap<String, BinLogPropReader>()

    private val typeReaderMap: Map<Class<*>, BinLogPropReader> = typePropReaderMap

    private val readerCache: PropCache<BinLogPropReader?> = PropCache<BinLogPropReader?>({ createReader(it) }, true)

    private val configuredReaderMap: Map<ImmutableProp, BinLogPropReader> = propReaderMap

    private var _sqlClient: JSqlClientImplementor? = null

    open fun initialize(sqlClient: JSqlClientImplementor?): BinLogParser {
        if (sqlClient == null) {
            throw IllegalArgumentException("`sqlClient` cannot be null")
        }
        this._sqlClient = sqlClient
        val propNameReaderMap = HashMap<String, BinLogPropReader>()
        for (type in sqlClient.entityManager.getAllTypes(sqlClient.microServiceName)) {
            for (prop in type.entityProps.values) {
                val reader = reader(prop, configuredReaderMap)
                if (reader != null) {
                    propNameReaderMap[prop.toString()] = reader
                }
            }
        }
        this.readerMap.putAll(propNameReaderMap)
        return this
    }

    open fun sqlClient(): JSqlClientImplementor =
        _sqlClient!!

    open fun reader(prop: ImmutableProp): BinLogPropReader? =
        readerCache.get(prop)

    open fun codec(): JsonCodec =
        jsonCodec

    open fun <T> parseEntity(type: Class<T>, json: String?): T? {
        if (json == null || json.isEmpty()) {
            return null
        }
        try {
            val immutableType = ImmutableType.tryGet(type)
            if (immutableType == null) {
                return jsonCodec.readerFor(type).read(json)
            }
            return parseEntity(immutableType, jsonCodec.treeReader().read(json))
        } catch (ex: Exception) {
            throw IllegalArgumentException("Illegal json: " + json, ex)
        }
    }

    open fun <T> parseEntity(type: Class<T>, data: Node?): T? {
        if (data == null || data.isNull()) {
            return null
        }
        val immutableType = ImmutableType.tryGet(type)
        if (immutableType != null) {
            return parseEntity(immutableType, data)
        }
        try {
            return data.convertTo(type, jsonCodec.converter())
        } catch (ex: Exception) {
            throw IllegalArgumentException("Cannot read binlog value as " + type.name, ex)
        }
    }

    @Suppress("UNCHECKED_CAST")
    open fun <T> parseEntity(type: ImmutableType, data: Node?): T? {
        if (type is AssociationType) {
            throw IllegalArgumentException("type cannot be AssociationType")
        }
        return if (data == null || data.isNull()) null else deserializeEntity(type, data) as T?
    }

    open fun deserializeEntity(type: ImmutableType, node: Node): Any? {
        val strategy = sqlClient().metadataStrategy
        var inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo != null && inheritanceInfo.strategy != InheritanceType.SINGLE_TABLE) {
            inheritanceInfo = null
        }
        val actualType = if (inheritanceInfo != null) concreteType(type, inheritanceInfo, node) else type
        val singleTableInfo = inheritanceInfo
        return Internal.produce(actualType, null) { draft ->
            val itr = node.fieldsIterator()
            while (itr.hasNext()) {
                val entry = itr.next()
                val columnName = entry.key
                var chain: List<ImmutableProp>? = actualType.getPropChain(columnName, strategy, true)
                if (chain == null) {
                    if (singleTableInfo != null && isSubtypeColumn(singleTableInfo, columnName, strategy)) {
                        continue
                    }
                    chain = actualType.getPropChain(columnName, strategy)
                }
                ValueParser.addEntityProp(draft as DraftSpi, chain!!, entry.value, this)
            }
            for (prop in actualType.props.values) {
                if (prop.isMutable && prop.isEmbedded(EmbeddedLevel.BOTH)) {
                    if (!EmbeddableObjects.isCompleted((draft as DraftSpi).__get(prop.id))) {
                        if (!prop.isNullable) {
                            throw IllegalArgumentException(
                                "Illegal binlog data, the property \"" + prop + "\" is not nullable"
                            )
                        }
                        (draft as DraftSpi).__set(prop.id, null)
                    }
                }
            }
        }
    }

    private fun concreteType(type: ImmutableType, info: InheritanceInfo, node: Node): ImmutableType {
        val discriminatorProp = info.discriminatorProp
        val column: SingleColumn = discriminatorProp.getStorage(sqlClient().metadataStrategy)
        val columnName = DatabaseIdentifiers.comparableIdentifier(column.name)
        var discriminator: Any? = null
        val itr = node.fieldsIterator()
        while (itr.hasNext()) {
            val entry = itr.next()
            if (DatabaseIdentifiers.comparableIdentifier(entry.key) == columnName) {
                discriminator = ValueParser.parseSingleValue(this, entry.value, discriminatorProp, true)
                break
            }
        }
        val discriminatorTypeMap = info.getDiscriminatorTypeMap(type)
        val actualType = if (discriminator == null) null else discriminatorTypeMap[discriminator]
        if (actualType == null) {
            throw IllegalArgumentException(
                "Cannot resolve the concrete type of \"" + type +
                    "\" from binlog data because there is no type mapped by discriminator value \"" + discriminator + "\""
            )
        }
        return actualType
    }

    @Suppress("UNCHECKED_CAST")
    open fun <S, T> parseMiddleRow(associationType: AssociationType, data: Node?): MiddleRow<S, T> {
        val sourceProp: AssociationProp = associationType.sourceProp
        val targetProp: AssociationProp = associationType.targetProp
        val sourceIdProp = sourceProp.targetType.idProp
        val targetIdProp = targetProp.targetType.idProp
        val strategy = sqlClient().metadataStrategy
        val deletedInfo = associationType.joinTableDeletedInfo
        val filterInfo = associationType.joinTableFilterInfo
        val deletedColumnName = deletedInfo?.columnName?.let {
            DatabaseIdentifiers.comparableIdentifier(it)
        }
        val filteredColumnName = if (filterInfo != null) {
            DatabaseIdentifiers.comparableIdentifier(filterInfo.columnName)
        } else {
            null
        }

        var sourceId: Any? = null
        var targetId: Any? = null
        var deleted: Boolean? = null
        var filteredValue: Any? = null

        // Low version jackson does not support `properties`
        val fieldEntryItr = data!!.fieldsIterator()
        while (fieldEntryItr.hasNext()) {
            val e = fieldEntryItr.next()
            val columnName = e.key
            val comparableColumnName = DatabaseIdentifiers.comparableIdentifier(columnName)
            if (comparableColumnName == deletedColumnName) {
                deleted = deletedInfo!!.isDeleted(ValueParser.valueOrError(codec(), e.value, deletedInfo.type))
                continue
            }
            if (comparableColumnName == filteredColumnName) {
                filteredValue = ValueParser.valueOrError(codec(), e.value, filterInfo!!.type)
                continue
            }
            val chain: List<ImmutableProp>? = associationType.getPropChain(e.key, strategy, true)
            if (chain == null) {
                continue
            }
            if (chain[0] === sourceProp) {
                if (sourceIdProp.isEmbedded(EmbeddedLevel.SCALAR)) {
                    sourceId = Internal.produce(sourceIdProp.targetType, sourceId) { draft ->
                        ValueParser.addEntityProp(
                            draft as DraftSpi,
                            chain.subList(2, chain.size),
                            e.value,
                            this
                        )
                    }
                } else {
                    sourceId = ValueParser.parseSingleValue(
                        this,
                        e.value,
                        sourceIdProp,
                        false
                    )
                }
            } else if (chain[0] === targetProp) {
                if (targetIdProp.isEmbedded(EmbeddedLevel.SCALAR)) {
                    targetId = Internal.produce(targetIdProp.targetType, targetId) { draft ->
                        ValueParser.addEntityProp(
                            draft as DraftSpi,
                            chain.subList(2, chain.size),
                            e.value,
                            this
                        )
                    }
                } else {
                    targetId = ValueParser.parseSingleValue(
                        this,
                        e.value,
                        targetIdProp,
                        false
                    )
                }
            }
        }
        return MiddleRow<S, T>(sourceId as S?, targetId as T?, deleted, filteredValue)
    }

    open fun <S, T> parseMiddleRow(associationType: AssociationType, json: String?): MiddleRow<S, T>? {
        if (json == null || json.isEmpty()) {
            return null
        }
        val data: Node
        try {
            data = jsonCodec.treeReader().read(json)
        } catch (ex: Exception) {
            throw IllegalArgumentException("Illegal json: " + json, ex)
        }
        return parseMiddleRow(associationType, data)
    }

    open fun <S, T> parseMiddleRow(prop: TypedProp<*, *>, data: Node?): MiddleRow<S, T> =
        parseMiddleRow(AssociationType.of(prop.unwrap()), data)

    open fun <S, T> parseMiddleRow(prop: ImmutableProp, data: Node?): MiddleRow<S, T> =
        parseMiddleRow(AssociationType.of(prop), data)

    open fun <S, T> parseMiddleRow(prop: TypedProp<*, *>, json: String?): MiddleRow<S, T>? =
        parseMiddleRow(AssociationType.of(prop.unwrap()), json)

    open fun <S, T> parseMiddleRow(
        prop: ImmutableProp,
        json: String?,
        defaultTupleLazy: Lazy<Tuple2<*, *>>?
    ): MiddleRow<S, T>? =
        parseMiddleRow(AssociationType.of(prop), json)

    private fun createReader(prop: ImmutableProp): BinLogPropReader? {
        val reader = readerMap[prop.toString()]
        if (reader != null) {
            return reader
        }
        return typeReaderMap[prop.elementClass]
    }

    companion object {

        private fun reader(
            prop: ImmutableProp,
            configuredReaderMap: Map<ImmutableProp, BinLogPropReader>
        ): BinLogPropReader? {
            var reader = configuredReaderMap[prop]
            if (reader != null) {
                return reader
            }
            for (superType in prop.declaringType.superTypes) {
                val superProp = superType.props[prop.name]
                if (superProp != null) {
                    val superReader = reader(superProp, configuredReaderMap)
                    if (reader == null) {
                        reader = superReader
                    } else if (reader != superReader) {
                        throw ModelException(
                            "Conflict super binlog reader for property \"" +
                                prop +
                                "\""
                        )
                    }
                }
            }
            return reader
        }

        private fun isSubtypeColumn(info: InheritanceInfo, columnName: String, strategy: MetadataStrategy): Boolean {
            for (subtype in info.rootType.allDerivedTypes) {
                val chain: List<ImmutableProp>? = subtype.getPropChain(columnName, strategy, true)
                if (chain != null) {
                    return true
                }
            }
            return false
        }
    }
}
