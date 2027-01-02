package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.EmbeddableDto
import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.immutablePropIsEmbedded
import org.babyfish.jimmer.kt.toImmutableProp
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.NullCheckPredicate
import org.babyfish.jimmer.sql.ast.expr.TupleExpression
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullEmbeddedPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableEmbeddedPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullablePropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNullableKExpression
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

internal data class NativeEmbeddedLeaf(
    val leaf: ImmutableProp,
    val path: List<ImmutableProp>,
    val column: String
)

internal fun nativeEmbeddedLeafColumn(path: List<ImmutableProp>): String {
    val leaf = path.last()
    for (index in 0 until path.size - 1) {
        val ancestor = path[index]
        val relative = path.subList(index + 1, path.size)
            .joinToString(".") { it.name }
        ancestor.embeddedColumnOverrides[relative]?.let { return it }
    }
    return leaf.columnName ?: nativeColumnName(leaf)
}

internal fun nativeEmbeddedLeaves(rootPath: List<ImmutableProp>): List<NativeEmbeddedLeaf> {
    val result = mutableListOf<NativeEmbeddedLeaf>()
    fun visit(path: List<ImmutableProp>) {
        val embedded = path.last()
        for (prop in embedded.targetType.props.values) {
            if (prop.isFormula || prop.isTransient) continue
            if (prop.isNativeEmbedded()) {
                visit(path + prop)
            } else if (prop.category == ImmutablePropCategory.SCALAR ||
                prop.category == ImmutablePropCategory.SCALAR_LIST
            ) {
                val leafPath = path + prop
                result.add(NativeEmbeddedLeaf(prop, leafPath, nativeEmbeddedLeafColumn(leafPath)))
            }
        }
    }
    visit(rootPath)
    return result
}

internal fun ImmutableProp.isNativeEmbedded(): Boolean =
    !isFormula &&
        !isTransient &&
        category == ImmutablePropCategory.SCALAR &&
        targetType !== declaringType

internal fun ImmutableProp.formulaDependencyLeafPaths(): List<List<ImmutableProp>> {
    val result = ArrayList<List<ImmutableProp>>()
    for (path in formulaDependencies) {
        if (path.isEmpty()) continue
        val last = path.last()
        if (last.isNativeEmbedded()) {
            result.addAll(nativeEmbeddedLeaves(path).map { it.path })
        } else if (last.category == ImmutablePropCategory.SCALAR ||
            last.category == ImmutablePropCategory.SCALAR_LIST
        ) {
            result.add(path)
        }
    }
    return result
}

internal fun nativeEmbeddedType(path: List<ImmutableProp>): ImmutableType =
    path.last().targetType

internal class NativeEmbeddedNode<T : Any>(
    val table: NativeTableCore,
    val path: List<ImmutableProp>,
    val nullable: Boolean
) : ExpressionNode<T> {
    val embeddedType: ImmutableType get() = nativeEmbeddedType(path)
    val leaves: List<NativeEmbeddedLeaf> = nativeEmbeddedLeaves(path)

    override fun render(context: SqlRenderContext) {
        val nodes = leaves.map { leaf ->
            NativeColumnNode<Any>(table, leaf.leaf, leaf.column)
        }
        if (nodes.size == 1) {
            nodes[0].render(context)
        } else {
            context.append("(")
            nodes.forEachIndexed { index, node ->
                if (index != 0) context.append(", ")
                node.render(context)
            }
            context.append(")")
        }
    }
}

internal class NativeNonNullEmbeddedPropExpression<T : Any>(
    val table: NativeTableCore,
    val path: List<ImmutableProp>,
    val forceNullable: Boolean = false
) : NativeNonNullKExpression<T>(
    NativeEmbeddedNode<T>(
        table,
        path,
        forceNullable || table.nullable || path.any { it.isNullable }
    ) as ExpressionNode<T>
), KNonNullEmbeddedPropExpression<T> {

    override fun <X : Any> get(prop: KProperty1<T, X?>): KPropExpression<X> =
        get(prop.toImmutableProp())

    @Suppress("UNCHECKED_CAST")
    override fun <X : Any> get(prop: ImmutableProp): KPropExpression<X> =
        nativeEmbeddedChildExpression(table, path, prop, forceNullable) as KPropExpression<X>

    override fun fetch(fetcher: Fetcher<T>?): Selection<T> =
        NativeEmbeddedFetchSelection(table, path, fetcher, null)

    override fun <V : EmbeddableDto<T>> fetch(valueType: KClass<V>): Selection<V> =
        NativeEmbeddedFetchSelection(table, path, null, valueType)
}

