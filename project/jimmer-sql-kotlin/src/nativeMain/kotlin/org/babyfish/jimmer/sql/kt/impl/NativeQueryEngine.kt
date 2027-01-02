package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.Page
import org.babyfish.jimmer.Slice
import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.expr.AggregationExpression
import org.babyfish.jimmer.sql.ast.expr.AggregationKind
import org.babyfish.jimmer.sql.ast.expr.BinaryExpression
import org.babyfish.jimmer.sql.ast.expr.CaseExpression
import org.babyfish.jimmer.sql.ast.expr.CoalesceExpression
import org.babyfish.jimmer.sql.ast.expr.ColumnExpression
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.FunctionExpression
import org.babyfish.jimmer.sql.ast.expr.JoinKind
import org.babyfish.jimmer.sql.ast.expr.UnaryExpression
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.ast.expr.OrderSpec
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.ast.expr.SelectQueryBuilder
import org.babyfish.jimmer.sql.ast.expr.TupleExpression
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.OrderMode
import org.babyfish.jimmer.sql.ast.query.PageFactory
import org.babyfish.jimmer.sql.ast.query.PageSource
import org.babyfish.jimmer.sql.ast.expr.DeleteBuilder
import org.babyfish.jimmer.sql.ast.expr.UpdateBuilder
import org.babyfish.jimmer.sql.ast.tuple.*
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import org.babyfish.jimmer.sql.kt.ast.KSelectionExecutable
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode
import org.babyfish.jimmer.sql.kt.ast.mutation.*
import org.babyfish.jimmer.sql.kt.ast.query.*
import org.babyfish.jimmer.sql.kt.ast.table.*
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.query.specification.KSpecification
import org.babyfish.jimmer.sql.kt.impl.NativeRuntime
import org.babyfish.jimmer.sql.runtime.SqlConnection
import org.babyfish.jimmer.sql.runtime.TupleMapper
import kotlin.reflect.KClass

internal class NativeSelectColumn(
    val node: ExpressionNode<*>,
    val prop: ImmutableProp? = null
)

internal class NativePreparedSelection<R>(
    val columnCount: Int,
    val decode: (List<Any?>) -> R
)

internal interface NativeSelectionPlan<R> {
    fun prepare(scope: NativeQueryScope, columns: MutableList<NativeSelectColumn>): NativePreparedSelection<R>

    fun postProcess(con: SqlConnection?, results: List<Any?>): List<Any?> = results
}

internal class NativeQueryScope(
    val runtime: NativeRuntime,
    val root: NativeTableCore
) {
    var aliasCounter = 1
    val joins = mutableListOf<NativeJoin>()
    private val joinKeys = mutableSetOf<String>()
    private val joinCache = mutableMapOf<String, NativeTableCore>()
    private val canonicalReferenceJoins = mutableMapOf<String, NativeTableCore>()
    internal val filteringTables = mutableSetOf<String>()
    init {
        if (root.scope == null) {
            root.scope = this
        }
    }

    fun getCachedJoin(key: String): NativeTableCore? = joinCache[key]

    fun cacheJoin(key: String, table: NativeTableCore) {
        joinCache[key] = table
    }

    fun nextAlias(): String = "tb_${++aliasCounter}_"

    fun addJoin(
        source: NativeTableCore,
        target: NativeTableCore,
        outer: Boolean,
        condition: PredicateNode?,
        prop: ImmutableProp? = null
    ) {
        val key = "${source.alias}->${target.alias}:${target.immutableType.kotlinClass.qualifiedName}"
        if (joinKeys.add(key)) {
            var effectiveCondition = condition
            if (target !== root && target.immutableType.isEntity) {
                val filterPredicates = collectEntityFilterPredicates(
                    runtime,
                    this,
                    target,
                    target.immutableType
                )
                effectiveCondition = combinePredicates(effectiveCondition, combinedPredicates(filterPredicates))
            }
            joins.add(NativeJoin(source, target, outer, effectiveCondition, prop))
        }
    }

    fun cachedReferenceJoin(key: String): NativeTableCore? = canonicalReferenceJoins[key]

    fun cacheReferenceJoin(key: String, table: NativeTableCore) {
        canonicalReferenceJoins[key] = table
    }

    fun upgradeToInnerJoin(target: NativeTableCore) {
        for (index in joins.indices) {
            val join = joins[index]
            if (join.target === target && join.outer) {
                joins[index] = NativeJoin(join.source, join.target, false, join.condition, join.prop)
            }
        }
    }
}

internal class NativeJoin(
    val source: NativeTableCore,
    val target: NativeTableCore,
    var outer: Boolean,
    val condition: PredicateNode?,
    val prop: ImmutableProp? = null
)

internal class NativeOrder(
    val expression: ExpressionNode<*>,
    val descending: Boolean,
    val nullsFirst: Boolean?
)

internal class NativeEntityField(
    val prop: ImmutableProp,
    val index: Int,
    val kind: Kind,
    val child: NativeEntityPlan? = null,
    val embedded: NativeEmbeddedPlan? = null,
    val visible: Boolean = true
) {
    enum class Kind { SCALAR, REFERENCE, ID_ONLY, LIST_EMPTY, EMBEDDED, FORMULA, FORMULA_VALUE, TRANSIENT }
}

internal class NativeListFieldPlan(
    val prop: ImmutableProp,
    val childFetcher: Fetcher<*>?,
    val filter: org.babyfish.jimmer.sql.fetcher.FieldFilter<*>? = null
)

internal class NativeReferenceFieldPlan(
    val prop: ImmutableProp,
    val childFetcher: Fetcher<*>?,
    val rawId: Boolean = false
)

internal class NativeTypeBranchPlan(
    val type: ImmutableType,
    val plan: NativeEntityPlan
)

