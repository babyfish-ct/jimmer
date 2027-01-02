package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.impl.util.TypeCache
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.AbstractTypedTable
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import java.lang.reflect.Constructor
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Modifier

object TableProxies {

    private val WRAPPER_CACHE: ClassCache<Constructor<*>?> =
        ClassCache { createWrapperConstructor(it) }

    private val FLUENT_CACHE: TypeCache<Constructor<*>?> =
        TypeCache({ createFluentConstructor(it) })

    private val ROOT_PROXY_CACHE: ClassCache<TableProxy<*>?> =
        ClassCache { createRootProxy(it) }

    private val TABLE_TYPE_CACHE: ClassCache<ImmutableType> =
        ClassCache { createTableType(it) }

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun <T : Table<*>> wrap(table: Table<*>): T {
        val immutableType = table.immutableType
        if (immutableType is AssociationType ||
            immutableType.isKotlinClass ||
            table is AbstractTypedTable<*>
        ) {
            return table as T
        }
        val javaClass = immutableType.javaClass
        val constructor = WRAPPER_CACHE.get(javaClass)
            ?: return table as T
        return invokeConstructor(constructor, table)
    }

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun <T : Table<*>> fluent(type: Class<*>): T =
        ROOT_PROXY_CACHE.get(type) as T

    @JvmStatic
    fun <T : Table<*>> fluent(
        delayedOperation: AbstractTypedTable.DelayedOperation<*>
    ): T {
        val constructor = FLUENT_CACHE.get(delayedOperation.targetType())
        return invokeConstructor(constructor, delayedOperation)
    }

    @JvmStatic
    fun tableType(tableType: Class<out Table<*>>): ImmutableType =
        TABLE_TYPE_CACHE.get(tableType)

    @JvmStatic
    fun instanceOf(table: Table<*>, type: Class<*>): Predicate =
        InstanceOfPredicate(table, ImmutableType.get(type))

    @JvmStatic
    fun exactType(table: Table<*>, type: Class<*>): Predicate =
        ExactTypePredicate(table, ImmutableType.get(type))

    private fun createWrapperConstructor(javaClass: Class<*>): Constructor<*>? =
        createConstructor(
            ImmutableType.get(javaClass),
            arrayOf(TableImplementor::class.java)
        )

    private fun createTableType(tableType: Class<*>): ImmutableType {
        if (!Table::class.java.isAssignableFrom(tableType)) {
            throw ModelException(
                "\"" +
                    tableType +
                    "\" is not derived type of \"" +
                    Table::class.java.name +
                    "\""
            )
        }
        val field = try {
            tableType.getField("$")
        } catch (ex: NoSuchFieldException) {
            throw ModelException(
                "\"" +
                    tableType +
                    "\" is not a generated table type because it does not declare public static field \"$\""
            )
        }
        return try {
            (field.get(null) as Table<*>).immutableType
        } catch (ex: IllegalAccessException) {
            throw AssertionError(
                "Internal bug: Cannot access field \"$\" of \"" +
                    tableType.name +
                    "\""
            )
        }
    }

    private fun createFluentConstructor(type: ImmutableType): Constructor<*>? {
        if (type is AssociationType) {
            throw IllegalStateException("\"$type\" cannot be AssociationType")
        }
        return createConstructor(
            type,
            arrayOf(AbstractTypedTable.DelayedOperation::class.java)
        )
    }

    private fun createRootProxy(javaClass: Class<*>): TableProxy<*>? {
        val tableClass = tableWrapperClass(javaClass) ?: return null
        val field = try {
            tableClass.getField("$")
        } catch (ex: NoSuchFieldException) {
            return null
        }
        if (Modifier.isStatic(field.modifiers)) {
            return try {
                field.get(null) as TableProxy<*>
            } catch (ex: IllegalAccessException) {
                null
            }
        }
        return null
    }

    @JvmStatic
    fun tableWrapperClass(entityType: Class<*>): Class<*>? {
        val wrapperClass = try {
            Class.forName(
                entityType.name + "TableEx",
                true,
                entityType.classLoader
            )
        } catch (ex: ClassNotFoundException) {
            return null
        }
        if (!AbstractTypedTable::class.java.isAssignableFrom(wrapperClass)) {
            throw ModelException(
                "\"" +
                    wrapperClass +
                    "\" is not derived type of \"" +
                    AbstractTypedTable::class.java.name +
                    "\""
            )
        }
        return wrapperClass
    }

    private fun createConstructor(
        type: ImmutableType,
        parameterTypes: Array<Class<*>>
    ): Constructor<*>? {
        val tableClass = tableWrapperClass(type.javaClass) ?: return null
        return try {
            tableClass.getConstructor(*parameterTypes)
        } catch (ex: NoSuchMethodException) {
            throw ModelException(
                "\"" +
                    tableClass +
                    "\" dose not have constructor whose argument types are \"" +
                    TableImplementor::class.java.name +
                    "\" and \"" +
                    String::class.java.name +
                    "\""
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> invokeConstructor(
        constructor: Constructor<*>?,
        vararg args: Any?
    ): T {
        if (constructor == null) {
            throw IllegalStateException(
                "There is no constructor whose parameter list \"(" +
                    AbstractTypedTable::class.java.name +
                    ", " +
                    AbstractTypedTable.DelayedOperation::class.java.name +
                    ")\""
            )
        }
        return try {
            constructor.newInstance(*args) as T
        } catch (ex: InstantiationException) {
            throw AssertionError(
                "Internal bug: Can not create instance of " +
                    constructor.declaringClass.name
            )
        } catch (ex: IllegalAccessException) {
            throw AssertionError(
                "Internal bug: Can not create instance of " +
                    constructor.declaringClass.name
            )
        } catch (ex: InvocationTargetException) {
            val target = ex.targetException
            if (target is RuntimeException) {
                throw target
            }
            if (target is Error) {
                throw target
            }
            throw AssertionError(
                "Internal bug: Can not create instance of " +
                    constructor.declaringClass.name
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun <E> resolve(table: Table<E>, resolver: RootTableResolver?): TableImplementor<E> {
        if (table is TableImplementor<*>) {
            return table as TableImplementor<E>
        }
        if (table is TableProxy<*>) {
            return (table as TableProxy<E>).__resolve(resolver)
        }
        throw IllegalArgumentException("Unknown table implementation")
    }

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun <E> resolveForRender(
        table: Table<E>,
        builder: AbstractSqlBuilder<*>
    ): TableImplementor<E> {
        val replacement = builder.getMutationExpressionReplacement(table)
        return resolve(
            if (replacement is Table<*>) replacement as Table<E> else table,
            builder.astContext
        )
    }
}
