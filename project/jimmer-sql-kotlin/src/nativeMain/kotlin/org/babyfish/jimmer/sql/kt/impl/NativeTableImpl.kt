@file:OptIn(
    kotlin.uuid.ExperimentalUuidApi::class,
    kotlin.time.ExperimentalTime::class
)

package org.babyfish.jimmer.sql.kt.impl

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.babyfish.jimmer.kt.toImmutableProp
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.expr.AggregationExpression
import org.babyfish.jimmer.sql.ast.expr.BetweenPredicate
import org.babyfish.jimmer.sql.ast.expr.BinaryExpression
import org.babyfish.jimmer.sql.ast.expr.BinaryOperator
import org.babyfish.jimmer.sql.ast.expr.CaseExpression
import org.babyfish.jimmer.sql.ast.expr.CoalesceExpression
import org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.FunctionExpression
import org.babyfish.jimmer.sql.ast.expr.InPredicate
import org.babyfish.jimmer.sql.ast.expr.LikePredicate
import org.babyfish.jimmer.sql.ast.expr.LogicalPredicate
import org.babyfish.jimmer.sql.ast.expr.NotPredicate
import org.babyfish.jimmer.sql.ast.expr.NullCheckPredicate
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.ast.expr.TupleExpression
import org.babyfish.jimmer.sql.ast.expr.UnaryExpression
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullablePropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNullableKExpression
import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.sql.kt.ast.table.*
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

internal fun upperSnake(name: String): String {
    val result = StringBuilder()
    for (i in name.indices) {
        val ch = name[i]
        if (ch.isUpperCase() && i > 0 && !name[i - 1].isUpperCase()) {
            result.append('_')
        }
        result.append(ch.uppercaseChar())
    }
    return result.toString()
}

internal fun nativeTableName(type: ImmutableType): String {
    val info = type.inheritanceInfo
    if (info != null &&
        info.strategy == org.babyfish.jimmer.sql.InheritanceType.SINGLE_TABLE &&
        info.rootType !== type
    ) {
        return nativeTableName(info.rootType)
    }
    return type.tableName ?: upperSnake(type.kotlinClass.simpleName ?: error("Unnamed immutable type"))
}

internal fun nativeColumnName(prop: ImmutableProp): String =
    prop.columnName ?: if (prop.name == "id") "ID" else upperSnake(prop.name)

internal fun nativeAssociationColumnName(prop: ImmutableProp): String =
    prop.columnName ?: (upperSnake(prop.name) + "_ID")

internal fun nativeDbType(prop: ImmutableProp?): DbType? {
    if (prop?.isSerialized == true) return DbType.STRING
    val name = prop?.elementClass?.simpleName ?: return null
    return when (name) {
        "Boolean" -> DbType.BOOLEAN
        "Byte" -> DbType.BYTE
        "Short" -> DbType.SHORT
        "Int" -> DbType.INT
        "Long" -> DbType.LONG
        "Float" -> DbType.FLOAT
        "Double" -> DbType.DOUBLE
        "String", "Char", "Enum" -> DbType.STRING
        "ByteArray" -> DbType.BYTES
        "UUID", "Uuid" -> DbType.UUID
        "Decimal" -> DbType.DECIMAL
        "PlatformDate", "Instant", "LocalDateTime" -> DbType.TIMESTAMP
        "LocalDate" -> DbType.DATE
        "LocalTime" -> DbType.TIME
        else -> null
    }
}

internal fun readNativeValue(rs: DbResultSet, index: Int, prop: ImmutableProp?): Any? {
    val raw = rs.get(index)
    if (raw == null) return null
    if (prop?.isSerialized == true) {
        return if (raw is String) decodeNativeSerialized(raw, prop.elementClass) else raw
    }
    if (raw is String) {
        val enums = prop?.enumValues
        if (enums != null) {
            val names = prop?.enumSqlNames
            val index = if (names != null) names.indexOf(raw) else -1
            if (index >= 0 && index < enums.size) return enums[index]
            return enums.firstOrNull { it.name == raw }
                ?: throw IllegalArgumentException("Unknown enum value '$raw' for property \"${prop.name}\"")
        }
    }
    return convertNativeValue(raw, prop?.elementClass)
}

internal fun convertNativeValue(raw: Any?, element: KClass<*>?): Any? {
    if (raw == null || element == null) return raw
    if (!element.isInstance(raw)) {
        when (element.simpleName) {
            "Long", "Int", "Short", "Byte", "Float", "Double" -> {
                val text = raw.toString()
                val number = raw as? Number
                val numeric = number ?: text.toDoubleOrNull()
                return when (element.simpleName) {
                    "Long" -> numeric?.toLong() ?: text.toLong()
                    "Int" -> numeric?.toInt() ?: text.toInt()
                    "Short" -> numeric?.toLong()?.toShort() ?: text.toShort()
                    "Byte" -> numeric?.toLong()?.toByte() ?: text.toByte()
                    "Float" -> numeric?.toDouble()?.toFloat() ?: text.toFloat()
                    else -> numeric?.toDouble() ?: text.toDouble()
                }
            }
            "Boolean" -> return when (raw) {
                is Boolean -> raw
                is Number -> raw.toInt() != 0
                else -> {
                    val text = raw.toString().lowercase()
                    text == "true" || text == "t" ||
                        (text.toDoubleOrNull()?.let { it != 0.0 } ?: false)
                }
            }
            "Char" -> return raw.toString().firstOrNull()
            "String" -> return raw.toString()
            "UUID", "Uuid" -> return when (raw) {
                is Uuid -> raw
                is ByteArray -> if (raw.size == 16) {
                    Uuid.fromByteArray(raw)
                } else {
                    Uuid.parse(raw.decodeToString().trim())
                }
                else -> Uuid.parse(raw.toString().trim())
            }
            "PlatformDate" -> return when (raw) {
                is PlatformDate -> raw
                is Instant -> PlatformDate(raw.toEpochMilliseconds())
                is LocalDateTime -> PlatformDate(raw.toInstant(TimeZone.UTC).toEpochMilliseconds())
                is LocalDate -> PlatformDate(
                    raw.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
                )
                is Number -> PlatformDate(raw.toLong())
                else -> PlatformDate(parseNativeInstant(raw.toString()).toEpochMilliseconds())
            }
            "Instant" -> return when (raw) {
                is Instant -> raw
                is PlatformDate -> Instant.fromEpochMilliseconds(raw.getTime())
                is LocalDateTime -> raw.toInstant(TimeZone.UTC)
                is LocalDate -> raw.atStartOfDayIn(TimeZone.UTC)
                is Number -> Instant.fromEpochMilliseconds(raw.toLong())
                else -> parseNativeInstant(raw.toString())
            }
            "LocalDateTime" -> return when (raw) {
                is LocalDateTime -> raw
                is Instant -> raw.toLocalDateTime(TimeZone.UTC)
                is PlatformDate -> Instant.fromEpochMilliseconds(raw.getTime()).toLocalDateTime(TimeZone.UTC)
                else -> parseNativeLocalDateTime(raw.toString())
            }
            "LocalDate" -> return when (raw) {
                is LocalDate -> raw
                is LocalDateTime -> raw.date
                is Instant -> raw.toLocalDateTime(TimeZone.UTC).date
                is PlatformDate -> Instant.fromEpochMilliseconds(raw.getTime()).toLocalDateTime(TimeZone.UTC).date
                else -> LocalDate.parse(raw.toString().trim().substringBefore(' '))
            }
            "LocalTime" -> return when (raw) {
                is LocalTime -> raw
                is LocalDateTime -> raw.time
                else -> LocalTime.parse(raw.toString().trim())
            }
            else -> return raw
        }
    }
    return when (element.simpleName) {
        "String" -> raw.toString()
        "Char" -> if (raw is Char) raw else raw.toString().firstOrNull()
        "UUID", "Uuid" -> raw as Uuid
        else -> raw
    }
}

