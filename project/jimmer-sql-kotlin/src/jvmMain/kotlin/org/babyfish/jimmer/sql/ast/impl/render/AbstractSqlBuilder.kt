package org.babyfish.jimmer.sql.ast.impl.render

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.util.ArrayUtils
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.runtime.DbLiteral
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.SqlFormatter
import java.util.HashMap
import java.util.function.Function

@Suppress("UNCHECKED_CAST")
abstract class AbstractSqlBuilder<T : AbstractSqlBuilder<T>> {

    @JvmField
    protected val builder: StringBuilder = StringBuilder()

    private var valueGetterRenderFrame: ValueGetterRenderFrame? = null

    private var saveInputValueRenderFrame: SaveInputValueRenderFrame? = null

    private var mutationExpressionFrame: MutationExpressionFrame? = null

    private var indentRequired: Boolean = false

    protected abstract fun formatter(): SqlFormatter

    protected abstract fun scopeManager(): ScopeManager

    abstract fun sqlClient(): JSqlClientImplementor

    open val astContext: AstContext?
        get() = null

    open val queryRenderContext: QueryRenderContext?
        get() = null

    open fun sql(sql: String): T {
        preAppend()
        builder.append(sql)
        return this as T
    }

    open fun sql(getter: ValueGetter): T {
        val frame = valueGetterRenderFrame
        if (frame != null) {
            renderSingleColumnValueGetter(getter, frame.prefix, frame.suffix)
            return this as T
        }
        getter.metadata().renderTo(this)
        return this as T
    }

    open fun pushValueGetterRender(prefix: String, suffix: String) {
        valueGetterRenderFrame = ValueGetterRenderFrame(
            valueGetterRenderFrame,
            prefix,
            suffix
        )
    }

    open fun popValueGetterRender() {
        valueGetterRenderFrame = valueGetterRenderFrame!!.parent
    }

    open fun renderValueGetter(expression: Expression<*>): Boolean {
        val frame = valueGetterRenderFrame ?: return false
        val getters = ValueGetter.valueGetters(
            sqlClient(),
            expression as Expression<Any?>,
            null
        )
        if (getters.size != 1) {
            throw IllegalStateException(
                "Internal bug: The expression \"" +
                    expression +
                    "\" cannot be rendered as one physical column"
            )
        }
        renderSingleColumnValueGetter(getters[0], frame.prefix, frame.suffix)
        return true
    }

    open fun pushMutationExpressionMap(map: Map<*, *>) {
        mutationExpressionFrame = MutationExpressionFrame(
            map as Map<Any?, Any?>,
            mutationExpressionFrame
        )
    }

    open fun popMutationExpressionMap() {
        mutationExpressionFrame = mutationExpressionFrame!!.parent
    }

    open fun getMutationExpressionReplacement(expression: Any?): Any? {
        var frame = mutationExpressionFrame
        while (frame != null) {
            val replacement = frame.map[expression]
            if (replacement != null) {
                return replacement
            }
            frame = frame.parent
        }
        return astContext?.getMutationExpressionReplacement(expression)
    }

    open fun pushSaveInputValueRender(prefix: String?, suffix: String) {
        saveInputValueRenderFrame = SaveInputValueRenderFrame(
            saveInputValueRenderFrame,
            prefix,
            suffix
        )
    }

    open fun popSaveInputValueRender() {
        saveInputValueRenderFrame = saveInputValueRenderFrame!!.parent
    }

    open fun renderSaveInputValue(prop: ImmutableProp): Boolean {
        val frame = saveInputValueRenderFrame ?: return false
        if (frame.prefix == null) {
            if (this !is BatchSqlBuilder) {
                throw IllegalStateException(
                    "Internal bug: The optimistic lock new-value property \"" +
                        prop +
                        "\" requires batch value rendering"
                )
            }
            (this as BatchSqlBuilder).value(prop)
            return true
        }
        val getters = PropertyGetter.propertyGetters(sqlClient(), prop)
        if (getters.size != 1) {
            throw IllegalStateException(
                "Internal bug: The optimistic lock new-value property \"" +
                    prop +
                    "\" cannot be rendered as one physical column"
            )
        }
        renderSingleColumnValueGetter(getters[0], frame.prefix, frame.suffix)
        return true
    }

