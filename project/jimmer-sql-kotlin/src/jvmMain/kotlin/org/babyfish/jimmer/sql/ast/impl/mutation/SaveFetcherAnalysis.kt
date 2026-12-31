package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import java.util.Collections

class SaveFetcherAnalysis private constructor(
    private val hasTypeBranches: Boolean,
    val isScalarOnly: Boolean,
    returningPropList: List<ImmutableProp>,
    databaseDefaultPropList: List<ImmutableProp>,
    completablePropList: List<ImmutableProp>
) {

    val returningProps: List<ImmutableProp> = Collections.unmodifiableList(returningPropList)

    val databaseDefaultProps: List<ImmutableProp> = Collections.unmodifiableList(databaseDefaultPropList)

    val completableProps: List<ImmutableProp> = Collections.unmodifiableList(completablePropList)

    fun hasTypeBranches(): Boolean = hasTypeBranches

    fun isUnmatchedOnlyByDatabaseDefaultProps(draft: DraftSpi): Boolean {
        for (prop in returningProps) {
            if (!draft.__isLoaded(prop.id) && !containsProp(databaseDefaultProps, prop)) {
                return false
            }
        }
        return true
    }

    companion object {

        @JvmStatic
        fun of(fetcher: Fetcher<*>): SaveFetcherAnalysis = of(fetcher, null)

        @JvmStatic
        fun of(fetcher: Fetcher<*>, stageType: ImmutableType?): SaveFetcherAnalysis {
            val fetcherImpl = fetcher as FetcherImplementor<*>
            val hasTypeBranches = fetcherImpl.__getTypeBranchFetcherMap().isNotEmpty()
            var scalarOnly = !hasTypeBranches
            if (scalarOnly) {
                for (field in fetcher.fieldMap.values) {
                    if (!isScalarColumnProp(field.prop)) {
                        scalarOnly = false
                        break
                    }
                }
            }
            val returningProps = ArrayList<ImmutableProp>()
            val databaseDefaultProps = ArrayList<ImmutableProp>()
            val completableProps = ArrayList<ImmutableProp>()
            val inheritanceInfo = stageType?.inheritanceInfo
            collectFetcherProps(
                fetcher,
                stageType,
                inheritanceInfo,
                returningProps,
                databaseDefaultProps,
                completableProps
            )
            if (stageType != null && inheritanceInfo != null) {
                for (typeBranchFetcher in fetcherImpl.__getTypeBranchFetcherMap().values) {
                    if (typeBranchFetcher.immutableType.allTypes.contains(stageType)) {
                        collectFetcherProps(
                            typeBranchFetcher,
                            stageType,
                            inheritanceInfo,
                            returningProps,
                            databaseDefaultProps,
                            completableProps
                        )
                    }
                }
            }
            return SaveFetcherAnalysis(
                hasTypeBranches,
                scalarOnly,
                returningProps,
                databaseDefaultProps,
                completableProps
            )
        }

        private fun collectFetcherProps(
            fetcher: Fetcher<*>,
            stageType: ImmutableType?,
            inheritanceInfo: InheritanceInfo?,
            returningProps: MutableList<ImmutableProp>,
            databaseDefaultProps: MutableList<ImmutableProp>,
            completableProps: MutableList<ImmutableProp>
        ) {
            for (field in fetcher.fieldMap.values) {
                val prop = field.prop
                if (!isScalarColumnProp(prop)) {
                    continue
                }
                if (stageType != null &&
                    inheritanceInfo != null &&
                    !inheritanceInfo.isPropAvailableInTable(prop, stageType)
                ) {
                    continue
                }
                if (!containsProp(returningProps, prop)) {
                    returningProps.add(prop)
                }
                if (prop.hasDatabaseDefaultValue()) {
                    if (!containsProp(databaseDefaultProps, prop)) {
                        databaseDefaultProps.add(prop)
                    }
                } else if (!prop.isId) {
                    if ((prop.hasDefaultValue() || prop.isNullable) &&
                        !containsProp(completableProps, prop)
                    ) {
                        completableProps.add(prop)
                    }
                }
            }
        }

        @JvmStatic
        fun isScalarColumnProp(prop: ImmutableProp): Boolean =
            prop.isColumnDefinition &&
                !prop.isAssociation(TargetLevel.ENTITY) &&
                !prop.isEmbedded(EmbeddedLevel.SCALAR) &&
                !prop.isFormula &&
                !prop.isTransient &&
                !prop.isView

        private fun containsProp(props: List<ImmutableProp>, prop: ImmutableProp): Boolean {
            val originalProp = prop.toOriginal()
            for (existingProp in props) {
                if (existingProp.toOriginal() === originalProp) {
                    return true
                }
            }
            return false
        }
    }
}
