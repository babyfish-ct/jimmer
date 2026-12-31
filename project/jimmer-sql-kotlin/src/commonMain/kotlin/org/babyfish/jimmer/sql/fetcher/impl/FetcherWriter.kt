package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field

internal class FetcherWriter private constructor(private val indent: String) {

    private val builder = StringBuilder()

    private var depth = 0

    constructor() : this("")

    constructor(indent: Int) : this(if (indent > 0) " ".repeat(indent) else "")

    fun write(fetcher: Fetcher<*>) {
        builder.append(' ')
        if (indent.isEmpty()) {
            builder.append("{ ")
            var first = true
            for (field in fetcher.fieldMap.values) {
                if (!first) {
                    builder.append(", ")
                } else {
                    first = false
                }
                if (field.isImplicit) {
                    builder.append("@implicit ")
                }
                write(field)
            }
            for (e in typeBranchFetcherMap(fetcher)) {
                if (!first) {
                    builder.append(", ")
                } else {
                    first = false
                }
                write(e)
            }
            builder.append(" }")
        } else {
            builder.append('{')
            depth++
            for (field in fetcher.fieldMap.values) {
                if (!field.isImplicit) {
                    newLine()
                    write(field)
                }
            }
            for (e in typeBranchFetcherMap(fetcher)) {
                newLine()
                write(e)
            }
            depth--
            newLine()
            builder.append('}')
        }
    }

    fun writeRoot(fetcher: Fetcher<*>) {
        builder.append(fetcher.immutableType)
        write(fetcher)
    }

    private fun newLine() {
        builder.append('\n')
        if (depth != 0 && indent.isNotEmpty()) {
            for (i in depth downTo 1) {
                builder.append(indent)
            }
        }
    }

    fun write(field: Field) {
        val parts = mutableListOf<String>()
        val batchSize = field.batchSize
        val limit = field.limit
        val offset = field.offset
        val recursionStrategy = field.recursionStrategy
        val filter = field.filter
        val childFetcher = field.childFetcher
        if (batchSize != 0) {
            parts.add("batchSize: $batchSize")
        }
        if (limit != Int.MAX_VALUE) {
            parts.add("limit: $limit")
        }
        if (offset != 0) {
            parts.add("offset: $offset")
        }
        if (recursionStrategy is DefaultRecursionStrategy<*>) {
            val depth = recursionStrategy.getDepth()
            if (depth == Int.MAX_VALUE) {
                parts.add("recursive: true")
            } else if (depth > 1) {
                parts.add("depth: $depth")
            }
        } else if (recursionStrategy != null) {
            parts.add("recursive: <java-code>")
        }
        if (filter != null) {
            parts.add("filter: <java-code>")
        }
        builder.append(field.prop.name)
        if (parts.isNotEmpty()) {
            builder.append('(').append(parts.joinToString(", ")).append(')')
        }
        if (field.recursionStrategy == null && childFetcher != null) {
            write(childFetcher)
        }
    }

    private fun write(typeBranchFetcherEntry: Map.Entry<ImmutableType, Fetcher<*>>) {
        builder
            .append("forType(")
            .append(typeBranchFetcherEntry.key)
            .append(')')
        write(typeBranchFetcherEntry.value)
    }

    override fun toString(): String = builder.toString()

    companion object {

        private fun typeBranchFetcherMap(fetcher: Fetcher<*>): Map<ImmutableType, Fetcher<*>> =
            if (fetcher is FetcherImplementor<*>) {
                fetcher.__getTypeBranchFetcherMap()
            } else {
                emptyMap()
            }
    }
}