internal class NativeEntityPlan(
    val type: ImmutableType,
    val table: NativeTableCore,
    val fields: List<NativeEntityField>,
    val idIndex: Int?,
    val listFields: List<NativeListFieldPlan> = emptyList(),
    val referenceFields: List<NativeReferenceFieldPlan> = emptyList(),
    val transientFields: List<ImmutableProp> = emptyList(),
    val discriminatorProp: ImmutableProp? = null,
    val discriminatorIndex: Int? = null,
    val discriminatorTypes: Map<String, ImmutableType> = emptyMap(),
    val typeBranches: List<NativeTypeBranchPlan> = emptyList()
) {
    fun decode(values: List<Any?>): Any? {
        if (idIndex != null && values[idIndex] == null && table.nullable) {
            return null
        }
        val concreteType = if (discriminatorIndex != null && discriminatorTypes.isNotEmpty()) {
            val raw = values.getOrNull(discriminatorIndex)
            val key = when (raw) {
                null -> null
                is Enum<*> -> raw.name
                else -> raw.toString()
            }
            key?.let { discriminatorTypes[it] } ?: type
        } else {
            type
        }
        return Internal.produce(
            concreteType,
            null,
            true,
            DraftConsumer<Any> { draft ->
                val spi = draft as org.babyfish.jimmer.runtime.DraftSpi
                applyFields(spi, fields, values)
                for (branch in typeBranches) {
                    if (branch.type.isAssignableFrom(concreteType)) {
                        applyFields(spi, branch.plan.fields, values)
                    }
                }
            }
        )
    }

    private fun applyFields(
        spi: org.babyfish.jimmer.runtime.DraftSpi,
        fields: List<NativeEntityField>,
        values: List<Any?>
    ) {
        for (field in fields) {
            val raw = if (field.index >= 0) values.getOrNull(field.index) else null
            val value: Any? = when (field.kind) {
                NativeEntityField.Kind.SCALAR -> raw
                NativeEntityField.Kind.REFERENCE -> field.child?.decode(values)
                NativeEntityField.Kind.ID_ONLY ->
                    if (raw == null) null else org.babyfish.jimmer.ImmutableObjects.makeIdOnly<Any>(field.prop.targetType, raw)
                NativeEntityField.Kind.LIST_EMPTY -> emptyList<Any?>()
                NativeEntityField.Kind.EMBEDDED -> field.embedded?.decode(values)
                NativeEntityField.Kind.FORMULA -> null
                NativeEntityField.Kind.FORMULA_VALUE -> raw
                NativeEntityField.Kind.TRANSIENT -> null
            }
            if (field.kind == NativeEntityField.Kind.FORMULA) {
                spi.__show(field.prop.id, true)
            } else if (field.kind != NativeEntityField.Kind.TRANSIENT) {
                if (field.kind != NativeEntityField.Kind.REFERENCE &&
                    field.kind != NativeEntityField.Kind.EMBEDDED ||
                    value != null || field.prop.isNullable
                ) {
                    spi.__set(field.prop.id, value)
                }
                if (field.kind == NativeEntityField.Kind.FORMULA_VALUE) {
                    spi.__show(field.prop.id, true)
                }
            }
            val idViewBase = nativeIdViewBaseProp(field.prop)
            if (idViewBase != null) {
                spi.__show(field.prop.id, true)
                spi.__show(idViewBase.id, false)
            } else if (field.prop.category == ImmutablePropCategory.REFERENCE) {
                nativeIdViewPropOf(field.prop)?.let { idView ->
                    spi.__show(idView.id, false)
                }
            }
            if (!field.visible) {
                spi.__show(field.prop.id, false)
            }
        }
    }
}