internal class NativeNullableEmbeddedPropExpression<T : Any>(
    val table: NativeTableCore,
    val path: List<ImmutableProp>,
    val forceNullable: Boolean = true
) : NativeNullableKExpression<T>(
    NativeEmbeddedNode<T>(
        table,
        path,
        true
    ) as ExpressionNode<T>
), KNullableEmbeddedPropExpression<T> {

    override fun <X : Any> get(prop: KProperty1<T, X?>): KNullablePropExpression<X> =
        get(prop.toImmutableProp())

    @Suppress("UNCHECKED_CAST")
    override fun <X : Any> get(prop: ImmutableProp): KNullablePropExpression<X> =
        nativeEmbeddedChildExpression(table, path, prop, true) as KNullablePropExpression<X>

    override fun fetch(fetcher: Fetcher<T>?): Selection<T?> =
        NativeEmbeddedFetchSelection(table, path, fetcher, null)

    override fun <V : EmbeddableDto<T>> fetch(valueType: KClass<V>): Selection<V?> =
        NativeEmbeddedFetchSelection(table, path, null, valueType)
}

internal fun nativeEmbeddedChildExpression(
    table: NativeTableCore,
    path: List<ImmutableProp>,
    child: ImmutableProp,
    forceNullable: Boolean
): KPropExpression<*> {
    val nullable = forceNullable || table.nullable ||
        path.any { it.isNullable } || child.isNullable
    return if (child.isNativeEmbedded()) {
        val childPath = path + child
        if (nullable) {
            NativeNullableEmbeddedPropExpression<Any>(table, childPath, true)
        } else {
            NativeNonNullEmbeddedPropExpression<Any>(table, childPath, false)
        }
    } else {
        val leafPath = path + child
        val column = nativeEmbeddedLeafColumn(leafPath)
        if (nullable) {
            NativeNullablePropExpression<Any>(table, child, column)
        } else {
            NativeNonNullPropExpression<Any>(table, child, column)
        }
    }
}

internal class NativeEmbeddedFetchSelection<T : Any>(
    val table: NativeTableCore,
    val path: List<ImmutableProp>,
    val fetcher: Fetcher<*>?,
    val staticType: KClass<*>?
) : Selection<T>

internal class NativeEmbeddedPlan(
    val type: ImmutableType,
    val nullable: Boolean,
    private val fields: List<Field>
) {
    sealed interface Field {
        val prop: ImmutableProp

        class Leaf(
            override val prop: ImmutableProp,
            val index: Int,
            var visible: Boolean = true
        ) : Field

        class Nested(
            override val prop: ImmutableProp,
            val plan: NativeEmbeddedPlan,
            var visible: Boolean = true
        ) : Field

        class Formula(override val prop: ImmutableProp) : Field
        class FormulaValue(override val prop: ImmutableProp, val index: Int) : Field
    }

    private val leafIndexes: List<Int> = fields.flatMap { field ->
        when (field) {
            is Field.Leaf -> listOf(field.index)
            is Field.Nested -> field.plan.leafIndexes
            is Field.FormulaValue -> listOf(field.index)
            is Field.Formula -> emptyList()
        }
    }

    fun decode(values: List<Any?>): Any? {
        if (nullable && leafIndexes.all { values.getOrNull(it) == null }) {
            return null
        }
        return Internal.produce(
            type,
            null,
            true,
            DraftConsumer<Any> { draft ->
                val spi = draft as DraftSpi
                for (field in fields) {
                    when (field) {
                        is Field.Leaf -> {
                            val value = values.getOrNull(field.index)
                            if (field.prop.isNullable || value != null) {
                                spi.__set(field.prop.id, value)
                            }
                            if (!field.visible) {
                                spi.__show(field.prop.id, false)
                            }
                        }
                        is Field.Nested -> {
                            val value = field.plan.decode(values)
                            if (value != null || field.prop.isNullable) {
                                spi.__set(field.prop.id, value)
                            }
                            if (!field.visible) {
                                spi.__show(field.prop.id, false)
                            }
                        }
                        is Field.FormulaValue -> {
                            val value = values.getOrNull(field.index)
                            if (field.prop.isNullable || value != null) {
                                spi.__set(field.prop.id, value)
                            }
                        }
                        is Field.Formula -> {}
                    }
                }
                for (field in fields) {
                    if (field is Field.Formula || field is Field.FormulaValue) {
                        spi.__show(field.prop.id, true)
                    }
                }
            }
        )
    }
}