    private fun renderSingleColumnValueGetter(getter: ValueGetter, prefix: String, suffix: String) {
        val columnName = getter.metadata().columnName
        if (columnName == null) {
            throw IllegalStateException(
                "Internal bug: The value getter \"" +
                    getter +
                    "\" cannot be rendered as one physical column"
            )
        }
        sql(prefix).sql(columnName).sql(suffix)
    }

    fun ast(ast: Ast, currentPrecedence: Int): T {
        if (ast is ExpressionImplementor<*> && ast.precedence() <= currentPrecedence) {
            ast.renderTo(this)
        } else {
            sql("(").space('\n')
            ast.renderTo(this)
            space('\n').sql(")")
        }
        return this as T
    }

    open fun logicalDeleteAssignment(
        logicalDeletedInfo: LogicalDeletedInfo,
        generatedValueRef: Ref<*>?,
        alias: String?
    ): T {
        var assignedName = logicalDeletedInfo.columnName
        if (assignedName == null) {
            assignedName = logicalDeletedInfo
                .prop
                .getStorage<SingleColumn>(sqlClient().metadataStrategy)!!
                .name
        }
        if (alias != null) {
            assignedName = alias + '.' + assignedName
        }
        sql(assignedName).sql(" = ")
        val generatedValue: Any? = if (generatedValueRef != null) {
            generatedValueRef.value
        } else {
            val generator = sqlClient().generatorContext.getLogicalDeletedValueGenerator(logicalDeletedInfo)
            generator?.generate()
        }
        if (generatedValue == null) {
            sql("null")
        } else {
            val value = Variables.process(generatedValue, logicalDeletedInfo.type, sqlClient())
            rawVariable(value)
        }
        return this as T
    }

    open fun logicalDeleteFilter(logicalDeletedInfo: LogicalDeletedInfo, alias: String?): T {
        var assignedName = logicalDeletedInfo.columnName
        if (assignedName == null) {
            assignedName = logicalDeletedInfo
                .prop
                .getStorage<SingleColumn>(sqlClient().metadataStrategy)!!
                .name
        }
        if (alias != null) {
            assignedName = alias + '.' + assignedName
        }
        when (val action = logicalDeletedInfo.action) {
            is LogicalDeletedInfo.Action.Eq -> {
                sql(assignedName).sql(" = ")
                val value = Variables.process(action.value, logicalDeletedInfo.prop, sqlClient())
                rawVariable(value)
            }
            is LogicalDeletedInfo.Action.Ne -> {
                sql(assignedName).sql(" <> ")
                val value = Variables.process(action.value, logicalDeletedInfo.prop, sqlClient())
                rawVariable(value)
            }
            is LogicalDeletedInfo.Action.IsNull -> {
                sql(assignedName).sql(" is null")
            }
            is LogicalDeletedInfo.Action.IsNotNull -> {
                sql(assignedName).sql(" is not null")
            }
            else -> {}
        }
        return this as T
    }

    open fun logicalDeleteConflictPredicate(logicalDeletedInfo: LogicalDeletedInfo, alias: String?): T {
        var assignedName = logicalDeletedInfo.columnName
        if (assignedName == null) {
            assignedName = logicalDeletedInfo
                .prop
                .getStorage<SingleColumn>(sqlClient().metadataStrategy)!!
                .name
        }
        if (alias != null) {
            assignedName = alias + '.' + assignedName
        }
        val action = logicalDeletedInfo.action
        if (action is LogicalDeletedInfo.Action.IsNull) {
            sql(assignedName).sql(" is null")
        } else if (action is LogicalDeletedInfo.Action.IsNotNull) {
            sql(assignedName).sql(" is not null")
        } else {
            val value = logicalDeletedInfo.allocateInitializedValue()
            if (value == null) {
                sql(assignedName).sql(" is null")
            } else {
                val processed = Variables.process(value, logicalDeletedInfo.prop, sqlClient())
                sql(assignedName).sql(" = ")
                renderLiteral(processed)
            }
        }
        return this as T
    }