internal object NativeEntityPlanBuilder {
    fun build(
        scope: NativeQueryScope,
        type: ImmutableType,
        table: NativeTableCore,
        fetcher: Fetcher<*>?,
        columns: MutableList<NativeSelectColumn>,
        includeId: Boolean = true
    ): NativeEntityPlan {
        table.materializeReferenceJoin()
        val fields = mutableListOf<NativeEntityField>()
        val listFields = mutableListOf<NativeListFieldPlan>()
        val referenceFields = mutableListOf<NativeReferenceFieldPlan>()
        val transientProps = mutableListOf<ImmutableProp>()
        val seen = mutableSetOf<String>()
        val idProp = type.idProp
        var idIndex: Int? = null
        val groupedDependencies =
            LinkedHashMap<ImmutableProp, MutableList<List<ImmutableProp>>>()

        fun addScalar(prop: ImmutableProp): Int {
            val index = columns.size
            columns.add(NativeSelectColumn(table.columnNode(prop), prop))
            return index
        }

        fun addField(
            prop: ImmutableProp,
            childFetcher: Fetcher<*>?,
            field: Field? = null,
            forcedPaths: List<List<ImmutableProp>> = emptyList(),
            selectAllWhenNoFetcher: Boolean = true,
            visible: Boolean = true,
            dependencyLeavesVisible: Boolean = false
        ) {
            if (!seen.add(prop.name)) return
            if (prop.isFormula || prop.isTransient) return
            if (prop.isNativeEmbedded()) {
                val plan = buildNativeEmbeddedPlan(
                    scope,
                    prop.targetType,
                    table,
                    listOf(prop),
                    childFetcher,
                    columns,
                    table.nullable || prop.isNullable,
                    forcedPaths.map { it.drop(1) },
                    selectAllWhenNoFetcher,
                    dependencyLeavesVisible
                )
                fields.add(
                    NativeEntityField(
                        prop,
                        -1,
                        NativeEntityField.Kind.EMBEDDED,
                        embedded = plan,
                        visible = visible
                    )
                )
                return
            }
            when (prop.category) {
                ImmutablePropCategory.SCALAR, ImmutablePropCategory.SCALAR_LIST -> {
                    val index = addScalar(prop)
                    fields.add(
                        NativeEntityField(
                            prop,
                            index,
                            NativeEntityField.Kind.SCALAR,
                            visible = visible
                        )
                    )
                    if (prop === idProp) idIndex = index
                }
                ImmutablePropCategory.REFERENCE -> {
                    val fetchType = field?.fetchType
                    val joinFetch = childFetcher != null &&
                        childFetcher.fieldMap.isNotEmpty() &&
                        (fetchType == org.babyfish.jimmer.sql.fetcher.ReferenceFetchType.JOIN_ALWAYS ||
                            fetchType == org.babyfish.jimmer.sql.fetcher.ReferenceFetchType.JOIN_IF_NO_CACHE)
                    if (joinFetch) {
                        val target = table.joinByProp(prop, table.nullable || prop.isNullable)
                        val child = build(scope, prop.targetType, target, childFetcher, columns)
                        fields.add(
                            NativeEntityField(
                                prop,
                                child.idIndex ?: -1,
                                NativeEntityField.Kind.REFERENCE,
                                child,
                                visible = visible
                            )
                        )
                    } else {
                        val index = columns.size
                        val targetIdProp = prop.targetType.idProp
                        columns.add(
                            NativeSelectColumn(
                                NativeColumnNode<Any>(table, targetIdProp, table.propColumn(prop)),
                                targetIdProp
                            )
                        )
                        fields.add(
                            NativeEntityField(
                                prop,
                                index,
                                NativeEntityField.Kind.ID_ONLY,
                                visible = visible
                            )
                        )
                        if (childFetcher != null && childFetcher.fieldMap.isNotEmpty()) {
                            referenceFields.add(
                                NativeReferenceFieldPlan(
                                    prop,
                                    childFetcher,
                                    rawId = field?.isRawId == true
                                )
                            )
                        }
                    }
                }
                ImmutablePropCategory.REFERENCE_LIST -> {
                    listFields.add(
                        NativeListFieldPlan(
                            prop,
                            childFetcher,
                            field?.filter
                        )
                    )
                    fields.add(
                        NativeEntityField(
                            prop,
                            -1,
                            NativeEntityField.Kind.LIST_EMPTY,
                            visible = visible
                        )
                    )
                }
            }
        }

        if (includeId) {
            addField(idProp, null)
        }
        val inheritanceInfo = type.inheritanceInfo
        val isPolymorphic = type.isEntity && inheritanceInfo != null &&
            (type.hasDerivedTypes() || !type.isInstantiable)
        var discriminatorProp: ImmutableProp? = null
        var discriminatorIndex: Int? = null
        val discriminatorTypes: Map<String, ImmutableType> = if (isPolymorphic) {
            val info = inheritanceInfo!!
            val prop = type.props[info.discriminatorProp.name] ?: info.discriminatorProp
            discriminatorProp = prop
            val index = columns.size
            columns.add(
                NativeSelectColumn(
                    table.columnNode(prop),
                    prop
                )
            )
            discriminatorIndex = index
            val requested = fetcher == null || fetcher.fieldMap.containsKey(prop.name)
            if (requested) {
                fields.add(
                    NativeEntityField(
                        prop,
                        index,
                        NativeEntityField.Kind.SCALAR
                    )
                )
                seen.add(prop.name)
            }
            val map = linkedMapOf<String, ImmutableType>()
            for (concrete in info.concreteTypes) {
                concrete.discriminatorValue?.let { value -> map[value] = concrete }
            }
            map
        } else {
            emptyMap()
        }
        if (fetcher == null) {
            for (prop in type.props.values) {
                if (prop.isFormula || prop.isTransient) continue
                if (prop.category == ImmutablePropCategory.SCALAR_LIST &&
                    isNativeIdViewProp(prop)
                ) {
                    continue
                }
                if (prop.isNativeEmbedded() ||
                    prop.category == ImmutablePropCategory.SCALAR ||
                    prop.category == ImmutablePropCategory.SCALAR_LIST ||
                    (prop.category == ImmutablePropCategory.REFERENCE &&
                        org.babyfish.jimmer.meta.immutablePropIsRemote(prop))
                ) {
                    addField(prop, null)
                }
            }
        } else {
            val formulaFields = mutableListOf<Field>()
            val regularFields = mutableListOf<Field>()
            val transientFields = mutableListOf<Field>()
            for (field in fetcher.fieldMap.values) {
                if (field.prop.isTransient) {
                    transientFields.add(field)
                } else if (field.prop.isFormula) {
                    formulaFields.add(field)
                } else {
                    regularFields.add(field)
                }
            }
            for (field in formulaFields) {
                if (field.prop.formulaSql == null) {
                    for (path in field.prop.formulaDependencyLeafPaths()) {
                        if (path.isEmpty()) continue
                        val paths = groupedDependencies.getOrPut(path[0]) { mutableListOf() }
                        if (paths.none { it.size == path.size && it.indices.all { index -> it[index] === path[index] } }) {
                            paths.add(path)
                        }
                    }
                }
            }
            for (field in regularFields) {
                val prop = field.prop
                val childFetcher = if (prop.category == ImmutablePropCategory.REFERENCE ||
                    prop.category == ImmutablePropCategory.REFERENCE_LIST ||
                    prop.isNativeEmbedded()
                ) field.getChildFetcher(false) else null
                if (prop.isNativeEmbedded()) {
                    addField(
                        prop,
                        childFetcher,
                        field,
                        groupedDependencies[prop] ?: emptyList(),
                        true
                    )
                } else {
                    addField(prop, childFetcher, field)
                }
            }
            for (field in transientFields) {
                val prop = field.prop
                if (seen.add(prop.name)) {
                    fields.add(
                        NativeEntityField(
                            prop,
                            -1,
                            NativeEntityField.Kind.TRANSIENT
                        )
                    )
                    transientProps.add(prop)
                }
            }
            for (field in formulaFields) {
                val prop = field.prop
                if (prop.isTransient || !seen.add(prop.name)) continue
                if (prop.formulaSql != null) {
                    val index = columns.size
                    columns.add(
                        NativeSelectColumn(
                            NativeColumnNode<Any>(table, prop, "", prop.formulaSql),
                            prop
                        )
                    )
                    fields.add(
                        NativeEntityField(
                            prop,
                            index,
                            NativeEntityField.Kind.FORMULA_VALUE
                        )
                    )
                } else {
                    fields.add(
                        NativeEntityField(
                            prop,
                            -1,
                            NativeEntityField.Kind.FORMULA
                        )
                    )
                }
            }
            for ((top, paths) in groupedDependencies) {
                if (seen.contains(top.name)) continue
                if (top.isFormula || top.isTransient) continue
                if (top.isNativeEmbedded()) {
                    addField(top, null, null, paths, false, false, true)
                } else if (top.category == ImmutablePropCategory.SCALAR ||
                    top.category == ImmutablePropCategory.SCALAR_LIST
                ) {
                    addField(top, null, null, emptyList(), true, false)
                }
            }
        }
        idIndex = fields.firstOrNull { it.prop === idProp }?.index
        val branchPlans = mutableListOf<NativeTypeBranchPlan>()
        if (fetcher is FetcherImplementor<*>) {
            val branches = fetcher.__getTypeBranchFetcherMap()
            if (branches.isNotEmpty() && inheritanceInfo != null) {
                val info = inheritanceInfo
                val rootDiscriminator = discriminatorProp ?: info.discriminatorProp
                val rootIdColumn = nativeColumnName(idProp)
                for ((branchType, branchFetcher) in branches) {
                    if (branchType === type) continue
                    val discriminatorValue = branchType.discriminatorValue ?: continue
                    val alias = scope.nextAlias()
                    val branchTable = NativeTableCore(
                        scope,
                        branchType,
                        alias,
                        true
                    )
                    val branchIdProp = branchType.idProp
                    val branchDiscProp =
                        branchType.props[rootDiscriminator.name] ?: rootDiscriminator
                    val condition = org.babyfish.jimmer.sql.ast.expr.LogicalPredicate(
                        "and",
                        org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                            NativeColumnNode<Any>(table, idProp, rootIdColumn),
                            org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                            NativeColumnNode<Any>(
                                branchTable,
                                branchIdProp,
                                nativeColumnName(branchIdProp)
                            )
                        ),
                        org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                            NativeColumnNode<Any>(
                                branchTable,
                                branchDiscProp,
                                table.propColumn(branchDiscProp)
                            ),
                            org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                            org.babyfish.jimmer.sql.ast.expr.ConstantExpression(discriminatorValue)
                        )
                    )
                    scope.addJoin(table, branchTable, true, condition, null)
                    val branchPlan = build(
                        scope,
                        branchType,
                        branchTable,
                        branchFetcher,
                        columns,
                        includeId = false
                    )
                    branchPlans.add(NativeTypeBranchPlan(branchType, branchPlan))
                }
            }
        }
        return NativeEntityPlan(
            type,
            table,
            fields,
            idIndex,
            listFields,
            referenceFields,
            transientProps,
            discriminatorProp,
            discriminatorIndex,
            discriminatorTypes,
            branchPlans
        )
    }
}