internal fun buildNativeEmbeddedPlan(
    scope: NativeQueryScope,
    type: ImmutableType,
    table: NativeTableCore,
    path: List<ImmutableProp>,
    fetcher: Fetcher<*>?,
    columns: MutableList<NativeSelectColumn>,
    nullable: Boolean,
    extraPaths: List<List<ImmutableProp>> = emptyList(),
    defaultSelectAll: Boolean = true,
    dependencyLeavesVisible: Boolean = false
): NativeEmbeddedPlan {
    val fields = mutableListOf<NativeEmbeddedPlan.Field>()
    val regularFields = ArrayList<Pair<ImmutableProp, org.babyfish.jimmer.sql.fetcher.Field?>>()
    val formulaFields = ArrayList<ImmutableProp>()
    if (fetcher == null) {
        if (defaultSelectAll) {
            for (prop in type.props.values) {
                if (prop.isFormula || prop.isTransient) continue
                if (prop.isNativeEmbedded() ||
                    prop.category == ImmutablePropCategory.SCALAR ||
                    prop.category == ImmutablePropCategory.SCALAR_LIST
                ) {
                    regularFields.add(prop to null)
                }
            }
        }
    } else {
        for (field in fetcher.fieldMap.values) {
            if (field.prop.isTransient) continue
            if (field.prop.isFormula) {
                formulaFields.add(field.prop)
            } else {
                regularFields.add(field.prop to field)
            }
        }
    }
    val externalGrouped = LinkedHashMap<ImmutableProp, MutableList<List<ImmutableProp>>>()
    for (extraPath in extraPaths) {
        if (extraPath.isEmpty()) continue
        val paths = externalGrouped.getOrPut(extraPath[0]) { mutableListOf() }
        if (paths.none { it.size == extraPath.size && it.indices.all { index -> it[index] === extraPath[index] } }) {
            paths.add(extraPath)
        }
    }
    val formulaGrouped = LinkedHashMap<ImmutableProp, MutableList<List<ImmutableProp>>>()
    for (prop in formulaFields) {
        if (prop.formulaSql != null) continue
        for (extraPath in prop.formulaDependencyLeafPaths()) {
            if (extraPath.isEmpty()) continue
            val paths = formulaGrouped.getOrPut(extraPath[0]) { mutableListOf() }
            if (paths.none { it.size == extraPath.size && it.indices.all { index -> it[index] === extraPath[index] } }) {
                paths.add(extraPath)
            }
        }
    }
    val grouped = LinkedHashMap<ImmutableProp, MutableList<List<ImmutableProp>>>()
    for ((top, paths) in externalGrouped) {
        val target = grouped.getOrPut(top) { mutableListOf() }
        for (path in paths) {
            if (target.none { it.size == path.size && it.indices.all { index -> it[index] === path[index] } }) {
                target.add(path)
            }
        }
    }
    for ((top, paths) in formulaGrouped) {
        val target = grouped.getOrPut(top) { mutableListOf() }
        for (path in paths) {
            if (target.none { it.size == path.size && it.indices.all { index -> it[index] === path[index] } }) {
                target.add(path)
            }
        }
    }
    val leafFieldsByName = mutableMapOf<String, NativeEmbeddedPlan.Field.Leaf>()
    val nestedFieldsByProp = mutableMapOf<ImmutableProp, NativeEmbeddedPlan.Field.Nested>()
    val consumedTop = mutableSetOf<ImmutableProp>()

    fun addLeafField(
        leafProp: ImmutableProp,
        leafPath: List<ImmutableProp>,
        visible: Boolean
    ): NativeEmbeddedPlan.Field.Leaf {
        val existing = leafFieldsByName[leafProp.name]
        if (existing != null) {
            if (visible) existing.visible = true
            return existing
        }
        val column = nativeEmbeddedLeafColumn(leafPath)
        val index = columns.size
        columns.add(NativeSelectColumn(NativeColumnNode<Any>(table, leafProp, column), leafProp))
        val leaf = NativeEmbeddedPlan.Field.Leaf(leafProp, index, visible)
        fields.add(leaf)
        leafFieldsByName[leafProp.name] = leaf
        return leaf
    }

    fun addNestedField(
        prop: ImmutableProp,
        childFetcher: Fetcher<*>?,
        forcedPaths: List<List<ImmutableProp>>,
        selectAllWhenNoFetcher: Boolean,
        visible: Boolean,
        childDependencyLeavesVisible: Boolean = false
    ): NativeEmbeddedPlan.Field.Nested {
        val existing = nestedFieldsByProp[prop]
        if (existing != null) {
            if (visible) existing.visible = true
            return existing
        }
        val childPath = path + prop
        val child = buildNativeEmbeddedPlan(
            scope,
            prop.targetType,
            table,
            childPath,
            childFetcher,
            columns,
            nullable || prop.isNullable || table.nullable,
            forcedPaths.map { it.drop(1) },
            selectAllWhenNoFetcher,
            childDependencyLeavesVisible
        )
        val nested = NativeEmbeddedPlan.Field.Nested(prop, child, visible)
        fields.add(nested)
        nestedFieldsByProp[prop] = nested
        return nested
    }

    val processExternalFirst = externalGrouped.values.sumOf { it.size } > 1
    if (processExternalFirst) {
        for ((top, paths) in externalGrouped) {
            if (top.isNativeEmbedded()) {
                consumedTop.add(top)
                addNestedField(
                    top,
                    null,
                    paths,
                    false,
                    false,
                    dependencyLeavesVisible
                )
            } else if (top.category == ImmutablePropCategory.SCALAR ||
                top.category == ImmutablePropCategory.SCALAR_LIST
            ) {
                consumedTop.add(top)
                addLeafField(top, path + top, dependencyLeavesVisible)
            }
        }
    }

    for ((prop, field) in regularFields) {
        if (prop.isFormula || prop.isTransient) continue
        if (prop.isNativeEmbedded()) {
            consumedTop.add(prop)
            val forced = grouped[prop] ?: emptyList()
            val childFetcher = field?.getChildFetcher(false)
            addNestedField(prop, childFetcher, forced, childFetcher == null, true)
        } else if (prop.category == ImmutablePropCategory.SCALAR ||
            prop.category == ImmutablePropCategory.SCALAR_LIST
        ) {
            consumedTop.add(prop)
            addLeafField(prop, path + prop, true)
        }
    }
    if (!processExternalFirst) {
        for ((top, paths) in externalGrouped) {
            if (top in consumedTop) continue
            if (top.isNativeEmbedded()) {
                consumedTop.add(top)
                addNestedField(
                    top,
                    null,
                    paths,
                    false,
                    false,
                    dependencyLeavesVisible
                )
            } else if (top.category == ImmutablePropCategory.SCALAR ||
                top.category == ImmutablePropCategory.SCALAR_LIST
            ) {
                consumedTop.add(top)
                addLeafField(top, path + top, dependencyLeavesVisible)
            }
        }
    }
    for ((top, paths) in formulaGrouped) {
        if (top in consumedTop) continue
        if (top.isNativeEmbedded()) {
            consumedTop.add(top)
            addNestedField(top, null, paths, false, false)
        } else if (top.category == ImmutablePropCategory.SCALAR ||
            top.category == ImmutablePropCategory.SCALAR_LIST
        ) {
            consumedTop.add(top)
            addLeafField(top, path + top, false)
        }
    }
    for (prop in formulaFields) {
        if (prop.isTransient) continue
        if (prop.formulaSql != null) {
            val index = columns.size
            columns.add(
                NativeSelectColumn(
                    NativeColumnNode<Any>(table, prop, "", prop.formulaSql),
                    prop
                )
            )
            fields.add(NativeEmbeddedPlan.Field.FormulaValue(prop, index))
        } else {
            fields.add(NativeEmbeddedPlan.Field.Formula(prop))
        }
    }
    return NativeEmbeddedPlan(type, nullable, fields)
}