    private fun renderLiteral(value: Any?) {
        when (value) {
            is DbLiteral.DbNull -> sql("null")
            is DbLiteral -> {
                val builder = StringBuilder()
                value.renderValue(builder)
                sql(builder.toString())
            }
            is Number -> sql(value.toString())
            is Boolean -> sql(if (value) "true" else "false")
            else -> sql("'").sql((value as Any).toString().replace("'", "''")).sql("'")
        }
    }

    abstract fun rawVariable(value: Any?): T

    open fun enter(separator: String?): T {
        enterImpl(ScopeType.BLANK, separator)
        return this as T
    }

    open fun enter(type: ScopeType): T {
        enterImpl(type, null)
        return this as T
    }

    private fun enterImpl(type: ScopeType, separator: String?) {
        val manager = scopeManager()
        val parentScope = manager.current
        val ignored = type == ScopeType.NULL || (
            type == ScopeType.TUPLE &&
                parentScope != null &&
                parentScope.type == ScopeType.TUPLE
            )
        if (!ignored) {
            if (type == ScopeType.SMART_OR) {
                if (parentScope == null) {
                    part(ScopeType.SUB_QUERY.prefix)
                } else if (parentScope.isAndLike()) {
                    part(ScopeType.SUB_QUERY.prefix)
                }
            } else {
                part(type.prefix)
            }
        }
        manager.current = Scope(parentScope, type, ignored, separator)
    }

    open fun separator(): T {
        val scope = scopeManager().current
        if (scope != null && scope.dirty) {
            var forceInLine = false
            if (scope.type == ScopeType.LIST) {
                forceInLine = ++scope.listSeparatorCount < formatter().listParamCountInLine
                if (!forceInLine) {
                    scope.listSeparatorCount = 0
                }
            }
            if (scope.type.isSeparatorIndent) {
                part(scope.separator, forceInLine)
            } else {
                scope.depth--
                part(scope.separator, forceInLine)
                scope.depth++
            }
            scope.dirty = false
        }
        return this as T
    }

    open fun leave(): T {
        val manager = scopeManager()
        val scope = manager.current!!
        val parentScope = scope.parent
        manager.current = parentScope
        if (!scope.ignored) {
            if (scope.type == ScopeType.SMART_OR) {
                if (parentScope == null) {
                    part(ScopeType.SUB_QUERY.suffix)
                } else if (parentScope.isAndLike()) {
                    part(ScopeType.SUB_QUERY.suffix)
                }
            } else {
                part(scope.type.suffix)
            }
        }
        return this as T
    }

    open fun resetScope(): T {
        val scope = scopeManager().current
        if (scope != null) {
            scope.dirty = false
        }
        return this as T
    }

    private fun part(part: ScopeType.Part?) {
        part(part, false)
    }

    private fun part(part: ScopeType.Part?, forceInLine: Boolean) {
        if (part == null) {
            return
        }
        space(part.before, forceInLine)
        preAppend()
        builder.append(part.value)
        space(part.after, forceInLine)
    }

    open fun space(ch: Char): T = space(ch, false)

    open fun space(ch: Char, forceInLine: Boolean): T {
        when (ch) {
            '?' -> if (!forceInLine && formatter().isPretty) {
                newLine()
            } else {
                preAppend()
                builder.append(' ')
            }
            ' ' -> {
                preAppend()
                builder.append(' ')
            }
            '\n' -> if (!forceInLine && formatter().isPretty) {
                newLine()
            }
        }
        return this as T
    }

    protected fun preAppend() {
        val scope = scopeManager().current
        if (scope != null) {
            scope.setDirty()
        }
        if (scope == null || !indentRequired) {
            indentRequired = false
            return
        }
        indentRequired = false
        val indent = formatter().indent
        var i = scope.depth
        while (i > 0) {
            builder.append(indent)
            --i
        }
    }

    private fun newLine() {
        builder.append('\n')
        indentRequired = true
    }

    open fun assertSimple(): SqlBuilder {
        if (this is SqlBuilder) {
            return this as SqlBuilder
        }
        throw IllegalArgumentException(
            "The argument cannot be \"" +
                javaClass.name +
                "\", only \"" +
                SqlBuilder::class.java.name +
                "\""
        )
    }