internal class NativeEntitySelectionPlan<T : Any>(
    private val table: NativeTableCore,
    private val fetcher: Fetcher<*>?,
    private val staticType: KClass<*>?
) : NativeSelectionPlan<T> {
    private var lastPlan: NativeEntityPlan? = null
    private var lastScope: NativeQueryScope? = null

    @Suppress("UNCHECKED_CAST")
    override fun prepare(
        scope: NativeQueryScope,
        columns: MutableList<NativeSelectColumn>
    ): NativePreparedSelection<T> {
        val start = columns.size
        var fetchedType: ImmutableType = table.immutableType
        var effectiveFetcher = fetcher
        var converter: ((Any) -> Any?)? = null
        if (staticType != null) {
            val metadata = DtoMetadata.of<Any, Any>(staticType as KClass<Any>)
            fetchedType = metadata.fetcher.immutableType
            effectiveFetcher = metadata.fetcher
            converter = { value -> metadata.converter.apply(value as Any) }
        }
        val plan = NativeEntityPlanBuilder.build(scope, fetchedType, table, effectiveFetcher, columns)
        lastPlan = plan
        lastScope = scope
        val count = columns.size - start
        return NativePreparedSelection(count) { values ->
            val decoded = plan.decode(values)
            val converted = if (decoded != null && converter != null) converter.invoke(decoded) else decoded
            converted as T
        }
    }

    override fun postProcess(con: SqlConnection?, results: List<Any?>): List<Any?> {
        val plan = lastPlan ?: return results
        val scope = lastScope ?: return results
        var current = results
        if (plan.listFields.isNotEmpty() || plan.referenceFields.isNotEmpty()) {
            current = NativeFetcherListLoader.process(scope.runtime, con, plan, current)
        }
        if (plan.transientFields.isNotEmpty()) {
            current = NativeTransientLoader.process(scope.runtime, con, plan, current)
        }
        return current
    }
}

internal fun expressionDbType(node: ExpressionNode<*>?): DbType? = when (node) {
    null -> null
    is NativeColumnNode<*> -> nativeDbType(node.prop)
    is NativeBaseColumnRefNode -> node.dbType
    is AggregationExpression<*> -> node.type ?: when (node.kind) {
        AggregationKind.MIN, AggregationKind.MAX, AggregationKind.SUM ->
            expressionDbType(node.expression)
        else -> null
    }
    is BinaryExpression<*> -> node.type ?: expressionDbType(node.left) ?: expressionDbType(node.right)
    is UnaryExpression<*> -> node.type ?: expressionDbType(node.expression)
    is FunctionExpression<*> -> node.type
    is ConstantExpression<*> -> node.type
    is ColumnExpression<*> -> node.type
    is CoalesceExpression<*> -> node.expressions.firstNotNullOfOrNull { expressionDbType(it) }
    is CaseExpression<*> -> node.elseExpression?.let { expressionDbType(it) }
        ?: node.whens.firstOrNull()?.let { expressionDbType(it.result) }
    else -> null
}

private fun convertExpressionValue(node: ExpressionNode<*>, value: Any?): Any? {
    if (value == null) return null
    return when (expressionDbType(node)) {
        DbType.LONG -> (value as? Number)?.toLong() ?: value
        DbType.INT -> (value as? Number)?.toInt() ?: value
        DbType.SHORT -> (value as? Number)?.toShort() ?: value
        DbType.BYTE -> (value as? Number)?.toByte() ?: value
        DbType.DOUBLE -> when (value) {
            is Double -> value
            is Number -> value.toDouble()
            else -> value.toString().toDoubleOrNull() ?: value
        }
        DbType.FLOAT -> when (value) {
            is Float -> value
            is Number -> value.toFloat()
            else -> value.toString().toFloatOrNull() ?: value
        }
        DbType.STRING -> value.toString()
        DbType.BOOLEAN -> when (value) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            else -> value
        }
        else -> value
    }
}

internal class NativeNodeSelectionPlan<T>(
    private val node: ExpressionNode<*>
) : NativeSelectionPlan<T> {
    @Suppress("UNCHECKED_CAST")
    override fun prepare(
        scope: NativeQueryScope,
        columns: MutableList<NativeSelectColumn>
    ): NativePreparedSelection<T> {
        val start = columns.size
        if (node is NativeEmbeddedNode<*>) {
            val plan = buildNativeEmbeddedPlan(
                scope,
                node.embeddedType,
                node.table,
                node.path,
                null,
                columns,
                node.nullable
            )
            val count = columns.size - start
            return NativePreparedSelection(count) { values ->
                plan.decode(values) as T
            }
        }
        val tuple = node as? TupleExpression
        if (tuple != null) {
            val childNodes = tuple.expressions
            for (child in childNodes) {
                materializeExpressionJoins(child)
                columns.add(NativeSelectColumn(scalarExpressionNode(child), (child as? NativeColumnNode<*>)?.prop))
            }
            val count = columns.size - start
            return NativePreparedSelection(count) { values ->
                val args = Array<Any?>(childNodes.size) { index ->
                    convertExpressionValue(childNodes[index], values[start + index])
                }
                tupleValue(args) as T
            }
        }
        materializeExpressionJoins(node)
        val prop = (node as? NativeColumnNode<*>)?.prop
        columns.add(NativeSelectColumn(scalarExpressionNode(node), prop))
        return NativePreparedSelection(1) { values ->
            convertExpressionValue(node, values[start]) as T
        }
    }
}

private fun tupleValue(args: Array<Any?>): Any = when (args.size) {
    2 -> Tuple2(args[0], args[1])
    3 -> Tuple3(args[0], args[1], args[2])
    4 -> Tuple4(args[0], args[1], args[2], args[3])
    5 -> Tuple5(args[0], args[1], args[2], args[3], args[4])
    6 -> Tuple6(args[0], args[1], args[2], args[3], args[4], args[5])
    7 -> Tuple7(args[0], args[1], args[2], args[3], args[4], args[5], args[6])
    8 -> Tuple8(args[0], args[1], args[2], args[3], args[4], args[5], args[6], args[7])
    9 -> Tuple9(args[0], args[1], args[2], args[3], args[4], args[5], args[6], args[7], args[8])
    else -> throw IllegalArgumentException("Unsupported tuple size: ${args.size}")
}

internal class NativeEmbeddedSelectionPlan<T : Any>(
    private val table: NativeTableCore,
    private val path: List<ImmutableProp>,
    private val fetcher: Fetcher<*>?,
    private val staticType: KClass<*>?
) : NativeSelectionPlan<T> {
    @Suppress("UNCHECKED_CAST")
    override fun prepare(
        scope: NativeQueryScope,
        columns: MutableList<NativeSelectColumn>
    ): NativePreparedSelection<T> {
        val start = columns.size
        var effectiveFetcher = fetcher
        var converter: ((Any) -> Any?)? = null
        if (staticType != null) {
            val metadata = DtoMetadata.of<Any, Any>(staticType as KClass<Any>)
            effectiveFetcher = metadata.fetcher
            converter = { value -> metadata.converter.apply(value as Any) }
        }
        val type = nativeEmbeddedType(path)
        val plan = buildNativeEmbeddedPlan(
            scope,
            type,
            table,
            path,
            effectiveFetcher,
            columns,
            table.nullable || path.any { it.isNullable }
        )
        val count = columns.size - start
        return NativePreparedSelection(count) { values ->
            val decoded = plan.decode(values)
            val converted = if (decoded != null && converter != null) converter.invoke(decoded) else decoded
            converted as T
        }
    }
}