private fun parseNativeInstant(text: String): Instant {
    val normalized = text.trim().replace(' ', 'T')
    return Instant.parse(normalized)
}

private fun parseNativeLocalDateTime(text: String): LocalDateTime {
    val normalized = text.trim().replace(' ', 'T')
    return LocalDateTime.parse(normalized)
}

internal fun nativeLogicalDeletedInitial(prop: ImmutableProp): Any? = when (prop.elementClass.simpleName) {
    "Long" -> 0L
    "Int" -> 0
    "Boolean" -> false
    "Short" -> 0.toShort()
    else -> prop.enumValues?.firstOrNull()
}

internal fun nativeLogicalDeletedValue(prop: ImmutableProp): Any? = when (prop.elementClass.simpleName) {
    "Long" -> Clock.System.now().toEpochMilliseconds()
    "Int" -> Clock.System.now().toEpochMilliseconds().toInt()
    "Boolean" -> true
    else -> prop.enumValues?.lastOrNull()?.let { enumValue ->
        prop.enumSqlNames?.getOrNull(enumValue.ordinal) ?: enumValue.name
    }
}

internal fun nativeIdViewBaseProp(prop: ImmutableProp): ImmutableProp? {
    val category = prop.category
    val baseName: String
    val expectedCategory: ImmutablePropCategory
    when {
        category == ImmutablePropCategory.SCALAR &&
            prop.name.endsWith("Id") &&
            prop.name.length > 2 -> {
            baseName = prop.name.removeSuffix("Id")
            expectedCategory = ImmutablePropCategory.REFERENCE
        }
        category == ImmutablePropCategory.SCALAR_LIST &&
            prop.name.endsWith("Ids") &&
            prop.name.length > 3 -> {
            baseName = prop.name.removeSuffix("Ids") + "s"
            expectedCategory = ImmutablePropCategory.REFERENCE_LIST
        }
        else -> return null
    }
    return prop.declaringType.props.values.firstOrNull {
        it !== prop &&
            it.name == baseName &&
            it.category == expectedCategory
    }
}

internal fun isNativeIdViewProp(prop: ImmutableProp): Boolean = nativeIdViewBaseProp(prop) != null

internal fun nativeIdViewPropOf(baseProp: ImmutableProp): ImmutableProp? {
    val name: String
    val expectedCategory: ImmutablePropCategory
    when (baseProp.category) {
        ImmutablePropCategory.REFERENCE -> {
            name = baseProp.name + "Id"
            expectedCategory = ImmutablePropCategory.SCALAR
        }
        ImmutablePropCategory.REFERENCE_LIST -> {
            name = baseProp.name.removeSuffix("s") + "Ids"
            expectedCategory = ImmutablePropCategory.SCALAR_LIST
        }
        else -> return null
    }
    return baseProp.declaringType.props.values.firstOrNull {
        it !== baseProp &&
            it.name == name &&
            it.category == expectedCategory &&
            nativeIdViewBaseProp(it) === baseProp
    }
}

internal fun nativeLogicalDeletedPredicate(table: NativeTableCore, prop: ImmutableProp): PredicateNode =
    nativeLogicalDeletedPredicateFor(table, prop, org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior.DEFAULT)!!

internal class NativeColumnNode<T : Any>(
    val table: NativeTableCore,
    val prop: ImmutableProp?,
    val column: String,
    val formula: String? = null
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        val resolved = table.resolveTable()
        if (formula != null) {
            val alias = resolved.alias.ifEmpty { table.alias }
            val sql = try {
                org.babyfish.jimmer.sql.meta.FormulaTemplate.of(formula).toSql(alias)
            } catch (_: Throwable) {
                formula.replace("%alias", alias)
            }
            context.append(sql)
            return
        }
        if (resolved !== table) {
            if (resolved.alias.isNotEmpty()) {
                context.append(resolved.alias).append('.')
            }
            context.append(column)
            return
        }
        if (resolved.referenceSource != null && !resolved.referenceJoinRegistered) {
            if (prop === resolved.immutableType.idProp) {
                val pendingIdSource = resolved.pendingIdSource
                val pendingIdColumn = resolved.pendingIdColumn
                if (pendingIdSource != null && pendingIdColumn != null) {
                    context.append(pendingIdSource.alias).append('.').append(pendingIdColumn)
                    return
                }
                val sourceProp = resolved.referenceProp
                if (sourceProp != null) {
                    context.append(resolved.referenceSource.alias)
                        .append('.')
                        .append(nativeAssociationColumnName(sourceProp))
                    return
                }
            }
            resolved.materializeReferenceJoin()
        }
        if (resolved.alias.isNotEmpty()) {
            context.append(resolved.alias).append('.')
        }
        context.append(column)
    }
}

