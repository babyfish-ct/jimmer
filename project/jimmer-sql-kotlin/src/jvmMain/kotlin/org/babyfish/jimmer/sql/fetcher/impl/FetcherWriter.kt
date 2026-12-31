package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import java.util.Collections
import java.util.StringJoiner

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
        val joiner = StringJoiner(", ", "(", ")").setEmptyValue("")
        val batchSize = field.batchSize
        val limit = field.limit
        val offset = field.offset
        val recursionStrategy = field.recursionStrategy
        val filter = field.filter
        val childFetcher = field.childFetcher
        if (batchSize != 0) {
            joiner.add("batchSize: $batchSize")
        }
        if (limit != Int.MAX_VALUE) {
            joiner.add("limit: $limit")
        }
        if (offset != 0) {
            joiner.add("offset: $offset")
        }
        if (recursionStrategy is DefaultRecursionStrategy<*>) {
            val depth = recursionStrategy.getDepth()
            if (depth == Int.MAX_VALUE) {
                joiner.add("recursive: true")
            } else if (depth > 1) {
                joiner.add("depth: $depth")
            }
        } else if (recursionStrategy != null) {
            joiner.add("recursive: <java-code>")
        }
        if (filter != null) {
            joiner.add("filter: <java-code>")
        }
        builder.append(field.prop.name).append(joiner.toString())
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
                Collections.emptyMap()
            }
    }
}