internal class NativeCompositeSelectionPlan<R>(
    private val plans: List<NativeSelectionPlan<Any?>>,
    private val creator: (Array<Any?>) -> R
) : NativeSelectionPlan<R> {
    override fun prepare(
        scope: NativeQueryScope,
        columns: MutableList<NativeSelectColumn>
    ): NativePreparedSelection<R> {
        val start = columns.size
        val prepared = plans.map { it.prepare(scope, columns) }
        val count = columns.size - start
        return NativePreparedSelection(count) { values ->
            val args = Array<Any?>(prepared.size) { prepared[it].decode(values) }
            creator(args)
        }
    }
}

@Suppress("UNCHECKED_CAST")
internal fun selectionPlanOf(selection: Selection<*>): NativeSelectionPlan<Any?> =
    when (selection) {
        is NativeFetchSelection<*> -> NativeEntitySelectionPlan<Any>(
            selection.table,
            selection.fetcher,
            selection.staticType
        ) as NativeSelectionPlan<Any?>
        is NativeEmbeddedFetchSelection<*> -> NativeEmbeddedSelectionPlan<Any>(
            selection.table,
            selection.path,
            selection.fetcher,
            selection.staticType
        ) as NativeSelectionPlan<Any?>
        is NativeNonNullTable<*> ->
            if (selection.core.immutableType is NativeAssociationType) {
                NativeAssociationSelectionPlan(selection.core, selection.core.nullable) as NativeSelectionPlan<Any?>
            } else {
                NativeEntitySelectionPlan<Any>(selection.core, null, null) as NativeSelectionPlan<Any?>
            }
        is NativeNullableTable<*> ->
            if (selection.core.immutableType is NativeAssociationType) {
                NativeAssociationSelectionPlan(selection.core, true) as NativeSelectionPlan<Any?>
            } else {
                NativeEntitySelectionPlan<Any>(selection.core, null, null) as NativeSelectionPlan<Any?>
            }
        is KExpression<*> -> NativeNodeSelectionPlan<Any?>(selection.nativeNode) as NativeSelectionPlan<Any?>
        is TupleMapper<*> -> {
            val mapper = selection as TupleMapper<Any>
            NativeCompositeSelectionPlan(mapper.getSelections().map { selectionPlanOf(it) }) { mapper.createTuple(it) }
        }
        else -> throw IllegalArgumentException("Unsupported selection type: ${selection::class}")
    }

internal class NativeFetchSelection<T : Any>(
    val table: NativeTableCore,
    val fetcher: Fetcher<*>?,
    val staticType: KClass<*>?
) : Selection<T>

internal class NativeQueryState(
    val runtime: NativeRuntime,
    val scope: NativeQueryScope,
    val rootTable: NativeTableCore,
    val predicates: List<PredicateNode>,
    val groupBys: List<ExpressionNode<*>>,
    val having: List<PredicateNode>,
    val orders: List<NativeOrder>,
    val distinct: Boolean,
    val limit: Int?,
    val offset: Long?,
    val forUpdate: Boolean,
    val hint: String?,
    val rootless: Boolean = false,
    val reverseSorting: Boolean = false,
    val reverseSortOptimizationEnabled: Boolean? = null,
    val baseSource: NativeBaseQuerySource? = null
)

internal class NativeUnionPart<R>(
    val operator: String,
    val query: NativeRootQueryImpl<*, R>
)