internal fun materializeExpressionJoins(
    node: ExpressionNode<*>?,
    allowReferenceJoinMerge: Boolean = true
) {
    when (node) {
        null -> {}
        is NativeColumnNode<*> -> {
            val table = node.table.resolveTable()
            val referenceId = node.prop === table.immutableType.idProp &&
                (table.referenceProp != null || table.pendingIdSource != null)
            if (table.referenceSource != null &&
                !table.referenceJoinRegistered &&
                !table.deferMaterialization &&
                !referenceId
            ) {
                table.materializeReferenceJoin(allowReferenceJoinMerge)
            }
        }
        is ComparisonPredicate -> {
            materializeExpressionJoins(node.left, allowReferenceJoinMerge)
            materializeExpressionJoins(node.right, allowReferenceJoinMerge)
        }
        is BinaryExpression<*> -> {
            materializeExpressionJoins(node.left, allowReferenceJoinMerge)
            materializeExpressionJoins(node.right, allowReferenceJoinMerge)
        }
        is UnaryExpression<*> -> materializeExpressionJoins(node.expression, allowReferenceJoinMerge)
        is NullCheckPredicate -> materializeExpressionJoins(node.expression, allowReferenceJoinMerge)
        is LogicalPredicate -> {
            val childMerge = if (node.operator.equals("or", ignoreCase = true)) false else allowReferenceJoinMerge
            materializeExpressionJoins(node.left, childMerge)
            materializeExpressionJoins(node.right, childMerge)
        }
        is BetweenPredicate -> {
            materializeExpressionJoins(node.expression, allowReferenceJoinMerge)
            materializeExpressionJoins(node.min, allowReferenceJoinMerge)
            materializeExpressionJoins(node.max, allowReferenceJoinMerge)
        }
        is NotPredicate -> materializeExpressionJoins(node.expression, allowReferenceJoinMerge)
        is InPredicate<*> -> {
            materializeExpressionJoins(node.expression, allowReferenceJoinMerge)
            node.values.forEach { materializeExpressionJoins(it, allowReferenceJoinMerge) }
        }
        is LikePredicate -> {
            materializeExpressionJoins(node.expression, allowReferenceJoinMerge)
            materializeExpressionJoins(node.pattern, allowReferenceJoinMerge)
        }
        is FunctionExpression<*> -> node.arguments.forEach { materializeExpressionJoins(it, allowReferenceJoinMerge) }
        is CoalesceExpression<*> -> node.expressions.forEach { materializeExpressionJoins(it, allowReferenceJoinMerge) }
        is CaseExpression<*> -> {
            materializeExpressionJoins(node.operand, allowReferenceJoinMerge)
            node.whens.forEach {
                materializeExpressionJoins(it.condition, allowReferenceJoinMerge)
                materializeExpressionJoins(it.result, allowReferenceJoinMerge)
            }
            materializeExpressionJoins(node.elseExpression, allowReferenceJoinMerge)
        }
        is AggregationExpression<*> -> materializeExpressionJoins(node.expression, allowReferenceJoinMerge)
        is TupleExpression -> node.expressions.forEach { materializeExpressionJoins(it, allowReferenceJoinMerge) }
        is org.babyfish.jimmer.sql.kt.impl.ParenthesizedExpressionNode<*> ->
            materializeExpressionJoins(node.inner, allowReferenceJoinMerge)
        is org.babyfish.jimmer.sql.kt.impl.WrappedExpressionPredicate ->
            materializeExpressionJoins(node.expression, allowReferenceJoinMerge)
        is org.babyfish.jimmer.sql.kt.ast.expression.impl.NativePartsExpression<*> ->
            node.materializeJoins()
    }
}

internal class NativeNonNullPropExpression<T : Any>(
    val table: NativeTableCore,
    val prop: ImmutableProp,
    val column: String,
    node: ExpressionNode<T> = NativeColumnNode(table, prop, column)
) : NativeNonNullKExpression<T>(node), KNonNullPropExpression<T>

internal class NativeNullablePropExpression<T : Any>(
    val table: NativeTableCore,
    val prop: ImmutableProp,
    val column: String,
    node: ExpressionNode<T> = NativeColumnNode(table, prop, column)
) : NativeNullableKExpression<T>(node), KNullablePropExpression<T>