    open fun definition(
        tableAlias: String?,
        definition: ColumnDefinition
    ): T = this.definition(tableAlias, definition, null)

    open fun definition(
        table: RealTable,
        definition: ColumnDefinition
    ): T = this.definition(alias(table), definition, null)

    open fun definition(
        tableAlias: String?,
        definition: ColumnDefinition,
        asBlock: Function<Int, String>?
    ): T {
        if (tableAlias == null || tableAlias.isEmpty()) {
            return this.definition(definition)
        }
        preAppend()
        if (definition is SingleColumn) {
            builder.append(tableAlias).append('.').append(definition.name)
            if (asBlock != null) {
                builder.append(" ").append(asBlock.apply(0))
            }
        } else {
            val size = definition.size()
            for (i in 0 until size) {
                if (i != 0) {
                    builder.append(", ")
                }
                builder.append(tableAlias).append('.').append(definition.name(i))
                if (asBlock != null) {
                    builder.append(" ").append(asBlock.apply(i))
                }
            }
        }
        return this as T
    }

    open fun definition(
        table: RealTable?,
        definition: ColumnDefinition,
        asBlock: Function<Int, String>?
    ): T = this.definition(if (table != null) alias(table) else null, definition, asBlock)

    private fun alias(table: RealTable): String = assertSimple().alias(table)

    open fun definition(definition: ColumnDefinition): T {
        preAppend()
        if (definition is SingleColumn) {
            builder.append(definition.name)
        } else {
            var addComma = false
            for (columnName in definition) {
                if (addComma) {
                    builder.append(", ")
                } else {
                    addComma = true
                }
                builder.append(columnName)
            }
        }
        return this as T
    }

    protected open fun assertBatch(builder: AbstractSqlBuilder<*>?): BatchSqlBuilder {
        if (this is BatchSqlBuilder) {
            return this as BatchSqlBuilder
        }
        throw IllegalArgumentException(
            "The argument cannot be \"" +
                javaClass.name +
                "\", only \"" +
                SqlBuilder::class.java.name +
                "\""
        )
    }

    override fun toString(): String = builder.toString()

    enum class ScopeType(
        prefixSpec: String?,
        separatorSpec: String?,
        suffixSpec: String?,
        val isSeparatorIndent: Boolean
    ) {
        NULL(null, null, null, true),
        BLANK(null, null, null, true),
        SELECT("select?", ",?", null, true),
        SELECT_DISTINCT("select distinct?", ",?", null, true),
        SET("?set?", ",?", null, true),
        WHERE("?where?", "?and?", null, true),
        ORDER_BY("?order by?", ",?", null, true),
        GROUP_BY("?group by?", ",?", null, true),
        HAVING("?having?", "?and?", null, true),
        SUB_QUERY("(\n", null, "\n)", true),
        LIST("(\n", ",?", "\n)", true),
        COMMA(null, ",?", null, true),
        TUPLE("(", ", ", ")", true),
        MULTIPLE_LINE_TUPLE("(\n", ", ", "\n)", true),
        AND(null, "?and?", null, false),
        OR(null, "?or?", null, false),
        SMART_OR(null, "?or?", null, false),
        VALUES("?values\n", ",?", null, true);

        internal val prefix: Part? = partOf(prefixSpec)

        internal val separator: Part? = partOf(separatorSpec)

        internal val suffix: Part? = partOf(suffixSpec)

        class Part(
            val before: Char,
            val value: String,
            val after: Char
        )
    }

    protected open class ScopeManager {

        @JvmField
        var current: Scope? = null

        open fun cloneScope(): Scope? {
            val cur = current ?: return null
            return Scope(cur)
        }
    }

