package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import java.util.Collections
import java.util.HashMap
import java.util.LinkedHashMap

class SaveShapeMatcher private constructor(
    private val options: SaveOptions,
    private val draftState: DraftState
) {

    private val upsertMaskCoverageMap: MutableMap<Fetcher<*>, Boolean> =
        if (draftState == DraftState.SAVE_INPUT) HashMap() else Collections.emptyMap()

    fun matches(draft: DraftSpi?, fetcher: Fetcher<*>?, trim: Boolean): Boolean =
        matches(draft, fetcher, trim, false)

    @Suppress("UNCHECKED_CAST")
    fun matches(
        draft: DraftSpi?,
        fetcher: Fetcher<*>?,
        trim: Boolean,
        rootIdWillBeLoaded: Boolean
    ): Boolean {
        if (draft == null) {
            return true
        }
        if (fetcher != null) {
            if (!matchesFetcher(draft, fetcher, trim, rootIdWillBeLoaded)) {
                return false
            }
            if (trim) {
                trim(draft, fetcher)
            }
        } else {
            if (draftState != DraftState.SAVE_INPUT ||
                options.getUpsertMask(draft.__type()) == null
            ) {
                return false
            }
            for (prop in draft.__type().props.values) {
                val propId = prop.id
                if (!draft.__isLoaded(propId)) {
                    return false
                }
                if (prop.isAssociation(TargetLevel.ENTITY) || prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                    if (!isAssociationComplete(prop)) {
                        return false
                    }
                    val associatedValue = draft.__get(propId)
                    if (prop.isReferenceList(TargetLevel.ENTITY)) {
                        val list = associatedValue as List<DraftSpi>
                        for (e in list) {
                            if (!matches(e, null, trim)) {
                                return false
                            }
                        }
                    } else if (!matches(associatedValue as DraftSpi?, null, trim)) {
                        return false
                    }
                }
            }
        }
        return true
    }

    fun trim(draft: DraftSpi, fetcher: Fetcher<*>) {
        val matchedFieldMap = LinkedHashMap<String, Field>()
        collectMatchedFieldMap(draft.__type(), fetcher, matchedFieldMap)
        for (prop in draft.__type().props.values) {
            val propId = prop.id
            if (!draft.__isLoaded(propId)) {
                continue
            }
            val field = matchedFieldMap[prop.name]
            if (field == null) {
                if (!prop.isView) {
                    draft.__unload(propId)
                } else {
                    draft.__show(propId, false)
                }
            } else if (field.isImplicit) {
                draft.__show(propId, false)
            } else {
                draft.__show(propId, true)
            }
        }
    }

    fun isScalarPropSatisfiedByInput(
        draft: DraftSpi,
        fetcherType: ImmutableType,
        prop: ImmutableProp
    ): Boolean {
        if (!draft.__isLoaded(prop.id)) {
            return false
        }
        if (prop.isId) {
            return true
        }
        val mask = options.getUpsertMask(fetcherType)
        return mask == null ||
            isPropCovered(prop, mask.insertablePaths) &&
                isPropCovered(prop, mask.updatablePaths)
    }

    @Suppress("UNCHECKED_CAST")
    private fun matchesFetcher(
        draft: DraftSpi,
        fetcher: Fetcher<*>,
        trim: Boolean,
        rootIdWillBeLoaded: Boolean
    ): Boolean {
        if (!isFetcherCoveredByUpsertMask(fetcher)) {
            return false
        }
        for (field in fetcher.fieldMap.values) {
            val prop = field.prop
            val propId = prop.id
            if (!draft.__isLoaded(propId)) {
                if (!rootIdWillBeLoaded || !prop.isId) {
                    return false
                }
            }
            if (prop.isAssociation(TargetLevel.ENTITY) || prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                if (!isAssociationComplete(prop)) {
                    return false
                }
                val childFetcher = field.childFetcher
                val associatedValue = draft.__get(propId)
                if (prop.isReferenceList(TargetLevel.ENTITY)) {
                    val list = associatedValue as List<DraftSpi>
                    for (e in list) {
                        if (!matches(e, childFetcher, trim, false)) {
                            return false
                        }
                    }
                } else if (!matches(associatedValue as DraftSpi?, childFetcher, trim, false)) {
                    return false
                }
            }
        }
        for ((type, branchFetcher) in (fetcher as FetcherImplementor<*>).__getTypeBranchFetcherMap()) {
            if (type.isAssignableFrom(draft.__type()) &&
                !matchesFetcher(draft, branchFetcher, trim, rootIdWillBeLoaded)
            ) {
                return false
            }
        }
        return true
    }

    private fun isFetcherCoveredByUpsertMask(fetcher: Fetcher<*>): Boolean {
        if (draftState != DraftState.SAVE_INPUT) {
            return true
        }
        return upsertMaskCoverageMap.getOrPut(fetcher) { calculateUpsertMaskCoverage(fetcher) }
    }

    private fun calculateUpsertMaskCoverage(fetcher: Fetcher<*>): Boolean {
        if (fetcher.fieldMap.size == 1 &&
            (fetcher as FetcherImplementor<*>).__getTypeBranchFetcherMap().isEmpty() &&
            fetcher.fieldMap.values.iterator().next().prop.isId
        ) {
            return true
        }
        val mask = options.getUpsertMask(fetcher.immutableType) ?: return true
        return areFetcherFieldsCovered(fetcher, mask.insertablePaths) &&
            areFetcherFieldsCovered(fetcher, mask.updatablePaths)
    }

    private fun isAssociationComplete(prop: ImmutableProp): Boolean {
        if (draftState == DraftState.FETCHED ||
            !prop.isReferenceList(TargetLevel.ENTITY)
        ) {
            return true
        }
        // Additive modes describe only the list items supplied by the user,
        // not the final association state in the database.
        val mode = options.getAssociatedMode(prop)
        return mode == AssociatedSaveMode.REPLACE ||
            mode == AssociatedSaveMode.VIOLENTLY_REPLACE
    }

    private enum class DraftState {
        SAVE_INPUT,
        FETCHED
    }

    companion object {

        @JvmStatic
        fun forSaveInput(options: SaveOptions): SaveShapeMatcher =
            SaveShapeMatcher(options, DraftState.SAVE_INPUT)

        @JvmStatic
        fun forFetchedResult(options: SaveOptions): SaveShapeMatcher =
            SaveShapeMatcher(options, DraftState.FETCHED)

        private fun collectMatchedFieldMap(
            actualType: ImmutableType,
            fetcher: Fetcher<*>,
            matchedFieldMap: MutableMap<String, Field>
        ) {
            for (field in fetcher.fieldMap.values) {
                addMatchedField(matchedFieldMap, field)
            }
            for ((type, branchFetcher) in (fetcher as FetcherImplementor<*>).__getTypeBranchFetcherMap()) {
                if (type.isAssignableFrom(actualType)) {
                    collectMatchedFieldMap(actualType, branchFetcher, matchedFieldMap)
                }
            }
        }

        private fun addMatchedField(matchedFieldMap: MutableMap<String, Field>, field: Field) {
            val name = field.prop.name
            val oldField = matchedFieldMap[name]
            if (oldField == null || oldField.isImplicit && !field.isImplicit) {
                matchedFieldMap[name] = field
            }
        }

        private fun areFetcherFieldsCovered(
            fetcher: Fetcher<*>,
            paths: List<List<ImmutableProp>>?
        ): Boolean {
            if (paths == null) {
                return true
            }
            for (field in fetcher.fieldMap.values) {
                if (!isPropCovered(field.prop, paths)) {
                    return false
                }
            }
            return true
        }

        private fun isPropCovered(
            prop: ImmutableProp,
            paths: List<List<ImmutableProp>>?
        ): Boolean {
            if (paths == null) {
                return true
            }
            for (path in paths) {
                if (path[0] === prop) {
                    return true
                }
            }
            return false
        }
    }
}