internal class NativeTableCore(
    var scope: NativeQueryScope?,
    val immutableType: ImmutableType,
    var alias: String,
    val nullable: Boolean,
    val root: Boolean = false,
    internal val referenceSource: NativeTableCore? = null,
    internal val referenceProp: ImmutableProp? = null,
    internal val referenceOuter: Boolean = false,
    internal val pendingIdSource: NativeTableCore? = null,
    internal val pendingIdColumn: String? = null,
    val physicalType: ImmutableType = immutableType
) {
    internal var columnAliasOverrides: Map<String, String>? = null
    internal var referenceJoinRegistered: Boolean = false
    internal var referenceJoinCondition: PredicateNode? = null
    internal var redirectTarget: NativeTableCore? = null
    internal var deferMaterialization: Boolean = false
    private var derivedJoin: NativeTableCore? = null
    private var derivedJoinOwner: ImmutableType? = null

    fun resolveTable(): NativeTableCore {
        var current = this
        while (true) {
            val next = current.redirectTarget ?: return current
            current = next
        }
    }

    fun materializeReferenceJoin(allowMerge: Boolean = true) {
        val source = referenceSource ?: return
        if (source.referenceSource != null && !source.referenceJoinRegistered) {
            source.materializeReferenceJoin(allowMerge)
        }
        resolveTable().let { resolved ->
            if (resolved !== this) {
                resolved.materializeReferenceJoin(allowMerge)
                return
            }
        }
        if (referenceJoinRegistered) return
        val currentScope = scope
        val prop = referenceProp
        if (currentScope != null && pendingIdSource != null) {
            if (alias.isEmpty()) alias = currentScope.nextAlias()
            referenceJoinRegistered = true
            currentScope.addJoin(source, this, referenceOuter, referenceJoinCondition, null)
            return
        }
        if (currentScope != null && prop != null) {
            val key = "${source.alias}|${prop.declaringType.kotlinClass.qualifiedName}.${prop.name}"
            val canonical = if (allowMerge) currentScope.cachedReferenceJoin(key) else null
            if (canonical != null && canonical !== this) {
                if (!referenceOuter && canonical.referenceOuter) {
                    currentScope.upgradeToInnerJoin(canonical)
                }
                redirectTarget = canonical
                return
            }
            if (alias.isEmpty()) {
                alias = currentScope.nextAlias()
            }
            referenceJoinRegistered = true
            if (allowMerge) {
                currentScope.cacheReferenceJoin(key, this)
            }
            currentScope.addJoin(source, this, referenceOuter, referenceJoinCondition, prop)
            return
        }
        if (currentScope != null) {
            referenceJoinRegistered = true
            val signature = weakJoinSignature(referenceJoinCondition, referenceOuter)
            val canonical = currentScope.cachedReferenceJoin(signature)
            if (canonical != null && canonical !== this) {
                redirectTarget = canonical
                return
            }
            if (alias.isEmpty()) {
                alias = currentScope.nextAlias()
            }
            currentScope.cacheReferenceJoin(signature, this)
            currentScope.addJoin(source, this, referenceOuter, referenceJoinCondition, null)
            return
        }
        referenceJoinRegistered = true
        if (alias.isEmpty()) {
            alias = "${source.alias}_1"
        }
        currentScope?.addJoin(source, this, referenceOuter, referenceJoinCondition, referenceProp)
    }

    fun resolveProp(name: String): ImmutableProp = immutableType.getProp(name)

    fun propColumn(prop: ImmutableProp): String =
        columnAliasOverrides?.get(prop.name)
            ?: when (prop.category) {
                ImmutablePropCategory.REFERENCE -> nativeAssociationColumnName(prop)
                else -> nativeColumnName(prop)
            }

    fun associatedIdColumn(prop: ImmutableProp): String =
        columnAliasOverrides?.get(prop.name)
            ?: when (prop.category) {
                ImmutablePropCategory.REFERENCE -> nativeAssociationColumnName(prop)
                else -> nativeColumnName(prop)
            }

    fun columnNode(prop: ImmutableProp): NativeColumnNode<Any> {
        val tableForColumn = inheritanceColumnTable(prop)
        val override = tableForColumn.columnAliasOverrides?.get(prop.name)
        val column = override ?: if (prop.category == ImmutablePropCategory.REFERENCE) {
            nativeAssociationColumnName(prop)
        } else {
            nativeColumnName(prop)
        }
        return NativeColumnNode(tableForColumn, prop, column)
    }

    private fun inheritanceColumnTable(prop: ImmutableProp): NativeTableCore {
        val info = immutableType.inheritanceInfo ?: return this
        if (info.strategy != org.babyfish.jimmer.sql.InheritanceType.JOINED) return this
        if (immutableType === info.rootType) return this
        if (!root && physicalType === immutableType && immutableType !== info.rootType) {
            return if (prop.declaringType === immutableType ||
                info.rootType.props.containsKey(prop.name)
            ) this else ensureDerivedJoin(prop.declaringType, info)
        }
        if (info.rootType.props.containsKey(prop.name)) return this
        val owner = prop.declaringType
        if (owner === info.rootType) return this
        return ensureDerivedJoin(owner, info)
    }

    private fun ensureDerivedJoin(
        owner: ImmutableType,
        info: org.babyfish.jimmer.meta.InheritanceInfo
    ): NativeTableCore {
        if (derivedJoinOwner === owner) {
            derivedJoin?.let { return it }
        }
        val currentScope = scope ?: return this
        val joinedAlias = "${alias}_sub"
        val joined = NativeTableCore(
            currentScope,
            owner,
            joinedAlias,
            false,
            physicalType = owner
        )
        val rootId = info.rootType.idProp
        val ownerId = owner.idProp
        val condition = ComparisonPredicate(
            NativeColumnNode<Any>(this, rootId, nativeColumnName(rootId)),
            BinaryOperator.EQ,
            NativeColumnNode<Any>(joined, ownerId, nativeColumnName(ownerId))
        )
        currentScope.addJoin(this, joined, false, condition, null)
        derivedJoin = joined
        derivedJoinOwner = owner
        return joined
    }

    fun propExpression(prop: ImmutableProp, forceNullable: Boolean = false): KPropExpression<Any> {
        if (prop.isFormula && prop.formulaSql != null) {
            val isNullable = forceNullable || nullable || prop.isNullable
            val node = NativeColumnNode<Any>(this, prop, "", prop.formulaSql)
            return if (isNullable) {
                NativeNullablePropExpression(this, prop, "", node)
            } else {
                NativeNonNullPropExpression(this, prop, "", node)
            }
        }
        if (prop.isNativeEmbedded()) {
            val path = listOf(prop)
            val isNullable = forceNullable || nullable || prop.isNullable
            return if (isNullable) {
                NativeNullableEmbeddedPropExpression<Any>(this, path, true)
            } else {
                NativeNonNullEmbeddedPropExpression<Any>(this, path, false)
            }
        }
        val node = columnNode(prop)
        val isNullable = forceNullable || nullable || prop.isNullable
        return if (isNullable) {
            NativeNullablePropExpression(this, prop, node.column, node)
        } else {
            NativeNonNullPropExpression(this, prop, node.column, node)
        }
    }

    fun idExpression(forceNullable: Boolean = false): KPropExpression<Any> =
        propExpression(immutableType.idProp, forceNullable)

    fun associatedIdExpression(prop: ImmutableProp): KPropExpression<Any> {
        val column = associatedIdColumn(prop)
        val valueProp = if (prop.category == ImmutablePropCategory.REFERENCE) {
            prop.targetType.idProp
        } else {
            prop
        }
        return if (nullable || prop.isNullable) {
            NativeNullablePropExpression<Any>(this, valueProp, column)
        } else {
            NativeNonNullPropExpression<Any>(this, valueProp, column)
        }
    }

    fun join(prop: ImmutableProp, outer: Boolean, inverse: Boolean = false): NativeTableCore {
        val source = this
        val cacheKey = "${alias}|${prop.declaringType.kotlinClass.qualifiedName}.${prop.name}|$outer|$inverse"
        scope?.getCachedJoin(cacheKey)?.let { return it }
        if (!inverse &&
            prop.category == ImmutablePropCategory.REFERENCE_LIST &&
            (prop.middleTableName != null || prop.mappedBy?.middleTableName != null)
        ) {
            val metadata = NativeAssociationMetadata.of(prop)
            val currentScope = scope
            val middleAlias = currentScope?.nextAlias() ?: "${alias}_1"
            val targetAlias = currentScope?.nextAlias() ?: "${alias}_2"
            val middle = NativeTableCore(
                currentScope,
                NativeAssociationType(metadata),
                middleAlias,
                nullable || outer
            )
            val target = NativeTableCore(
                currentScope,
                prop.targetType,
                "",
                nullable || outer,
                referenceSource = middle,
                referenceProp = null,
                referenceOuter = outer,
                pendingIdSource = middle,
                pendingIdColumn = metadata.targetColumn
            )
            target.referenceJoinCondition = ComparisonPredicate(
                NativeColumnNode<Any>(middle, null, metadata.targetColumn),
                BinaryOperator.EQ,
                NativeColumnNode<Any>(target, prop.targetType.idProp, nativeColumnName(prop.targetType.idProp))
            )
            if (currentScope != null) {
                currentScope.addJoin(
                    this,
                    middle,
                    outer,
                    ComparisonPredicate(
                        NativeColumnNode<Any>(source, immutableType.idProp, nativeColumnName(immutableType.idProp)),
                        BinaryOperator.EQ,
                        NativeColumnNode<Any>(middle, null, metadata.sourceColumn)
                    ),
                    prop
                )
                currentScope.cacheJoin(cacheKey, target)
            }
            return target
        }
        val targetType: ImmutableType
        val targetProp: ImmutableProp?
        val condition: (NativeTableCore) -> PredicateNode
        if (inverse) {
            targetType = prop.declaringType
            targetProp = prop
            condition = { target ->
                ComparisonPredicate(
                    NativeColumnNode<Any>(target, targetProp, nativeAssociationColumnName(targetProp)),
                    BinaryOperator.EQ,
                    NativeColumnNode<Any>(source, source.immutableType.idProp, nativeColumnName(source.immutableType.idProp))
                )
            }
        } else {
            targetType = prop.targetType
            targetProp = findBackProp(targetType, source.immutableType, prop)
            condition = { target ->
                if (prop.category == ImmutablePropCategory.REFERENCE_LIST) {
                    val back = targetProp ?: throw IllegalArgumentException(
                        "Cannot join reference list \"$prop\" because no inverse property is available"
                    )
                    ComparisonPredicate(
                        NativeColumnNode<Any>(source, source.immutableType.idProp, nativeColumnName(source.immutableType.idProp)),
                        BinaryOperator.EQ,
                        NativeColumnNode<Any>(target, back, nativeAssociationColumnName(back))
                    )
                } else {
                    ComparisonPredicate(
                        NativeColumnNode<Any>(source, prop, nativeAssociationColumnName(prop)),
                        BinaryOperator.EQ,
                        NativeColumnNode<Any>(target, targetType.idProp, nativeColumnName(targetType.idProp))
                    )
                }
            }
        }
        val currentScope = scope
        if (!inverse && prop.category == ImmutablePropCategory.REFERENCE) {
            val target = NativeTableCore(
                currentScope,
                targetType,
                "",
                nullable || outer,
                referenceSource = this,
                referenceProp = prop,
                referenceOuter = outer
            )
            target.referenceJoinCondition = condition(target)
            if (currentScope != null) {
                currentScope.cacheJoin(cacheKey, target)
            }
            return target
        }
        val newAlias = currentScope?.nextAlias() ?: "${alias}_1"
        val target = NativeTableCore(currentScope, targetType, newAlias, nullable || outer)
        if (currentScope != null) {
            currentScope.addJoin(this, target, outer, condition(target), prop)
            currentScope.cacheJoin(cacheKey, target)
        }
        return target
    }

    fun joinByProp(prop: ImmutableProp, outer: Boolean): NativeTableCore = join(prop, outer, false)

    fun joinInverse(prop: ImmutableProp, outer: Boolean): NativeTableCore = join(prop, outer, true)

    private fun findBackProp(
        targetType: ImmutableType,
        sourceType: ImmutableType,
        sourceProp: ImmutableProp
    ): ImmutableProp? {
        val mappedBy = sourceProp.mappedBy
        if (mappedBy != null) return mappedBy
        if (sourceProp.category == ImmutablePropCategory.REFERENCE) return null
        return targetType.props.values.firstOrNull {
            (it.category == ImmutablePropCategory.REFERENCE || it.category == ImmutablePropCategory.REFERENCE_LIST) &&
                it.targetType === sourceType && it !== sourceProp
        }
    }
}