internal class NativeRootQueryImpl<P : KPropsLike, R>(
    private val state: NativeQueryState,
    private val selectionPlans: List<NativeSelectionPlan<*>>,
    private val resultMapper: (List<Any?>) -> R,
    private val tableValue: P,
    private val unionParts: List<NativeUnionPart<R>> = emptyList()
) : KConfigurableRootQuery<P, R> {

    private fun prepared(): Pair<List<NativeSelectColumn>, NativePreparedSelection<R>> {
        val columns = mutableListOf<NativeSelectColumn>()
        val prepared = selectionPlans.map { it.prepare(state.scope, columns) }
        return columns to NativePreparedSelection(columns.size) { values ->
            if (prepared.size == 1) {
                @Suppress("UNCHECKED_CAST")
                prepared[0].decode(values) as R
            } else {
                resultMapper(prepared.map { it.decode(values) })
            }
        }
    }

    private fun prepareForUnion(): Pair<List<NativeSelectColumn>, org.babyfish.jimmer.sql.db.SqlCommand> {
        val columns = mutableListOf<NativeSelectColumn>()
        selectionPlans.forEach { it.prepare(state.scope, columns) }
        return columns to buildCommand(columns)
    }

    private fun buildCommand(columns: List<NativeSelectColumn>): org.babyfish.jimmer.sql.db.SqlCommand {
        val builder = SelectQueryBuilder(
            columns.map { it.node },
            state.runtime.dialectName,
            bindLimitAsInt = true
        )
        if (state.distinct) {
            builder.distinct()
        }
        if (state.baseSource?.cte != null) {
            builder.prefix(state.baseSource.renderCteSql())
            builder.from(state.baseSource.cte.name, null)
        } else if (state.baseSource != null) {
            builder.from(state.baseSource.renderSql(), state.rootTable.alias)
        } else {
            builder.from(nativeTableName(state.rootTable.physicalType), state.rootTable.alias)
        }
        for (join in state.scope.joins) {
            builder.join(
                nativeTableName(join.target.physicalType),
                join.target.alias,
                if (join.outer) JoinKind.LEFT else JoinKind.INNER,
                join.condition
            )
        }
        var predicate: PredicateNode? = null
        for (p in state.predicates) {
            predicate = if (predicate == null) p else predicate.and(p)
        }
        builder.where(predicate)
        if (state.groupBys.isNotEmpty()) {
            builder.groupBy(*state.groupBys.toTypedArray())
        }
        for (p in state.having) {
            builder.having(p)
        }
        for (order in state.orders) {
            builder.orderBy(scalarExpressionNode(order.expression), order.descending, order.nullsFirst)
        }
        state.limit?.let { builder.limit(it.toLong()) }
        state.offset?.let { builder.offset(it) }
        builder.forUpdate(state.forUpdate)
        var command = builder.build()
        if (state.reverseSorting) {
            val suffix = " order by "
            val index = command.sql.indexOf(suffix)
            if (index >= 0) {
                command = command.copy(
                    sql = command.sql.substring(0, index) +
                        " /* reverse sorting optimization */" +
                        command.sql.substring(index)
                )
            }
        }
        val hint = state.hint ?: return command
        val normalized = if (hint.startsWith("/*")) hint else "/*+ $hint */"
        val sql = if (command.sql.startsWith("select distinct ", ignoreCase = true)) {
            command.sql.substring(0, 16) + normalized + " " + command.sql.substring(16)
        } else if (command.sql.startsWith("select ", ignoreCase = true)) {
            command.sql.substring(0, 7) + normalized + " " + command.sql.substring(7)
        } else {
            normalized + " " + command.sql
        }
        return command.copy(sql = sql)
    }

    override fun execute(con: SqlConnection?): List<R> {
        val (columns, prepared) = prepared()
        val command = if (unionParts.isEmpty()) buildCommand(columns) else {
            val commands = mutableListOf<Pair<String, org.babyfish.jimmer.sql.db.SqlCommand>>()
            commands.add("" to buildCommand(columns))
            for (part in unionParts) {
                val (_, rightCommand) = part.query.prepareForUnion()
                commands.add(part.operator to rightCommand)
            }
            val sql = StringBuilder()
            val parameters = mutableListOf<org.babyfish.jimmer.sql.db.SqlParameter>()
            val parenthesize = state.runtime.dialectName != "sqlite"
            commands.forEachIndexed { index, (operator, cmd) ->
                if (index > 0) sql.append(" ").append(operator).append(" ")
                if (parenthesize) sql.append("(")
                sql.append(cmd.sql)
                if (parenthesize) sql.append(")")
                for (p in cmd.parameters) {
                    parameters.add(p.copy(index = parameters.size + 1))
                }
            }
            org.babyfish.jimmer.sql.db.SqlCommand(sql.toString(), parameters)
        }
        val rows = state.runtime.queryRows(con, command, columns)
        var result: List<Any?> = rows.map { prepared.decode(it) }
        if (selectionPlans.size == 1) {
            result = selectionPlans[0].postProcess(con, result)
        }
        @Suppress("UNCHECKED_CAST")
        return result as List<R>
    }

    override fun stream(con: SqlConnection?): org.babyfish.jimmer.sql.compat.PlatformStream<R> {
        execute(con)
        return object : org.babyfish.jimmer.sql.compat.PlatformStream<R> {}
    }

    override fun fetchOne(con: SqlConnection?): R =
        fetchOneOrNull(con) ?: throw org.babyfish.jimmer.sql.exception.EmptyResultException()

    override fun fetchOneOrNull(con: SqlConnection?): R? {
        val list = limit(2).execute(con)
        if (list.size > 1) throw org.babyfish.jimmer.sql.exception.TooManyResultsException()
        return list.firstOrNull()
    }

    override fun fetchFirst(con: SqlConnection?): R =
        fetchFirstOrNull(con) ?: throw org.babyfish.jimmer.sql.exception.EmptyResultException()

    override fun fetchFirstOrNull(con: SqlConnection?): R? = limit(1).execute(con).firstOrNull()

    override fun <X> map(con: SqlConnection?, mapper: (R) -> X): List<X> = execute(con).map(mapper)

    override fun forEach(con: SqlConnection?, batchSize: Int, block: (R) -> Unit) {
        execute(con).forEach(block)
    }

    private fun withUnion(operator: String, other: KTypedRootQuery<R>): KTypedRootQuery<R> {
        val right = other as? NativeRootQueryImpl<*, R>
            ?: throw IllegalArgumentException("Cannot combine native query with ${other::class}")
        return NativeRootQueryImpl(
            state, selectionPlans, resultMapper, tableValue,
            unionParts + NativeUnionPart(operator, right)
        )
    }

    override fun union(other: KTypedRootQuery<R>): KTypedRootQuery<R> = withUnion("union", other)
    override fun unionAll(other: KTypedRootQuery<R>): KTypedRootQuery<R> = withUnion("union all", other)
    override fun minus(other: KTypedRootQuery<R>): KTypedRootQuery<R> = withUnion("except", other)
    override fun intersect(other: KTypedRootQuery<R>): KTypedRootQuery<R> = withUnion("intersect", other)

    override fun <P2 : Any> fetchPage(
        pageIndex: Int,
        pageSize: Int,
        con: SqlConnection?,
        pageFactory: PageFactory<R, P2>
    ): P2 {
        if (pageSize == 0 || pageSize == -1 || pageSize == Int.MAX_VALUE) {
            val allRows = execute(con)
            return pageFactory.create(
                allRows,
                allRows.size.toLong(),
                pageSource(0, Int.MAX_VALUE)
            )
        }
        if (pageIndex < 0) {
            return pageFactory.create(emptyList(), 0L, pageSource(0, pageSize))
        }
        val offset = pageIndex.toLong() * pageSize
        if (offset > Long.MAX_VALUE - pageSize) {
            throw IllegalArgumentException("offset is too big")
        }
        val total = count(con)
        if (offset >= total) {
            return pageFactory.create(emptyList(), total, pageSource(pageIndex, pageSize))
        }
        val reverseEnabled = state.reverseSortOptimizationEnabled
            ?: state.runtime.configuration.reverseSortOptimizationEnabled
        val useReverse = reverseEnabled &&
            state.orders.isNotEmpty() &&
            offset + pageSize / 2 > total / 2
        val rows: List<R> = if (useReverse) {
            var limit = pageSize
            var reversedOffset = total - offset - pageSize
            if (reversedOffset < 0) {
                limit = pageSize + reversedOffset.toInt()
                reversedOffset = 0
            }
            val reversed = copy(
                orders = state.orders.map { NativeOrder(it.expression, !it.descending, it.nullsFirst) },
                limit = limit,
                offset = reversedOffset,
                reverseSorting = true
            ).execute(con)
            reversed.reversed()
        } else {
            limit(pageSize, offset).execute(con)
        }
        return pageFactory.create(rows, total, pageSource(pageIndex, pageSize))
    }

    private fun pageSource(pageIndex: Int, pageSize: Int): PageSource =
        object : PageSource {
            override val pageIndex: Int = pageIndex
            override val pageSize: Int = pageSize
            override val orders: List<Order> = emptyList()
            override val sqlClient: org.babyfish.jimmer.sql.runtime.SqlClientImplementor
                get() = throw IllegalStateException("Native query has no legacy SqlClientImplementor")
        }

    override fun fetchPage(pageIndex: Int, pageSize: Int, con: SqlConnection?): Page<R> =
        fetchPage(pageIndex, pageSize, con, PageFactory.standard())

    private fun count(con: SqlConnection?): Long {
        val container = NativeCountQuery(state)
        return container.execute(con)
    }

    override fun fetchSlice(limit: Int, offset: Int, con: SqlConnection?): Slice<R> {
        val rows = limit(limit + 1, offset.toLong()).execute(con)
        val hasMore = rows.size > limit
        val pageRows = if (hasMore) rows.subList(0, limit) else rows
        return Slice(pageRows, offset == 0, !hasMore)
    }

    override fun <X> reselect(block: KMutableRootQuery<P>.() -> KConfigurableRootQuery<P, X>): KConfigurableRootQuery<P, X> {
        val mutable = NativeMutableRootQueryImpl<P>(
            state.runtime, state.scope, state.rootTable,
            state.predicates.toMutableList(), state.groupBys.toMutableList(),
            state.having.toMutableList(), state.orders.toMutableList(),
            state.distinct, state.limit, state.offset, state.forUpdate, state.hint,
            tableValue
        )
        return block(mutable)
    }

    private fun copy(
        distinct: Boolean = state.distinct,
        limit: Int? = state.limit,
        offset: Long? = state.offset,
        orders: List<NativeOrder> = state.orders,
        forUpdate: Boolean = state.forUpdate,
        hint: String? = state.hint,
        reverseSorting: Boolean = state.reverseSorting,
        reverseSortOptimizationEnabled: Boolean? = state.reverseSortOptimizationEnabled
    ): NativeRootQueryImpl<P, R> = NativeRootQueryImpl(
        NativeQueryState(
            state.runtime, state.scope, state.rootTable, state.predicates, state.groupBys,
            state.having, orders, distinct, limit, offset, forUpdate, hint,
            rootless = state.rootless,
            reverseSorting = reverseSorting,
            reverseSortOptimizationEnabled = reverseSortOptimizationEnabled,
            baseSource = state.baseSource
        ),
        selectionPlans, resultMapper, tableValue, unionParts
    )

    override fun distinct(): KConfigurableRootQuery<P, R> = copy(distinct = true)
    override fun limit(limit: Int): KConfigurableRootQuery<P, R> = copy(limit = limit)
    override fun offset(offset: Long): KConfigurableRootQuery<P, R> = copy(offset = offset)
    override fun limit(limit: Int, offset: Long): KConfigurableRootQuery<P, R> = copy(limit = limit, offset = offset)
    override fun withoutSortingAndPaging(): KConfigurableRootQuery<P, R> =
        copy(limit = null, offset = null, orders = emptyList())
    override fun reverseSorting(): KConfigurableRootQuery<P, R>? {
        if (state.orders.isEmpty()) return null
        return copy(
            orders = state.orders.map { NativeOrder(it.expression, !it.descending, it.nullsFirst) },
            reverseSorting = true
        )
    }
    override fun setReverseSortOptimizationEnabled(enabled: Boolean): KConfigurableRootQuery<P, R> =
        copy(reverseSortOptimizationEnabled = enabled)
    override fun forUpdate(forUpdate: Boolean): KConfigurableRootQuery<P, R> = copy(forUpdate = forUpdate)
    override fun forUpdate(lockMode: LockMode, lockWait: LockWait): KConfigurableRootQuery<P, R> = copy(forUpdate = true)
    override fun hint(hint: String?): KConfigurableRootQuery<P, R> = copy(hint = hint)
}

