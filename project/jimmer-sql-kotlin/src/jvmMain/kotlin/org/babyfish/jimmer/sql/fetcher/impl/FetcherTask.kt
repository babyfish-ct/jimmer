package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.RecursionStrategy
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap
import java.util.stream.Collectors

internal class FetcherTask(
    private val cache: FetchingCache,
    private val sqlClient: JSqlClientImplementor,
    con: Connection?,
    path: FetchPath?,
    private val field: Field
) {

    private val batchSize: Int = determineBatchSize()

    private val dataLoader: DataLoader = DataLoader(sqlClient, con, path, field)

    private var pendingMap = LinkedHashMap<Any, TaskData>()

    fun add(draft: DraftSpi) {
        add(draft, 1)
    }

    private fun add(draft: DraftSpi, depth: Int) {
        if (isLoaded(draft)) {
            return
        }
        val key = cache.createKey(field, draft) ?: return
        val value = cache.get(field, key)
        if (value != null) {
            setDraftProp(draft, FetchingCache.unwrap(value), field)
            return
        }
        pendingMap.getOrPut(key) { TaskData(key, depth) }.drafts.add(draft)
    }

    fun execute(): Boolean {
        if (pendingMap.isEmpty()) {
            return true
        }
        val handledMap: MutableMap<Any, TaskData>
        if (pendingMap.size > batchSize) {
            val itr = pendingMap.entries.iterator()
            if (batchSize == 1) {
                val e = itr.next()
                handledMap = Collections.singletonMap(e.key, e.value)
                itr.remove()
            } else {
                handledMap = LinkedHashMap((batchSize * 4 + 2) / 3)
                for (i in batchSize downTo 1) {
                    val e = itr.next()
                    handledMap[e.key] = e.value
                    itr.remove()
                }
            }
        } else {
            handledMap = pendingMap
            pendingMap = LinkedHashMap()
        }
        val handledEntryItr = handledMap.entries.iterator()
        while (handledEntryItr.hasNext()) {
            val e = handledEntryItr.next()
            val key = e.key
            var value = cache.get(field, key)
            if (value != null) {
                value = FetchingCache.unwrap(value)
                val taskData = e.value
                afterLoad(taskData, value, false)
                handledEntryItr.remove()
            }
        }
        if (handledMap.isNotEmpty()) {
            val loadedMap = dataLoader.load(
                handledMap.values.stream()
                    .map { it.drafts[0] }
                    .collect(Collectors.toList())
            )
            for (e in handledMap.entries) {
                val taskData = e.value
                val value = loadedMap[taskData.drafts[0]]
                afterLoad(taskData, value, true)
            }
        }
        return pendingMap.isEmpty()
    }

    private fun isLoaded(draft: DraftSpi): Boolean {
        if (!isLoadedValue(draft, field)) {
            return false
        }
        val childFetcher = field.getChildFetcher(true)
        val childValue = draft.__get(field.prop.id)
        if (childFetcher != null && childValue != null) {
            if (sqlClient.filters.getFilter(field.prop.targetType!!) != null) {
                return false
            }
            for (childField in childFetcher.fieldMap.values) {
                if (!isLoadedValue(childValue, childField)) {
                    return false
                }
            }
            if (!isLoadedByTypeBranchFetchers(childValue, childFetcher)) {
                return false
            }
        }
        return true
    }

    @Suppress("UNCHECKED_CAST")
    private fun afterLoad(taskData: TaskData, value: Any?, updateCache: Boolean) {
        if (updateCache) {
            cache.put(field, taskData.key, value)
        }
        for (draft in taskData.drafts) {
            setDraftProp(draft, value, field)
        }
        if (!field.prop.isAssociation(TargetLevel.ENTITY)) {
            return
        }
        val recursionStrategy = field.recursionStrategy as RecursionStrategy<Any?>?
        if (value is List<*>) {
            val targets = value as List<ImmutableSpi>
            for (target in targets) {
                val draftContext = Internal.currentDraftContext()
                if (recursionStrategy != null &&
                    recursionStrategy.isRecursive(
                        RecursionStrategy.Args<Any?>(target, taskData.depth)
                    )
                ) {
                    add(
                        draftContext.toDraftObject<DraftSpi>(target),
                        taskData.depth + 1
                    )
                }
            }
        } else if (value != null &&
            recursionStrategy != null &&
            recursionStrategy.isRecursive(
                RecursionStrategy.Args<Any?>(value, taskData.depth)
            )
        ) {
            val draftContext = Internal.currentDraftContext()
            add(
                draftContext.toDraftObject<DraftSpi>(value),
                taskData.depth + 1
            )
        }
    }

    private fun determineBatchSize(): Int {
        val size = field.batchSize
        if (size == 0) {
            if (field.prop.isReferenceList(TargetLevel.PERSISTENT)) {
                return sqlClient.defaultListBatchSize
            }
            return sqlClient.defaultBatchSize
        }
        return size
    }

    private fun setDraftProp(draft: DraftSpi, value: Any?, field: Field) {
        val propId = field.prop.id
        if (value == null && field.prop.isReferenceList(TargetLevel.ENTITY)) {
            draft.__set(propId, Collections.emptyList<Any?>())
        } else {
            draft.__set(propId, value)
        }
        show(draft, field)
    }

    private class TaskData(val key: Any?, val depth: Int) {

        val drafts = ArrayList<DraftSpi>()

        override fun toString(): String =
            "TaskData{depth=$depth, drafts=$drafts}"
    }

    companion object {

        @Suppress("UNCHECKED_CAST")
        private fun isLoadedByTypeBranchFetchers(obj: Any?, fetcher: Fetcher<*>): Boolean {
            if (fetcher !is FetcherImplementor<*>) {
                return true
            }
            val typeBranchFetcherMap = fetcher.__getTypeBranchFetcherMap()
            if (typeBranchFetcherMap.isEmpty()) {
                return true
            }
            if (obj is List<*>) {
                for (element in obj) {
                    if (!isLoadedByTypeBranchFetchers(element, fetcher)) {
                        return false
                    }
                }
                return true
            }
            val actualType = (obj as ImmutableSpi).__type()
            for (e in typeBranchFetcherMap.entries) {
                if (!e.key.isAssignableFrom(actualType)) {
                    continue
                }
                for (field in e.value.fieldMap.values) {
                    if (field.prop.isId) {
                        continue
                    }
                    if (!isLoadedValue(obj, field)) {
                        return false
                    }
                }
                if (!isLoadedByTypeBranchFetchers(obj, e.value)) {
                    return false
                }
            }
            return true
        }

        @Suppress("UNCHECKED_CAST")
        private fun isLoadedValue(obj: Any?, field: Field): Boolean {
            if (obj is List<*>) {
                for (element in obj) {
                    if (!isLoadedValue(element, field)) {
                        return false
                    }
                }
                return true
            }
            return (obj as DraftSpi).__isLoaded(field.prop.id)
        }

        private fun show(draft: DraftSpi, field: Field) {
            if (!field.isImplicit) {
                val prop = field.prop
                draft.__show(prop.id, true)
                if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                    val childFetcher = field.getChildFetcher(true)
                    if (childFetcher != null) {
                        for (childField in childFetcher.fieldMap.values) {
                            val childPropId = childField.prop.id
                            if (draft.__isLoaded(childPropId)) {
                                val childDraft = draft.__get(childPropId) as DraftSpi?
                                if (childDraft != null) {
                                    show(childDraft, childField)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