internal class WrappedExpressionPredicate(
    val expression: ExpressionNode<*>
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        expression.render(context)
    }
}

internal fun ExpressionNode<*>.asPredicateNode(): PredicateNode =
    this as? PredicateNode ?: WrappedExpressionPredicate(this)

internal fun NativeTableCore.joinByWeak(
    targetType: KClass<*>,
    outer: Boolean,
    conditionBuilder: (NativeTableCore) -> PredicateNode?
): NativeTableCore {
    val currentScope = scope
    val target = NativeTableCore(
        currentScope,
        ImmutableType.get(targetType),
        currentScope?.nextAlias() ?: "${alias}_1",
        nullable || outer,
        referenceSource = this,
        referenceProp = null,
        referenceOuter = outer
    )
    target.deferMaterialization = true
    try {
        target.referenceJoinCondition = conditionBuilder(target)
    } finally {
        target.deferMaterialization = false
    }
    return target
}

private fun weakJoinSignature(condition: PredicateNode?, outer: Boolean): String {
    val context = SqlRenderContext()
    condition?.render(context)
    val rendered = context.toString()
    val aliasMap = linkedMapOf<String, String>()
    val normalized = Regex("tb_\\d+_").replace(rendered) { match ->
        aliasMap.getOrPut(match.value) { "tb_${aliasMap.size + 1}_" }
    }
    return "weak|$outer|$normalized"
}