internal class NativeCountQuery(private val state: NativeQueryState) {
    fun execute(con: SqlConnection?): Long {
        val columns = mutableListOf(
            NativeSelectColumn(
                org.babyfish.jimmer.sql.ast.expr.RawExpression<Long>("count(1)")
            )
        )
        val builder = SelectQueryBuilder(columns.map { it.node }, state.runtime.dialectName)
        if (state.baseSource?.cte != null) {
            builder.prefix(state.baseSource.renderCteSql())
            builder.from(state.baseSource.cte.name, null)
        } else if (state.baseSource != null) {
            builder.from(state.baseSource.renderSql(), state.rootTable.alias)
        } else {
            builder.from(nativeTableName(state.rootTable.physicalType), state.rootTable.alias)
        }
        for (join in state.scope.joins) {
            builder.join(
                nativeTableName(join.target.physicalType),
                join.target.alias,
                if (join.outer) JoinKind.LEFT else JoinKind.INNER,
                join.condition
            )
        }
        var predicate: PredicateNode? = null
        for (p in state.predicates) predicate = if (predicate == null) p else predicate.and(p)
        builder.where(predicate)
        val row = state.runtime.queryOneRow(con, builder.build(), columns)
        return (row?.firstOrNull() as? Number)?.toLong() ?: 0L
    }
}
internal open class NativeMutableRootQueryImpl<P : KPropsLike>(
    val runtime: NativeRuntime,
    val scope: NativeQueryScope,
    val rootTable: NativeTableCore,
    val predicates: MutableList<PredicateNode>,
    val groupBys: MutableList<ExpressionNode<*>>,
    val having: MutableList<PredicateNode>,
    val orders: MutableList<NativeOrder>,
    var distinct: Boolean = false,
    var limit: Int? = null,
    var offset: Long? = null,
    var forUpdate: Boolean = false,
    var hint: String? = null,
    override val table: P,
    private val baseSource: NativeBaseQuerySource? = null
) : KMutableRootQuery<P> {
    constructor(
        runtime: NativeRuntime,
        scope: NativeQueryScope,
        rootTable: NativeTableCore,
        table: P,
        baseSource: NativeBaseQuerySource? = null
    ) :
        this(
            runtime, scope, rootTable, mutableListOf(), mutableListOf(), mutableListOf(), mutableListOf(),
            table = table, baseSource = baseSource
        )

    override fun where(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) {
            if (p != null) {
                val node = p.nativeNode as? PredicateNode
                    ?: throw IllegalArgumentException("Predicate expression must be a PredicateNode")
                materializeExpressionJoins(node)
                this.predicates.add(node)
            }
        }
    }

    override fun where(block: () -> KNonNullExpression<Boolean>?) {
        where(block())
    }

    override fun orderBy(vararg expressions: KExpression<*>?) {
        for (expression in expressions) {
            if (expression != null) {
                materializeExpressionJoins(expression.nativeNode)
                orders.add(NativeOrder(scalarExpressionNode(expression.nativeNode), false, null))
            }
        }
    }

    override fun orderBy(vararg orders: Order?) {
        for (order in orders) {
            if (order != null) addLegacyOrder(order)
        }
    }

    override fun orderBy(orders: List<Order?>) {
        for (order in orders) {
            if (order != null) addLegacyOrder(order)
        }
    }

    private fun addLegacyOrder(order: Order) {
        val expression = order.expression
            ?: throw IllegalArgumentException("Native order expression cannot be null")
        var orderNode: ExpressionNode<*> = expression.expressionNode()
        if (orderNode is org.babyfish.jimmer.sql.ast.expr.ColumnExpression<*>) {
            val prop = rootTable.immutableType.props[orderNode.sql]
            if (prop != null) {
                orderNode = NativeColumnNode<Any>(rootTable, prop, rootTable.propColumn(prop))
            }
        }
        materializeExpressionJoins(orderNode)
        this.orders.add(
            NativeOrder(
                orderNode,
                order.orderMode == OrderMode.DESC,
                when (order.nullOrderMode) {
                    NullOrderMode.NULLS_FIRST -> true
                    NullOrderMode.NULLS_LAST -> false
                    else -> null
                }
            )
        )
    }

    override fun groupBy(vararg expressions: KExpression<*>) {
        for (expression in expressions) {
            materializeExpressionJoins(expression.nativeNode)
            groupBys.add(expression.nativeNode)
        }
    }

    override fun having(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) {
            if (p != null) {
                val node = p.nativeNode as? PredicateNode ?: error("Invalid having predicate")
                materializeExpressionJoins(node)
                having.add(node)
            }
        }
    }

    override fun typeMatchMode(mode: org.babyfish.jimmer.sql.ast.TypeMatchMode) {
        if (mode != org.babyfish.jimmer.sql.ast.TypeMatchMode.EXACT) return
        val type = rootTable.immutableType
        val info = type.inheritanceInfo ?: return
        if (!type.isEntity || info.rootType !== type || !type.isInstantiable) return
        val value = type.discriminatorValue ?: return
        val discriminator = type.props[info.discriminatorProp.name] ?: info.discriminatorProp
        predicates.add(
            org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                NativeColumnNode<Any>(rootTable, discriminator, rootTable.propColumn(discriminator)),
                org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                org.babyfish.jimmer.sql.ast.expr.ConstantExpression(value)
            )
        )
    }

    override fun jdbc(block: org.babyfish.jimmer.sql.kt.ast.KJdbcOptionsDsl.() -> Unit) {
        val dsl = org.babyfish.jimmer.sql.kt.ast.KJdbcOptionsDsl(DummyJdbcConfigurable)
        dsl.block()
    }

    override val subQueries: KSubQueries<P>
        get() = NativeSubQueries(runtime, table)

    override val wildSubQueries: KWildSubQueries<P>
        get() = NativeWildSubQueries(runtime, table)

    private fun effectivePredicates(): List<PredicateNode> {
        if (baseSource != null) return predicates.toList()
        val filters = collectEntityFilterPredicates(
            runtime,
            scope,
            rootTable,
            rootTable.immutableType
        )
        return predicates.toList() + filters
    }

    private fun <T> selectPlans(
        plans: List<NativeSelectionPlan<*>>,
        mapper: (List<Any?>) -> T
    ): KConfigurableRootQuery<P, T> = NativeRootQueryImpl(
        NativeQueryState(
            runtime, scope, rootTable, effectivePredicates(), groupBys.toList(),
            having.toList(), orders.toList(), distinct, limit, offset, forUpdate, hint,
            baseSource = baseSource
        ),
        plans, mapper, table
    )

    private fun <T> selectOne(selection: Selection<T>): KConfigurableRootQuery<P, T> {
        @Suppress("UNCHECKED_CAST")
        val plan = selectionPlanOf(selection) as NativeSelectionPlan<T>
        return NativeRootQueryImpl(
            NativeQueryState(
                runtime, scope, rootTable, effectivePredicates(), groupBys.toList(),
                having.toList(), orders.toList(), distinct, limit, offset, forUpdate, hint,
                baseSource = baseSource
            ),
            listOf(plan),
            { values -> values[0] as T },
            table
        )
    }

    override fun <T> select(selection: Selection<T>): KConfigurableRootQuery<P, T> = selectOne(selection)

    override fun <T1, T2> select(selection1: Selection<T1>, selection2: Selection<T2>): KConfigurableRootQuery<P, Tuple2<T1, T2>> =
        selectPair(selection1, selection2) { Tuple2(it[0] as T1, it[1] as T2) }

    override fun <T1, T2, T3> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>): KConfigurableRootQuery<P, Tuple3<T1, T2, T3>> =
        selectPair(selection1, selection2, selection3) { Tuple3(it[0] as T1, it[1] as T2, it[2] as T3) }

    override fun <T1, T2, T3, T4> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>): KConfigurableRootQuery<P, Tuple4<T1, T2, T3, T4>> =
        selectPair(selection1, selection2, selection3, selection4) { Tuple4(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4) }

    override fun <T1, T2, T3, T4, T5> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>): KConfigurableRootQuery<P, Tuple5<T1, T2, T3, T4, T5>> =
        selectPair(selection1, selection2, selection3, selection4, selection5) { Tuple5(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5) }

    override fun <T1, T2, T3, T4, T5, T6> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>, selection6: Selection<T6>): KConfigurableRootQuery<P, Tuple6<T1, T2, T3, T4, T5, T6>> =
        selectPair(selection1, selection2, selection3, selection4, selection5, selection6) { Tuple6(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6) }

    override fun <T1, T2, T3, T4, T5, T6, T7> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>, selection6: Selection<T6>, selection7: Selection<T7>): KConfigurableRootQuery<P, Tuple7<T1, T2, T3, T4, T5, T6, T7>> =
        selectPair(selection1, selection2, selection3, selection4, selection5, selection6, selection7) { Tuple7(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7) }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>, selection6: Selection<T6>, selection7: Selection<T7>, selection8: Selection<T8>): KConfigurableRootQuery<P, Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> =
        selectPair(selection1, selection2, selection3, selection4, selection5, selection6, selection7, selection8) { Tuple8(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7, it[7] as T8) }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>, selection6: Selection<T6>, selection7: Selection<T7>, selection8: Selection<T8>, selection9: Selection<T9>): KConfigurableRootQuery<P, Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> =
        selectPair(selection1, selection2, selection3, selection4, selection5, selection6, selection7, selection8, selection9) { Tuple9(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7, it[7] as T8, it[8] as T9) }

    override fun <T> select(mapper: TupleMapper<T>): KConfigurableRootQuery<P, T> {
        val plans = mapper.getSelections().map { selectionPlanOf(it) }
        return selectPlans(plans) { values ->
            mapper.createTuple(Array(values.size) { values[it] })
        }
    }

    private fun <R> selectPair(vararg selections: Selection<*>, creator: (Array<Any?>) -> R): KConfigurableRootQuery<P, R> {
        val plans = selections.map { selectionPlanOf(it) }
        return selectPlans(plans) { values -> creator(values.toTypedArray()) }
    }
}