    protected open class Scope(
        @JvmField val parent: Scope?,
        @JvmField val type: ScopeType,
        @JvmField val ignored: Boolean,
        @JvmField val separator: ScopeType.Part?,
        @JvmField var depth: Int,
        @JvmField var dirty: Boolean,
        @JvmField var listSeparatorCount: Int
    ) {

        constructor(
            parent: Scope?,
            type: ScopeType,
            ignored: Boolean,
            separator: String?
        ) : this(
            parent,
            type,
            ignored,
            if (separator != null) partOf(separator) else type.separator,
            if (ignored) (parent?.depth ?: 0) else (parent?.depth?.plus(1) ?: 1),
            false,
            0
        )

        constructor(base: Scope) : this(
            base.parent?.let { Scope(it) },
            base.type,
            base.ignored,
            base.separator,
            base.depth,
            base.dirty,
            base.listSeparatorCount
        )

        fun setDirty() {
            var scope: Scope? = this
            while (scope != null) {
                if (scope.dirty) {
                    break
                }
                scope.dirty = true
                scope = scope.parent
            }
        }

        fun isAndLike(): Boolean {
            var scope: Scope? = this
            while (scope != null) {
                val scopeType = scope.type
                if (scopeType != ScopeType.NULL) {
                    return scopeType == ScopeType.AND ||
                        scopeType == ScopeType.WHERE ||
                        scopeType == ScopeType.HAVING
                }
                scope = scope.parent
            }
            return false
        }
    }

    interface Converter<S, T> {
        fun convert(value: S): T
    }

    private class ValueGetterRenderFrame(
        val parent: ValueGetterRenderFrame?,
        val prefix: String,
        val suffix: String
    )

    private class SaveInputValueRenderFrame(
        val parent: SaveInputValueRenderFrame?,
        val prefix: String?,
        val suffix: String
    )

    private class MutationExpressionFrame(
        val map: Map<Any?, Any?>,
        val parent: MutationExpressionFrame?
    )

    companion object {

        @JvmField
        val ARRAY_CONVERTER_MAP: Map<Class<*>, Converter<*, *>> =
            HashMap<Class<*>, Converter<*, *>>().apply {
                put(Boolean::class.javaPrimitiveType!!, object : Converter<BooleanArray, Array<Boolean>> {
                    override fun convert(value: BooleanArray): Array<Boolean> =
                        ArrayUtils.toObject(value)!!
                })
                put(Char::class.javaPrimitiveType!!, object : Converter<CharArray, Array<Char>> {
                    override fun convert(value: CharArray): Array<Char> =
                        ArrayUtils.toObject(value)!!
                })
                put(Short::class.javaPrimitiveType!!, object : Converter<ShortArray, Array<Short>> {
                    override fun convert(value: ShortArray): Array<Short> =
                        ArrayUtils.toObject(value)!!
                })
                put(Int::class.javaPrimitiveType!!, object : Converter<IntArray, Array<Int>> {
                    override fun convert(value: IntArray): Array<Int> =
                        ArrayUtils.toObject(value)!!
                })
                put(Long::class.javaPrimitiveType!!, object : Converter<LongArray, Array<Long>> {
                    override fun convert(value: LongArray): Array<Long> =
                        ArrayUtils.toObject(value)!!
                })
                put(Float::class.javaPrimitiveType!!, object : Converter<FloatArray, Array<Float>> {
                    override fun convert(value: FloatArray): Array<Float> =
                        ArrayUtils.toObject(value)!!
                })
                put(Double::class.javaPrimitiveType!!, object : Converter<DoubleArray, Array<Double>> {
                    override fun convert(value: DoubleArray): Array<Double> =
                        ArrayUtils.toObject(value)!!
                })
                put(Byte::class.javaPrimitiveType!!, object : Converter<ByteArray, Array<Byte>> {
                    override fun convert(value: ByteArray): Array<Byte> =
                        ArrayUtils.toObject(value)!!
                })
            }
    }
}

private fun partOf(value: String?): AbstractSqlBuilder.ScopeType.Part? {
    if (value == null) {
        return null
    }
    val before = spaceChar(value[0])
    val after = if (value.length > 1) spaceChar(value[value.length - 1]) else '\u0000'
    return AbstractSqlBuilder.ScopeType.Part(
        before,
        value.substring(
            if (before == '\u0000') 0 else 1,
            value.length - (if (after == '\u0000') 0 else 1)
        ),
        after
    )
}

private fun spaceChar(c: Char): Char =
    if (c == ' ' || c == '\n' || c == '?') c else '\u0000'
