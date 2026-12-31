package org.babyfish.jimmer.sql.meta.impl

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.meta.impl.Utils
import org.babyfish.jimmer.sql.Column
import org.babyfish.jimmer.sql.PropOverride
import org.babyfish.jimmer.sql.PropOverrides
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedList

internal class EmbeddedTree private constructor(
    private val parent: EmbeddedTree?,
    private val prop: ImmutableProp
) {

    private val path: String

    private val depth: Int

    private val childMap: Map<String, EmbeddedTree>

    private var usedCtx: OverrideContext? = null

    constructor(prop: ImmutableProp) : this(null, prop) {
        applyOverride()
    }

    init {
        var p: EmbeddedTree? = parent
        while (p != null) {
            if (p.prop.declaringType === prop.targetType) {
                val names = LinkedList<String>()
                var p2: EmbeddedTree? = parent
                while (p2 != null) {
                    names.add(0, p2.prop.name)
                    if (p2 === p) {
                        break
                    }
                    p2 = p2.parent
                }
                throw ModelException(
                    "Reference cycle is found in \"" +
                        p.prop.declaringType +
                        '.' +
                        names.joinToString(".") +
                        '.' +
                        prop.name +
                        "\""
                )
            }
            p = p.parent
        }
        if (parent == null) {
            this.path = ""
            depth = 0
        } else {
            val parentPath = parent.path
            if (parentPath.isEmpty()) {
                this.path = prop.name
            } else {
                this.path = parentPath + '.' + prop.name
            }
            depth = parent.depth + 1
        }
        if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
            val map = LinkedHashMap<String, EmbeddedTree>()
            for (childProp in prop.targetType!!.props.values) {
                map[childProp.name] = EmbeddedTree(this, childProp)
            }
            this.childMap = map
        } else {
            this.childMap = Collections.emptyMap()
        }
    }

    private fun applyOverride() {
        val propOverrides = prop.getAnnotation(PropOverrides::class.java)
        if (propOverrides != null) {
            for (propOverride in propOverrides.value) {
                applyOverride(
                    propOverride.prop,
                    OverrideContext(prop, depth, propOverride)
                )
            }
        }
        val propOverride = prop.getAnnotation(PropOverride::class.java)
        if (propOverride != null) {
            applyOverride(
                propOverride.prop,
                OverrideContext(prop, depth, propOverride)
            )
        }
        for (childTree in childMap.values) {
            childTree.applyOverride()
        }
    }

    private fun applyOverride(path: String, ctx: OverrideContext) {
        val propName: String
        val rest: String?
        val index = path.indexOf('.')
        if (index == -1) {
            propName = path
            rest = null
        } else {
            propName = path.substring(0, index)
            rest = path.substring(index + 1)
        }
        val childTree = childMap[propName]
        if (childTree == null) {
            throw ModelException(
                "Illegal property \"" +
                    ctx.prop +
                    "\", the path \"" +
                    ctx.annotation.prop +
                    "\" of `@PropOverride` is illegal, there is no property \"" +
                    propName +
                    "\" declared in \"" +
                    prop.declaringType +
                    "\""
            )
        }
        val tooShort = rest == null && childTree.prop.isEmbedded(EmbeddedLevel.SCALAR)
        val tooLong = rest != null && !childTree.prop.isEmbedded(EmbeddedLevel.SCALAR)
        if (tooLong || tooShort) {
            throw ModelException(
                "Illegal property \"" +
                    ctx.prop +
                    "\", the property path \"" +
                    ctx.annotation.prop +
                    "\" of `@PropOverride` is too " +
                    (if (tooLong) "long" else "short")
            )
        }
        if (rest == null) {
            childTree.useOverride(ctx)
        } else {
            childTree.applyOverride(rest, ctx)
        }
    }

    private fun useOverride(ctx: OverrideContext) {
        val current = usedCtx
        if (current == null || ctx.depth < current.depth) {
            usedCtx = ctx
        } else if (current.depth == ctx.depth) {
            throw ModelException(
                "Illegal property \"" +
                    ctx.prop +
                    "\", the property path \"" +
                    ctx.annotation.prop +
                    "\" and \"" +
                    current.annotation.prop +
                    "\" of `@PropOverride`s are conflict"
            )
        }
    }

    fun toEmbeddedColumns(strategy: MetadataStrategy): EmbeddedColumns {
        val ctx = CollectContext(prop, strategy)
        collect(ctx)
        return ctx.toEmbeddedColumns(prop.targetType!!)
    }

    private fun collect(ctx: CollectContext) {
        ctx.accept(this)
        for (childTree in childMap.values) {
            childTree.collect(ctx)
        }
    }

    private class OverrideContext(
        val prop: ImmutableProp,
        val depth: Int,
        val annotation: PropOverride
    )

    private class CollectContext(
        private val prop: ImmutableProp,
        private val strategy: MetadataStrategy
    ) {

        private val identifierPathMap = LinkedHashMap<String, String>()

        private val pathMap = LinkedHashMap<String, EmbeddedColumns.PathData>()

        fun accept(tree: EmbeddedTree) {
            if (tree.childMap.isEmpty() && !tree.prop.isFormula) {
                var columnName: String? = tree.usedCtx?.annotation?.columnName
                if (columnName == null) {
                    columnName = userDefinedColumnName(tree.prop)
                }
                val resolvedColumnName: String = if (columnName == null) {
                    strategy.namingStrategy.columnName(tree.prop)
                } else {
                    Utils.resolveMetaString(columnName, strategy.metaStringResolver)
                }
                val comparableIdentifier =
                    DatabaseIdentifiers.comparableIdentifier(resolvedColumnName)
                val conflictPath = identifierPathMap.put(comparableIdentifier, tree.path)
                if (conflictPath != null) {
                    throw ModelException(
                        "The property \"" +
                            prop +
                            "\" is illegal, its an embedded property but " +
                            "both the path `" +
                            conflictPath +
                            "` and `" +
                            tree.path +
                            "` has been mapped to an same column \"" +
                            resolvedColumnName +
                            "\""
                    )
                }
                var t: EmbeddedTree? = tree
                while (t != null) {
                    val isTerminal = tree === t
                    pathMap.getOrPut(t.path) {
                        EmbeddedColumns.PathData(isTerminal)
                    }.columnNames.add(resolvedColumnName)
                    t = t.parent
                }
            }
        }

        fun toEmbeddedColumns(type: ImmutableType): EmbeddedColumns =
            EmbeddedColumns(pathMap, type)
    }

    companion object {

        private fun userDefinedColumnName(prop: ImmutableProp): String? {
            val column = prop.getAnnotation(Column::class.java) ?: return null
            val targetType: ImmutableType? = prop.targetType
            if (targetType != null && targetType.isEmbeddable) {
                throw ModelException(
                    "Illegal property \"" +
                        prop +
                        "\", it cannot be decorated by \"@" +
                        Column::class.java.name +
                        "\" because it is embedded property"
                )
            }
            val value = column.name
            return if (value.isEmpty()) null else column.name
        }
    }
}