private object DummyJdbcConfigurable :
    org.babyfish.jimmer.sql.ast.SqlConfigurable<DummyJdbcConfigurable> {
    override fun jdbcFetchSize(fetchSize: Int?): DummyJdbcConfigurable = this
    override fun jdbcQueryTimeout(queryTimeout: Int?): DummyJdbcConfigurable = this
}

internal class NativeEntityRootQueryImpl<E : Any>(
    runtime: NativeRuntime,
    scope: NativeQueryScope,
    rootTable: NativeTableCore
) : NativeMutableRootQueryImpl<KNonNullTable<E>>(
    runtime, scope, rootTable, NativeNonNullTable<E>(rootTable)
), KMutableRootQuery.ForEntity<E> {

    @Suppress("UNCHECKED_CAST")
    override fun where(specification: KSpecification<out E>?) {
        if (specification != null) {
            val spec = specification as KSpecification<E>
            val args = org.babyfish.jimmer.sql.kt.ast.query.specification.KSpecificationArgs(
                NativeNonNullTable<E>(rootTable)
            )
            spec.applyTo(args)
            where(*args.predicates.toTypedArray())
        }
    }

    override fun where(specification: org.babyfish.jimmer.Specification<out E>?) {
        if (specification is KSpecification<*>) {
            where(specification as KSpecification<E>)
        }
    }
}
