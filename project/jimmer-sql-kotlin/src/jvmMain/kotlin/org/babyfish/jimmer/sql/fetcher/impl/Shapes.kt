package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.HashMap
import java.util.function.Function

class Shapes private constructor() {

    companion object {

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <E> reshape(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            entities: MutableList<E>,
            immutableType: ImmutableType,
            fetcher: Fetcher<*>?,
            converter: Function<*, E>?
        ) {
            if (entities.isEmpty() ||
                fetcher == null && !immutableType.hasDerivedTypes()
            ) {
                return
            }
            val shapeMap = HashMap<ImmutableType, Shape>()
            var needReshape = false
            for (entity in entities) {
                val spi = entity as ImmutableSpi
                val actualType = spi.__type()
                val shape = shapeMap.getOrPut(actualType) {
                    createShape(immutableType, fetcher, actualType)
                }
                if (!needReshape) {
                    needReshape = shape.requiresReshape()
                }
            }
            if (needReshape) {
                for (i in entities.indices) {
                    val spi = entities[i] as ImmutableSpi
                    val shape = shapeMap[spi.__type()]!!
                    entities[i] = Internal.produce(
                        spi.__type(),
                        spi,
                        DraftConsumer<Any> { draft -> shape.apply(draft as DraftSpi) }
                    ) as E
                }
            }
            if (fetcher != null) {
                FetcherUtil.fetch(sqlClient, con, fetcher, converter, entities)
            }
        }

        private fun createShape(
            immutableType: ImmutableType,
            fetcher: Fetcher<*>?,
            actualType: ImmutableType
        ): Shape {
            val fieldMap = if (fetcher != null) fieldMap(fetcher, actualType) else null
            val objectCachePropMap = if (fetcher == null) immutableType.objectCacheProps else null
            val actualObjectCachePropMap = actualType.objectCacheProps
            val unloadPropIds = ArrayList<PropId>()
            val hidePropIds = ArrayList<PropId>()
            val showPropIds = ArrayList<PropId>()
            for (prop in actualType.props.values) {
                if (!isAvailableInObjectCache(prop, actualObjectCachePropMap)) {
                    continue
                }
                val field = if (fieldMap != null) fieldMap[prop.name] else null
                val included = if (fieldMap != null) {
                    field != null
                } else {
                    objectCachePropMap!!.containsKey(prop.name)
                }
                if (!included) {
                    if (prop.isView) {
                        hidePropIds.add(prop.id)
                    } else {
                        unloadPropIds.add(prop.id)
                    }
                } else if (field != null && field.isImplicit) {
                    hidePropIds.add(prop.id)
                }
            }
            if (fieldMap != null) {
                for (field in fieldMap.values) {
                    val prop = field.prop
                    if (prop.isView || prop.isFormula) {
                        showPropIds.add(prop.id)
                    }
                }
            }
            return Shape(unloadPropIds, hidePropIds, showPropIds)
        }

        private fun isAvailableInObjectCache(
            prop: ImmutableProp,
            objectCachePropMap: Map<String, ImmutableProp>
        ): Boolean {
            if (objectCachePropMap.containsKey(prop.name)) {
                return true
            }
            val idViewBaseProp = prop.idViewBaseProp
            return idViewBaseProp != null && objectCachePropMap.containsKey(idViewBaseProp.name)
        }

        private fun fieldMap(fetcher: Fetcher<*>, actualType: ImmutableType): Map<String, Field> {
            val fieldMap = HashMap<String, Field>()
            collectFields(fetcher, actualType, fieldMap)
            return fieldMap
        }

        private fun collectFields(
            fetcher: Fetcher<*>,
            actualType: ImmutableType,
            fieldMap: MutableMap<String, Field>
        ) {
            for (field in fetcher.fieldMap.values) {
                val oldField = fieldMap[field.prop.name]
                if (oldField == null || oldField.isImplicit || !field.isImplicit) {
                    fieldMap[field.prop.name] = field
                }
            }
            if (fetcher is FetcherImplementor<*>) {
                for (e in fetcher.__getTypeBranchFetcherMap()) {
                    if (e.key.isAssignableFrom(actualType)) {
                        collectFields(e.value, actualType, fieldMap)
                    }
                }
            }
        }
    }

    private class Shape(
        private val unloadPropIds: List<PropId>,
        private val hidePropIds: List<PropId>,
        private val showPropIds: List<PropId>
    ) {

        fun requiresReshape(): Boolean =
            unloadPropIds.isNotEmpty() || hidePropIds.isNotEmpty()

        fun apply(draft: DraftSpi) {
            // These operations are idempotent for unloaded properties, so the same
            // target shape can be applied to cache hits and freshly loaded values.
            for (propId in unloadPropIds) {
                draft.__unload(propId)
            }
            for (propId in hidePropIds) {
                draft.__show(propId, false)
            }
            for (propId in showPropIds) {
                draft.__show(propId, true)
            }
        }
    }
}