internal fun NativeTableCore.joinByType(targetType: KClass<*>, outer: Boolean): NativeTableCore {
    val immutableType = ImmutableType.get(targetType)
    val currentScope = scope
    val alias = currentScope?.nextAlias() ?: "${this.alias}_1"
    val target = NativeTableCore(currentScope, immutableType, alias, nullable || outer)
    if (currentScope != null) {
        currentScope.addJoin(this, target, outer, null)
    }
    return target
}

private class NativeWeakJoinContextImpl<S : Any, T : Any>(
    override val source: KNonNullTableEx<S>,
    override val target: KNonNullTableEx<T>,
    runtime: NativeRuntime
) : KWeakJoinFunContext<S, T>, KWeakJoin.Context<S, T> {
    override val sourceSubQueries: KSubQueries<KNonNullTableEx<S>> =
        NativeSubQueries(runtime, source)
    override val sourceWildSubQueries: KWildSubQueries<KNonNullTableEx<S>> =
        NativeWildSubQueries(runtime, source)
    override val targetSubQueries: KSubQueries<KNonNullTableEx<T>> =
        NativeSubQueries(runtime, target)
    override val targetWildSubQueries: KWildSubQueries<KNonNullTableEx<T>> =
        NativeWildSubQueries(runtime, target)
}

private fun <E : Any, X : Any> NativeTableCore.prepareWeakJoin(
    targetType: KClass<X>,
    outer: Boolean,
    block: (NativeWeakJoinContextImpl<E, X>) -> org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>?
): NativeTableCore {
    val currentScope = scope
        ?: throw IllegalStateException("Weak join requires a query scope")
    val runtime = currentScope.runtime
    return joinByWeak(targetType, outer) { targetCore ->
        val sourceTable = NativeNonNullTable<E>(this)
        val targetTable = NativeNonNullTable<X>(targetCore)
        val ctx = NativeWeakJoinContextImpl(sourceTable, targetTable, runtime)
        block(ctx)?.nativeNode?.asPredicateNode()
    }
}

internal open class NativeNonNullTable<E : Any>(
    val core: NativeTableCore
) : KImplicitSubQueryTable<E> {

    override fun <X : Any> get(prop: String): KPropExpression<X> =
        core.propExpression(core.resolveProp(prop)) as KPropExpression<X>

    override fun <X : Any> get(prop: ImmutableProp): KPropExpression<X> =
        core.propExpression(prop) as KPropExpression<X>

    override fun <X : Any> getId(): KPropExpression<X> =
        core.idExpression(false) as KPropExpression<X>

    override fun <X : Any> getAssociatedId(prop: String): KPropExpression<X> =
        core.associatedIdExpression(core.resolveProp(prop)) as KPropExpression<X>

    override fun <X : Any> getAssociatedId(prop: ImmutableProp): KPropExpression<X> =
        core.associatedIdExpression(prop) as KPropExpression<X>

    override fun <X : Any> join(prop: String): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinByProp(core.resolveProp(prop), false))

    override fun <X : Any> join(prop: ImmutableProp): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinByProp(prop, false))

    override fun <X : Any> joinReference(prop: KProperty1<E, X?>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinByProp(prop.toImmutableProp(), false))

    override fun <X : Any> joinList(prop: KProperty1<E, List<X>>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinByProp(prop.toImmutableProp(), false))

    override fun <X : Any> outerJoin(prop: String): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinByProp(core.resolveProp(prop), true))

    override fun <X : Any> outerJoin(prop: ImmutableProp): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinByProp(prop, true))

    override fun <X : Any> outerJoinReference(prop: KProperty1<E, X?>): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinByProp(prop.toImmutableProp(), true))

    override fun <X : Any> outerJoinList(prop: KProperty1<E, List<X>>): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinByProp(prop.toImmutableProp(), true))

    override fun <X : Any> inverseJoin(backProp: ImmutableProp): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinInverse(backProp, false))

    override fun <X : Any> inverseJoinReference(backProp: KProperty1<X, E?>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinInverse(backProp.toImmutableProp(), false))

    override fun <X : Any> inverseJoinList(backProp: KProperty1<X, List<E>>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinInverse(backProp.toImmutableProp(), false))

    override fun <X : Any> inverseOuterJoin(backProp: ImmutableProp): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinInverse(backProp, true))

    override fun <X : Any> inverseOuterJoinReference(backProp: KProperty1<X, E?>): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinInverse(backProp.toImmutableProp(), true))

    override fun <X : Any> inverseOuterJoinList(backProp: KProperty1<X, List<E>>): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinInverse(backProp.toImmutableProp(), true))

    override fun asTableEx(): KTableEx<E> = this

    override fun fetch(fetcher: Fetcher<E>?): Selection<E> =
        NativeFetchSelection(core, fetcher, null)

    override fun <S : org.babyfish.jimmer.View<E>> fetch(staticType: KClass<S>): Selection<S> =
        NativeFetchSelection(core, null, staticType)

    override fun <X : Any> exists(
        prop: String,
        block: org.babyfish.jimmer.sql.kt.ast.table.KImplicitSubQueryTable<X>.() -> org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>?
    ): org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>? =
        nativeExists(core, core.resolveProp(prop), block)

    override fun <X : Any> exists(
        prop: ImmutableProp,
        block: org.babyfish.jimmer.sql.kt.ast.table.KImplicitSubQueryTable<X>.() -> org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>?
    ): org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>? =
        nativeExists(core, prop, block)

    override fun <X : Any> weakJoin(targetType: KClass<X>, weakJoinFun: KWeakJoinFun<E, X>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(
            core.prepareWeakJoin(targetType, false) { ctx ->
                with(weakJoinFun) { ctx.on() }
            }
        )

    override fun <X : Any> weakJoin(weakJoinType: KClass<out KWeakJoin<E, X>>): KNonNullTableEx<X> =
        throw UnsupportedOperationException(
            "weakJoin(KClass) on Kotlin/Native requires target type; use weakJoin(targetType: KClass, lambda)"
        )

    override fun <X : Any> weakOuterJoin(targetType: KClass<X>, weakJoinFun: KWeakJoinFun<E, X>): KNullableTableEx<X> =
        NativeNullableTable<X>(
            core.prepareWeakJoin(targetType, true) { ctx ->
                with(weakJoinFun) { ctx.on() }
            }
        )

    override fun <X : Any> weakOuterJoin(weakJoinType: KClass<out KWeakJoin<E, X>>): KNullableTableEx<X> =
        throw UnsupportedOperationException(
            "weakOuterJoin(KClass) on Kotlin/Native requires target type; use weakOuterJoin(targetType: KClass, lambda)"
        )

    override fun <TT : KPropsLike> weakJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinLambda: KPropsWeakJoinFun<KNonNullTable<E>, TT>
    ): TT = throw UnsupportedOperationException("Native weak join base table is not implemented")

    override fun <TT : KPropsLike> weakJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinType: KClass<out KPropsWeakJoin<KNonNullTable<E>, TT>>
    ): TT = throw UnsupportedOperationException("Native weak join base table is not implemented")

    override fun <TNT : KNullableBaseTable, TT : KNonNullBaseTable<TNT>> weakOuterJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinLambda: KPropsWeakJoinFun<KNonNullTable<E>, TT>
    ): TNT = throw UnsupportedOperationException("Native weak join base table is not implemented")

    override fun <TNT : KNullableBaseTable, TT : KPropsLike> weakOuterJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinType: KClass<out KPropsWeakJoin<KNonNullTable<E>, TT>>
    ): TNT = throw UnsupportedOperationException("Native weak join base table is not implemented")
}