internal fun embeddedValueAt(root: Any?, path: List<ImmutableProp>): Any? {
    var current: Any? = root
    for (prop in path) {
        if (current !is ImmutableSpi) return null
        if (!current.__isLoaded(prop.id)) return null
        current = current.__get(prop.id)
    }
    return current
}

internal fun nativeEmbeddedConstant(prop: ImmutableProp, value: Any?): ConstantExpression<*> {
    val normalized = when (value) {
        null -> null
        is Enum<*> -> prop.enumSqlNames?.getOrNull(value.ordinal) ?: value.name
        else -> value
    }
    return ConstantExpression(normalized, nativeDbType(prop))
}

internal class NativeEmbeddedValuePredicate(
    private val embedded: NativeEmbeddedNode<*>,
    private val value: Any?,
    private val negated: Boolean
) : PredicateNode {

    override fun render(context: SqlRenderContext) {
        val leaves = embedded.leaves
        if (value == null) {
            if (leaves.size == 1) {
                NativeColumnNode<Any>(embedded.table, leaves[0].leaf, leaves[0].column).render(context)
                context.append(if (negated) " is not null" else " is null")
            } else {
                if (negated) context.append("not (") else context.append("(")
                leaves.forEachIndexed { index, leaf ->
                    if (index != 0) context.append(" or ")
                    NativeColumnNode<Any>(embedded.table, leaf.leaf, leaf.column).render(context)
                    context.append(" is null")
                }
                context.append(")")
            }
            return
        }
        val relativePaths = leaves.map { it.path.drop(embedded.path.size) }
        if (leaves.size == 1) {
            NativeColumnNode<Any>(embedded.table, leaves[0].leaf, leaves[0].column).render(context)
            context.append(if (negated) " <> " else " = ")
            val leafValue = embeddedValueAt(value, relativePaths[0])
            nativeEmbeddedConstant(leaves[0].leaf, leafValue).render(context)
            return
        }
        context.append("(")
        leaves.forEachIndexed { index, leaf ->
            if (index != 0) context.append(", ")
            NativeColumnNode<Any>(embedded.table, leaf.leaf, leaf.column).render(context)
        }
        context.append(if (negated) ") <> (" else ") = (")
        leaves.forEachIndexed { index, leaf ->
            if (index != 0) context.append(", ")
            nativeEmbeddedConstant(leaf.leaf, embeddedValueAt(value, relativePaths[index])).render(context)
        }
        context.append(")")
    }
}

