package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.LinkedHashMap
import java.util.function.Function

abstract class AbstractCommandImpl(
    @JvmField val cfg: Cfg
) {

    private var options: Any? = null

    @Suppress("UNCHECKED_CAST")
    fun <T> options(): T {
        var options = this.options
        if (options == null) {
            options = createOptions()
            this.options = options
        }
        return options as T
    }

    open fun createOptions(): Any =
        AbstractEntitySaveCommandImpl.OptionsImpl(cfg)

    open class ListNode<E>(
        private val prev: ListNode<E>?,
        private val element: E
    ) {

        private val size: Int = (prev?.size ?: 0) + 1

        private fun toList(outputList: MutableList<E>) {
            prev?.toList(outputList)
            outputList.add(element)
        }

        companion object {
            @JvmStatic
            fun <T, E> toList(source: T, block: Function<T, ListNode<E>?>): List<E> {
                if (source == null) {
                    return emptyList()
                }
                val listNode = block.apply(source)
                if (listNode == null) {
                    return emptyList()
                }
                if (listNode.prev == null) {
                    return listOf(listNode.element)
                }
                val list = ArrayList<E>(listNode.size)
                listNode.toList(list)
                return list
            }
        }
    }

    open class MapNode<K, V>(
        private val prev: MapNode<K, V>?,
        private val key: K,
        private val value: V
    ) {

        private val size: Int = (prev?.size ?: 0) + 1

        open fun containsKey(key: K): Boolean {
            var node: MapNode<K, V>? = this
            while (node != null) {
                if (node.key == key) {
                    return true
                }
                node = node.prev
            }
            return false
        }

        private fun toMap(outputMap: MutableMap<K, V>) {
            prev?.toMap(outputMap)
            outputMap[key] = value
        }

        companion object {
            @JvmStatic
            fun <T, K, V> toMap(source: T, block: Function<T, MapNode<K, V>?>): Map<K, V> {
                if (source == null) {
                    return emptyMap()
                }
                val mapNode = block.apply(source)
                if (mapNode == null) {
                    return emptyMap()
                }
                if (mapNode.prev == null) {
                    return mapOf(mapNode.key to mapNode.value)
                }
                val map = LinkedHashMap<K, V>((mapNode.size * 4 + 2) / 3)
                mapNode.toMap(map)
                return map
            }
        }
    }

    open class Cfg(@JvmField val prev: Cfg?) {

        @Suppress("UNCHECKED_CAST")
        fun <T : Cfg> `as`(type: Class<T>): T? {
            if (javaClass == type) {
                return this as T
            }
            if (prev == null) {
                return null
            }
            return prev.`as`(type)
        }

        companion object {
            @JvmStatic
            fun <K, V> mergedMap(oldMap: Map<K, V>?, key: K, value: V): Map<K, V> {
                if (oldMap == null || oldMap.isEmpty()) {
                    return mapOf(key to value)
                }
                val mergedMap = LinkedHashMap<K, V>((oldMap.size * 4 + 2) / 3)
                mergedMap.putAll(oldMap)
                mergedMap[key] = value
                return mergedMap
            }
        }
    }

    class RootCfg(
        @JvmField val sqlClient: JSqlClientImplementor,
        @JvmField val argument: Any?
    ) : Cfg(null)

    class ConnectionCfg(
        prev: Cfg?,
        @JvmField val con: Connection?
    ) : Cfg(prev)

    class DeleteModeCfg(
        prev: Cfg?,
        mode: DeleteMode?
    ) : Cfg(prev) {

        @JvmField
        val mode: DeleteMode = mode ?: DeleteMode.PHYSICAL
    }

    class MaxCommandJoinCountCfg(
        prev: Cfg?,
        @JvmField val maxCommandJoinCount: Int
    ) : Cfg(prev) {

        init {
            if (maxCommandJoinCount < 0 || maxCommandJoinCount > 8) {
                throw IllegalArgumentException("maxCommandJoinCount must between 0 and 8")
            }
        }
    }

    class TypeMatchModeCfg(
        prev: Cfg?,
        mode: TypeMatchMode?
    ) : Cfg(prev) {

        @JvmField
        val mode: TypeMatchMode = mode ?: TypeMatchMode.AUTO
    }

    class DumbBatchAcceptableCfg(
        prev: Cfg?,
        @JvmField val acceptable: Boolean
    ) : Cfg(prev)

    class SaveReturningEnabledCfg(
        prev: Cfg?,
        @JvmField val enabled: Boolean
    ) : Cfg(prev)

    class SaveResultReadsAllPropertiesCfg(
        prev: Cfg?,
        @JvmField val readsAllProperties: Boolean
    ) : Cfg(prev)

    class ConstraintViolationTranslatableCfg(
        prev: Cfg?,
        @JvmField val translatable: Boolean
    ) : Cfg(prev)

    class TransactionRequiredCfg(
        prev: Cfg?,
        @JvmField val required: Boolean
    ) : Cfg(prev)

    class DissociationLogicalDeleteEnabledCfg(
        prev: Cfg?,
        @JvmField val enabled: Boolean
    ) : Cfg(prev)

    class DissociationActionCfg(
        prev: Cfg?,
        prop: ImmutableProp,
        action: DissociateAction
    ) : Cfg(prev) {

        @JvmField
        val mapNode: MapNode<ImmutableProp, DissociateAction>

        init {
            if (!prop.isReference(TargetLevel.PERSISTENT) || !prop.isColumnDefinition) {
                throw IllegalArgumentException(
                    "The property \"" +
                        prop +
                        "\" is not reference(one-to-one/many-to-one) association property " +
                        "based on foreign key directly"
                )
            }
            if (action == DissociateAction.SET_NULL && !prop.isNullable) {
                throw IllegalArgumentException(
                    "'$prop' is not nullable so that it does not support 'on delete set null'"
                )
            }
            if (action == DissociateAction.SET_NULL && prop.isInputNotNull) {
                throw IllegalArgumentException(
                    "'$prop' is `inputNotNull` so that it does not support 'on delete set null'"
                )
            }
            val p = prev?.`as`(DissociationActionCfg::class.java)
            mapNode = MapNode(p?.mapNode, prop, action)
        }
    }
}
