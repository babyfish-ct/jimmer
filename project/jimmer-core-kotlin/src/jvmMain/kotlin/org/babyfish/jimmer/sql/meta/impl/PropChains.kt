package org.babyfish.jimmer.sql.meta.impl

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.MappedId
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.IdView
import org.babyfish.jimmer.sql.meta.*
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.LinkedHashMap
import java.util.regex.Pattern

object PropChains {

    private val DOT_PATTERN = Pattern.compile("\\.")

    @JvmStatic
    fun of(type: ImmutableType, strategy: MetadataStrategy): Map<String, List<ImmutableProp>> {
        if (!type.isEntity) {
            throw IllegalArgumentException(
                "Cannot parse properties by column name because the declaring type \"" +
                    type +
                    "\" is not entity"
            )
        }
        val map = HashMap<String, List<ImmutableProp>>()
        for (prop in type.props.values) {
            if (!prop.isFormula) {
                addInto(prop, strategy, map)
            }
        }
        return map
    }

    private fun addInto(
        prop: ImmutableProp,
        strategy: MetadataStrategy,
        outputMap: MutableMap<String, List<ImmutableProp>>
    ) {
        val declaringType = prop.declaringType
        val storage = prop.getStorage<Storage>(strategy)
        if (prop.isEmbedded(EmbeddedLevel.BOTH)) {
            var multipleJoinColumns: MultipleJoinColumns? = null
            val baseChain: List<ImmutableProp>
            var currentProp: ImmutableProp
            if (prop.isReference(TargetLevel.PERSISTENT)) {
                if (storage is MultipleJoinColumns) {
                    multipleJoinColumns = storage
                }
                val chain = ArrayList<ImmutableProp>()
                chain.add(prop)
                baseChain = chain
                currentProp = prop.targetType!!.idProp!!
            } else {
                baseChain = Collections.emptyList()
                currentProp = prop
            }
            for ((path, partial) in currentProp.getStorage<EmbeddedColumns>(strategy)!!.partialMap.entries) {
                if (!partial.isEmbedded) {
                    val partProp0 = currentProp
                    val cmpName = DatabaseIdentifiers.comparableIdentifier(partial.name(0))
                    val chain = ArrayList<ImmutableProp>(baseChain)
                    chain.add(partProp0)
                    var partProp = partProp0
                    var targetType: ImmutableType? = partProp.targetType
                    for (part in DOT_PATTERN.split(path)) {
                        partProp = targetType!!.getProp(part)
                        targetType = partProp.targetType
                        chain.add(partProp)
                    }
                    if (multipleJoinColumns != null) {
                        var index = multipleJoinColumns.size() - 1
                        while (index >= 0) {
                            val referencedName = multipleJoinColumns.referencedName(index)
                            if (DatabaseIdentifiers.comparableIdentifier(referencedName) == cmpName) {
                                addInto(
                                    declaringType,
                                    multipleJoinColumns.name(index),
                                    Collections.unmodifiableList(chain),
                                    strategy,
                                    outputMap
                                )
                                break
                            }
                            --index
                        }
                        if (index == -1) {
                            throw AssertionError(
                                "Internal bug: Cannot find column name by reference columnName"
                            )
                        }
                    } else {
                        addInto(
                            declaringType,
                            cmpName,
                            Collections.unmodifiableList(chain),
                            strategy,
                            outputMap
                        )
                    }
                }
            }
        } else if (storage is SingleColumn) {
            val cmpName = DatabaseIdentifiers.comparableIdentifier(storage.name)
            addInto(
                declaringType,
                cmpName,
                Collections.singletonList(prop),
                strategy,
                outputMap
            )
        }
    }

    private fun addInto(
        type: ImmutableType,
        columnName: String,
        chain: List<ImmutableProp>,
        strategy: MetadataStrategy,
        outputMap: MutableMap<String, List<ImmutableProp>>
    ) {
        val conflictChain = outputMap[columnName]
        if (conflictChain == null) {
            outputMap[columnName] = chain
            return
        }
        if (isMappedIdConflict(type, columnName, conflictChain, chain, strategy)) {
            outputMap[columnName] = chain
            return
        }
        if (isMappedIdConflict(type, columnName, chain, conflictChain, strategy)) {
            return
        }
        var targetIdProp: ImmutableProp? = null
        if (chain.size == 1 && conflictChain.size == 1) {
            val prop = chain[0]
            val conflictProp = conflictChain[0]
            if (prop.isReference(TargetLevel.PERSISTENT) &&
                Classes.matches(
                    prop.targetType!!.idProp!!.elementClass,
                    conflictProp.elementClass
                )
            ) {
                targetIdProp = conflictProp
            } else if (conflictProp.isReference(TargetLevel.PERSISTENT) &&
                Classes.matches(
                    conflictProp.targetType!!.idProp!!.elementClass,
                    prop.elementClass
                )
            ) {
                targetIdProp = prop
            }
        }
        var message = "Illegal type \"" +
            type +
            "\", the column \"" +
            columnName +
            "\" is mapped by both \"" +
            chainPath(conflictChain) +
            "\" and \"" +
            chainPath(chain) +
            "\""
        if (targetIdProp != null) {
            message += ", it looks like \"" +
                targetIdProp +
                "\" should be a property decorated by \"@" +
                IdView::class.java.name +
                "\""
        }
        throw ModelException(message)
    }

    private fun isMappedIdConflict(
        type: ImmutableType,
        columnName: String,
        mappedIdChain: List<ImmutableProp>,
        idChain: List<ImmutableProp>,
        strategy: MetadataStrategy
    ): Boolean {
        if (mappedIdChain.isEmpty() || idChain.isEmpty()) {
            return false
        }
        val mappedIdProp = mappedIdChain[0]
        var mappedId: MappedId? = null
        for (item in type.mappedIds) {
            if (item.prop === mappedIdProp) {
                mappedId = item
                break
            }
        }
        val actualMappedId = mappedId ?: return false
        if (idChain[0] !== actualMappedId.idProp) {
            return false
        }
        val idPath = actualMappedId.idPath
        if (idPath.isNotEmpty()) {
            if (idChain.size < idPath.size + 1) {
                return false
            }
            for (i in idPath.indices) {
                if (idChain[i + 1] !== idPath[i]) {
                    return false
                }
            }
        }
        val comparableColumnName = DatabaseIdentifiers.comparableIdentifier(columnName)
        for (column in actualMappedId.getColumns(strategy)) {
            if (DatabaseIdentifiers.comparableIdentifier(column.sourceName) == comparableColumnName) {
                return true
            }
        }
        return false
    }

    private fun chainPath(chain: List<ImmutableProp>): String {
        if (chain.size == 1) {
            return chain[0].toString()
        }
        val builder = StringBuilder()
        val itr = chain.iterator()
        builder.append(itr.next().name)
        while (itr.hasNext()) {
            builder.append('.').append(itr.next().name)
        }
        return builder.toString()
    }
}