internal class NativeEmbeddedInPredicate(
    private val embedded: NativeEmbeddedNode<*>,
    private val values: Collection<Any?>,
    private val nullable: Boolean,
    private val negated: Boolean
) : PredicateNode {

    override fun render(context: SqlRenderContext) {
        val leaves = embedded.leaves
        if (leaves.isEmpty() || values.isEmpty()) {
            if (!negated) context.append("1 = 0")
            return
        }
        val relativePaths = leaves.map { it.path.drop(embedded.path.size) }
        val rows = values.map { value ->
            if (value == null) {
                leaves.map { null }
            } else {
                relativePaths.map { path -> embeddedValueAt(value, path) }
            }
        }
        val groups = LinkedHashMap<List<Boolean>, MutableList<List<Any?>>>()
        for (row in rows) {
            val mask = row.map { it != null }
            groups.getOrPut(mask) { mutableListOf() }.add(row)
        }
        val ordered = groups.entries.sortedBy { if (it.key.all { present -> present }) 0 else 1 }
        if (!negated && ordered.size > 1) context.append("(")
        ordered.forEachIndexed { index, (mask, groupRows) ->
            if (index != 0) {
                context.append(if (negated) " and " else " or ")
            }
            renderGroup(context, leaves, mask, groupRows)
        }
        if (!negated && ordered.size > 1) context.append(")")
    }

    private fun renderGroup(
        context: SqlRenderContext,
        leaves: List<NativeEmbeddedLeaf>,
        mask: List<Boolean>,
        rows: List<List<Any?>>
    ) {
        val allNonNull = mask.all { it }
        if (allNonNull) {
            if (leaves.size > 1) {
                context.append("(")
                renderColumns(context, leaves)
                context.append(")")
            } else {
                renderColumns(context, leaves)
            }
            context.append(if (negated) " not in (" else " in (")
            renderRows(context, leaves, rows)
            context.append(")")
            return
        }
        val nonNullIndexes = mask.indices.filter { mask[it] }
        val nullIndexes = mask.indices.filter { !mask[it] }
        val components = ArrayList<() -> Unit>()
        for (index in nullIndexes) {
            components.add {
                renderColumn(context, leaves[index])
                context.append(if (negated) " is not null" else " is null")
            }
        }
        if (nonNullIndexes.isNotEmpty()) {
            components.add {
                if (nonNullIndexes.size > 1) {
                    context.append("(")
                    nonNullIndexes.forEachIndexed { i, leafIndex ->
                        if (i != 0) context.append(", ")
                        renderColumn(context, leaves[leafIndex])
                    }
                    context.append(")")
                } else {
                    renderColumn(context, leaves[nonNullIndexes[0]])
                }
                context.append(if (negated) " not in (" else " in (")
                rows.forEachIndexed { rowIndex, row ->
                    if (rowIndex != 0) context.append(", ")
                    if (nonNullIndexes.size > 1) context.append("(")
                    nonNullIndexes.forEachIndexed { i, leafIndex ->
                        if (i != 0) context.append(", ")
                        nativeEmbeddedConstant(leaves[leafIndex].leaf, row[leafIndex]).render(context)
                    }
                    if (nonNullIndexes.size > 1) context.append(")")
                }
                context.append(")")
            }
        }
        if (components.isEmpty()) {
            context.append(if (negated) "1 = 1" else "1 = 0")
            return
        }
        val wrap = negated && components.size > 1
        if (wrap) context.append("(")
        components.forEachIndexed { index, component ->
            if (index != 0) context.append(if (negated) " or " else " and ")
            component()
        }
        if (wrap) context.append(")")
    }

    private fun renderColumns(context: SqlRenderContext, leaves: List<NativeEmbeddedLeaf>) {
        leaves.forEachIndexed { index, leaf ->
            if (index != 0) context.append(", ")
            renderColumn(context, leaf)
        }
    }

    private fun renderColumn(context: SqlRenderContext, leaf: NativeEmbeddedLeaf) {
        NativeColumnNode<Any>(embedded.table, leaf.leaf, leaf.column).render(context)
    }

    private fun renderRows(
        context: SqlRenderContext,
        leaves: List<NativeEmbeddedLeaf>,
        rows: List<List<Any?>>
    ) {
        rows.forEachIndexed { rowIndex, row ->
            if (rowIndex != 0) context.append(", ")
            if (leaves.size > 1) context.append("(")
            leaves.forEachIndexed { index, leaf ->
                if (index != 0) context.append(", ")
                nativeEmbeddedConstant(leaf.leaf, row[index]).render(context)
            }
            if (leaves.size > 1) context.append(")")
        }
    }
}

internal class NativeEmbeddedNullPredicate(
    private val embedded: NativeEmbeddedNode<*>,
    private val negated: Boolean
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        val leaves = embedded.leaves
        if (leaves.size == 1) {
            NativeColumnNode<Any>(embedded.table, leaves[0].leaf, leaves[0].column).render(context)
            context.append(if (negated) " is not null" else " is null")
            return
        }
        if (negated) context.append("not (") else context.append("(")
        leaves.forEachIndexed { index, leaf ->
            if (index != 0) context.append(if (negated) " or " else " and ")
            NativeColumnNode<Any>(embedded.table, leaf.leaf, leaf.column).render(context)
            context.append(" is null")
        }
        context.append(")")
    }
}
