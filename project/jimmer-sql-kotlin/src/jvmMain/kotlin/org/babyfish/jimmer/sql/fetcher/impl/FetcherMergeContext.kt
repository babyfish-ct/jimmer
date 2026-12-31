package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import java.util.Objects

internal class FetcherMergeContext private constructor(private val path: String) {

    constructor() : this("")

    @Throws(ConflictException::class)
    fun merge(fetcher1: Fetcher<*>?, fetcher2: Fetcher<*>?, implicit: Boolean): Fetcher<*>? {
        var f2 = fetcher2
        val isEmbeddable = (fetcher1 != null && fetcher1.immutableType.isEmbeddable) ||
            (f2 != null && f2.immutableType.isEmbeddable)
        if (fetcher1 == null) {
            return if (isEmbeddable) null else f2
        }
        if (f2 == null) {
            return if (isEmbeddable) null else fetcher1
        }
        val fieldMap1 = fetcher1.fieldMap
        val fieldMap2 = f2.fieldMap
        for (field1 in fieldMap1.values) {
            if (field1.prop.isId) {
                continue
            }
            val field2 = fieldMap2[field1.prop.name]
            if (field2 != null) {
                var conflictCfgName: String? = null
                if (field1.batchSize != field2.batchSize) {
                    conflictCfgName = "batchSize"
                } else if (field1.limit != field2.limit) {
                    conflictCfgName = "limit"
                } else if (field1.offset != field2.offset) {
                    conflictCfgName = "offset"
                } else if (!Objects.equals(field1.filter, field1.filter)) {
                    conflictCfgName = "batchSize"
                } else if (!Objects.equals(field1.recursionStrategy, field1.recursionStrategy)) {
                    conflictCfgName = "batchSize"
                }
                if (conflictCfgName != null) {
                    throw ConflictException(path, conflictCfgName)
                }
                if (field1.recursionStrategy != null || field2.recursionStrategy != null) {
                    throw IllegalArgumentException(
                        "Both \"" +
                            field1.prop +
                            "\" and \"" +
                            field2.prop +
                            "\" are fetched, so the recursion strategy cannot be specified"
                    )
                }
            }
            f2 = FetcherImpl<Any?>(
                f2 as FetcherImpl<Any?>,
                field1.prop,
                subContext(field1.prop.name).merge(
                    field2?.childFetcher,
                    field1.childFetcher,
                    implicit
                ) as FetcherImpl<*>?,
                (implicit || field1.isImplicit) && (field2 == null || field2.isImplicit)
            )
        }
        return f2
    }

    private fun subContext(prop: String): FetcherMergeContext =
        FetcherMergeContext('.' + prop)

    class ConflictException(val path: String, val cfgName: String) : Exception()
}