internal open class NativeNullableTable<E : Any>(
    val core: NativeTableCore
) : KNullableTableEx<E> {

    override fun <X : Any> get(prop: String): KNullablePropExpression<X> =
        core.propExpression(core.resolveProp(prop), true) as KNullablePropExpression<X>

    override fun <X : Any> get(prop: ImmutableProp): KNullablePropExpression<X> =
        core.propExpression(prop, true) as KNullablePropExpression<X>

    override fun <X : Any> getId(): KNullablePropExpression<X> =
        core.idExpression(true) as KNullablePropExpression<X>

    override fun <X : Any> getAssociatedId(prop: String): KNullablePropExpression<X> =
        core.associatedIdExpression(core.resolveProp(prop)) as KNullablePropExpression<X>

    override fun <X : Any> getAssociatedId(prop: ImmutableProp): KNullablePropExpression<X> =
        core.associatedIdExpression(prop) as KNullablePropExpression<X>

    override fun <X : Any> join(prop: String): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinByProp(core.resolveProp(prop), false))

    override fun <X : Any> join(prop: ImmutableProp): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinByProp(prop, false))

    override fun <X : Any> joinReference(prop: KProperty1<E, X?>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinByProp(prop.toImmutableProp(), false))

    override fun <X : Any> joinList(prop: KProperty1<E, List<X>>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinByProp(prop.toImmutableProp(), false))

    override fun <X : Any> outerJoin(prop: String): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinByProp(core.resolveProp(prop), true))

    override fun <X : Any> outerJoin(prop: ImmutableProp): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinByProp(prop, true))

    override fun <X : Any> outerJoinReference(prop: KProperty1<E, X?>): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinByProp(prop.toImmutableProp(), true))

    override fun <X : Any> outerJoinList(prop: KProperty1<E, List<X>>): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinByProp(prop.toImmutableProp(), true))

    override fun <X : Any> inverseJoin(backProp: ImmutableProp): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinInverse(backProp, false))

    override fun <X : Any> inverseJoinReference(backProp: KProperty1<X, E?>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinInverse(backProp.toImmutableProp(), false))

    override fun <X : Any> inverseJoinList(backProp: KProperty1<X, List<E>>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(core.joinInverse(backProp.toImmutableProp(), false))

    override fun <X : Any> inverseOuterJoin(backProp: ImmutableProp): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinInverse(backProp, true))

    override fun <X : Any> inverseOuterJoinReference(backProp: KProperty1<X, E?>): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinInverse(backProp.toImmutableProp(), true))

    override fun <X : Any> inverseOuterJoinList(backProp: KProperty1<X, List<E>>): KNullableTableEx<X> =
        NativeNullableTable<X>(core.joinInverse(backProp.toImmutableProp(), true))

    override fun asTableEx(): KTableEx<E> = this

    override fun fetch(fetcher: Fetcher<E>?): Selection<E?> =
        NativeFetchSelection(core, fetcher, null)

    override fun <S : org.babyfish.jimmer.View<E>> fetch(staticType: KClass<S>): Selection<S?> =
        NativeFetchSelection(core, null, staticType)

    override fun <X : Any> exists(
        prop: String,
        block: org.babyfish.jimmer.sql.kt.ast.table.KImplicitSubQueryTable<X>.() -> org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>?
    ): org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>? =
        nativeExists(core, core.resolveProp(prop), block)

    override fun <X : Any> exists(
        prop: ImmutableProp,
        block: org.babyfish.jimmer.sql.kt.ast.table.KImplicitSubQueryTable<X>.() -> org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>?
    ): org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>? =
        nativeExists(core, prop, block)

    override fun <X : Any> weakJoin(targetType: KClass<X>, weakJoinFun: KWeakJoinFun<E, X>): KNonNullTableEx<X> =
        NativeNonNullTable<X>(
            core.prepareWeakJoin(targetType, false) { ctx ->
                with(weakJoinFun) { ctx.on() }
            }
        )

    override fun <X : Any> weakJoin(weakJoinType: KClass<out KWeakJoin<E, X>>): KNonNullTableEx<X> =
        throw UnsupportedOperationException(
            "weakJoin(KClass) on Kotlin/Native requires target type; use weakJoin(targetType: KClass, lambda)"
        )

    override fun <X : Any> weakOuterJoin(targetType: KClass<X>, weakJoinFun: KWeakJoinFun<E, X>): KNullableTableEx<X> =
        NativeNullableTable<X>(
            core.prepareWeakJoin(targetType, true) { ctx ->
                with(weakJoinFun) { ctx.on() }
            }
        )

    override fun <X : Any> weakOuterJoin(weakJoinType: KClass<out KWeakJoin<E, X>>): KNullableTableEx<X> =
        throw UnsupportedOperationException(
            "weakOuterJoin(KClass) on Kotlin/Native requires target type; use weakOuterJoin(targetType: KClass, lambda)"
        )

    override fun <TT : KPropsLike> weakJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinLambda: KPropsWeakJoinFun<KNonNullTable<E>, TT>
    ): TT = throw UnsupportedOperationException("Native weak join base table is not implemented")

    override fun <TT : KPropsLike> weakJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinType: KClass<out KPropsWeakJoin<KNonNullTable<E>, TT>>
    ): TT = throw UnsupportedOperationException("Native weak join base table is not implemented")

    override fun <TNT : KNullableBaseTable, TT : KNonNullBaseTable<TNT>> weakOuterJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinLambda: KPropsWeakJoinFun<KNonNullTable<E>, TT>
    ): TNT = throw UnsupportedOperationException("Native weak join base table is not implemented")

    override fun <TNT : KNullableBaseTable, TT : KPropsLike> weakOuterJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinType: KClass<out KPropsWeakJoin<KNonNullTable<E>, TT>>
    ): TNT = throw UnsupportedOperationException("Native weak join base table is not implemented")
}

internal fun <X : Any> nativeExists(
    source: NativeTableCore,
    prop: ImmutableProp,
    block: org.babyfish.jimmer.sql.kt.ast.table.KImplicitSubQueryTable<X>.() -> org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>?
): org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean>? {
    val parentScope = source.scope ?: return null
    val targetType = prop.targetType
    val alias = parentScope.nextAlias()
    val hasMiddle = prop.category == ImmutablePropCategory.REFERENCE_LIST &&
        (prop.middleTableName != null || prop.mappedBy?.middleTableName != null)
    val target: NativeTableCore
    val scope: NativeQueryScope
    val predicates = mutableListOf<org.babyfish.jimmer.sql.ast.expr.PredicateNode>()
    val blockTable: NativeNonNullTable<X>
    if (hasMiddle) {
        val meta = NativeAssociationMetadata.of(prop)
        val assocType = NativeAssociationType(meta)
        val assocRoot = NativeTableCore(null, assocType, alias, false, true)
        val assocScope = NativeQueryScope(parentScope.runtime, assocRoot)
        assocRoot.scope = assocScope
        assocScope.aliasCounter = alias.removePrefix("tb_").removeSuffix("_").toIntOrNull() ?: 1
        target = assocRoot.joinByProp(assocType.props["target"]!!, false)
        scope = assocScope
        blockTable = NativeNonNullTable<X>(target)
        predicates.add(
            ComparisonPredicate(
                NativeColumnNode<Any>(assocRoot, null, meta.sourceColumn),
                BinaryOperator.EQ,
                NativeColumnNode<Any>(source, source.immutableType.idProp, nativeColumnName(source.immutableType.idProp))
            )
        )
        val extra = blockTable.block()
        if (extra != null) {
            val extraNode = extra.nativeNode
            materializeExpressionJoins(extraNode)
            predicates.add(extraNode.asPredicateNode())
        }
        val spec = NativeSubQuerySpec(
            parentScope.runtime, assocRoot, assocScope, predicates, emptyList(), emptyList(),
            emptyList(), false, null, null, null
        )
        val node = NativeSubQueryNode(listOf(ConstantExpression(1)), spec)
        return existsNodeOf(node)
    }
    target = NativeTableCore(null, targetType, alias, false, true)
    scope = NativeQueryScope(parentScope.runtime, target)
    target.scope = scope
    scope.aliasCounter = alias.removePrefix("tb_").removeSuffix("_").toIntOrNull() ?: 1
    blockTable = NativeNonNullTable<X>(target)
    val extra = blockTable.block()
    if (extra != null) {
        val extraNode = extra.nativeNode
        materializeExpressionJoins(extraNode)
        predicates.add(extraNode.asPredicateNode())
    }
    if (prop.category == ImmutablePropCategory.REFERENCE) {
        predicates.add(
            ComparisonPredicate(
                NativeColumnNode<Any>(source, prop, nativeAssociationColumnName(prop)),
                BinaryOperator.EQ,
                NativeColumnNode<Any>(target, targetType.idProp, nativeColumnName(targetType.idProp))
            )
        )
    } else if (prop.category == ImmutablePropCategory.REFERENCE_LIST) {
        val backProp = prop.mappedBy ?: targetType.props.values.firstOrNull {
            it.category == ImmutablePropCategory.REFERENCE && it.targetType === source.immutableType
        }
        if (backProp != null) {
            predicates.add(
                ComparisonPredicate(
                    NativeColumnNode<Any>(source, source.immutableType.idProp, nativeColumnName(source.immutableType.idProp)),
                    BinaryOperator.EQ,
                    NativeColumnNode<Any>(target, backProp, nativeAssociationColumnName(backProp))
                )
            )
        }
    }
    val spec = NativeSubQuerySpec(
        parentScope.runtime, target, scope, predicates, emptyList(), emptyList(),
        emptyList(), false, null, null, null
    )
    return existsNodeOf(NativeSubQueryNode(listOf(ConstantExpression(1)), spec))
}

private fun existsNodeOf(node: NativeSubQueryNode): org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression<Boolean> {
    val existsNode = object : org.babyfish.jimmer.sql.ast.expr.PredicateNode {
        override fun render(context: SqlRenderContext) {
            context.append("exists (")
            node.render(context)
            context.append(")")
        }
    }
    return NativeNonNullKExpression(existsNode)
}
