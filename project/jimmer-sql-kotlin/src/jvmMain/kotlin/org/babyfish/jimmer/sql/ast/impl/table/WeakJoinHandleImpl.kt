package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableProxies
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.ast.table.spi.UsingWeakJoinMetadataParser
import org.babyfish.jimmer.sql.ast.table.spi.WeakJoinMetadataParser
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.table.spi.UntypedJoinDisabledTableProxy
import java.lang.reflect.Constructor
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type

abstract class WeakJoinHandleImpl(
    @JvmField val weakJoin: WeakJoin<TableLike<*>, TableLike<*>>
) : WeakJoinHandle {

    override val weakJoinType: Class<out WeakJoin<*, *>>
        @Suppress("UNCHECKED_CAST")
        get() = weakJoin.javaClass as Class<out WeakJoin<*, *>>

    companion object {

        private val CACHE: ClassCache<WeakJoinHandle> =
            ClassCache { create(it) }

        private val K_BASE_TABLE_TYPE: Class<*>? = try {
            Class.forName("org.babyfish.jimmer.sql.kt.ast.table.KBaseTable")
        } catch (ex: ClassNotFoundException) {
            null
        }

        @JvmField
        val K_BASE_TABLE_TYPE_SYMBOL: Class<*>? = try {
            Class.forName("org.babyfish.jimmer.sql.kt.ast.table.KBaseTableSymbol")
        } catch (ex: ClassNotFoundException) {
            null
        }

        @JvmStatic
        fun get(weakJoinType: Class<out WeakJoin<*, *>>): WeakJoinHandle =
            CACHE.get(weakJoinType)

        private fun create(weakJoinType: Class<*>): WeakJoinHandle {
            val using = weakJoinType.getAnnotation(UsingWeakJoinMetadataParser::class.java)
            if (using != null) {
                val parser: WeakJoinMetadataParser = try {
                    using.value.java.getConstructor().newInstance()
                } catch (ex: InvocationTargetException) {
                    throw IllegalArgumentException(
                        "Cannot create instance of \"" +
                            using.value.java +
                            "\"",
                        ex.targetException
                    )
                } catch (ex: Exception) {
                    throw IllegalArgumentException(
                        "Cannot create instance of \"" +
                            using.value.java +
                            "\"",
                        ex
                    )
                }
                val metadata = parser.parse(weakJoinType)
                if (metadata != null) {
                    if (metadata.isSourceBaseTable && metadata.isTargetBaseTable) {
                        return BaseTableHandleImpl(null, createWeakJoin(weakJoinType))
                    }
                    return EntityTableHandleImpl(
                        ImmutableType.get(metadata.sourceEntityType!!),
                        ImmutableType.get(metadata.targetEntityType!!),
                        false,
                        false,
                        createWeakJoin(weakJoinType)
                    )
                }
            }
            val typeArguments = Generics.getTypeArguments(weakJoinType, WeakJoin::class.java)
            if (typeArguments.isEmpty()) {
                throw IllegalArgumentException(
                    "Illegal class \"${weakJoinType.name}\", generic arguments are missing"
                )
            }
            val sourceTableType = typeArguments[0]
            val targetTableType = typeArguments[1]
            if (isBaseTable(sourceTableType) && isBaseTable(targetTableType)) {
                return BaseTableHandleImpl(null, createWeakJoin(weakJoinType))
            }
            val sourceType = Generics.getTypeArguments(sourceTableType, TableLike::class.java)[0]
            val targetType = Generics.getTypeArguments(targetTableType, TableLike::class.java)[0]
            if (sourceType !is Class<*> || !sourceType.isAnnotationPresent(Entity::class.java)) {
                throw IllegalArgumentException(
                    "Illegal class \"" +
                        weakJoinType.name +
                        "\", the source type \"" +
                        sourceType +
                        "\" is not entity"
                )
            }
            if (targetType !is Class<*> || !targetType.isAnnotationPresent(Entity::class.java)) {
                throw IllegalArgumentException(
                    "Illegal class \"" +
                        weakJoinType.name +
                        "\", the target type \"" +
                        targetType +
                        "\" is not entity"
                )
            }
            val hasSourceWrapper = TableProxies.tableWrapperClass(sourceType) != null
            val hasTargetWrapper = TableProxies.tableWrapperClass(targetType) != null
            return EntityTableHandleImpl(
                ImmutableType.get(sourceType),
                ImmutableType.get(targetType),
                hasSourceWrapper,
                hasTargetWrapper,
                createWeakJoin(weakJoinType)
            )
        }

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun createWeakJoin(weakJoinType: Class<*>): WeakJoin<TableLike<*>, TableLike<*>> {
            val constructor: Constructor<WeakJoin<TableLike<*>, TableLike<*>>> = try {
                weakJoinType.getDeclaredConstructor() as
                    Constructor<WeakJoin<TableLike<*>, TableLike<*>>>
            } catch (ex: NoSuchMethodException) {
                throw IllegalArgumentException(
                    "No default constructor can be found in \"" +
                        weakJoinType.name +
                        "\""
                )
            }
            constructor.isAccessible = true
            return try {
                constructor.newInstance()
            } catch (ex: InstantiationException) {
                throw IllegalArgumentException(
                    "Cannot create instance of \"" +
                        weakJoinType.name +
                        "\"",
                    ex
                )
            } catch (ex: IllegalAccessException) {
                throw IllegalArgumentException(
                    "Cannot create instance of \"" +
                        weakJoinType.name +
                        "\"",
                    ex
                )
            } catch (ex: InvocationTargetException) {
                throw IllegalArgumentException(
                    "Cannot create instance of \"" +
                        weakJoinType.name +
                        "\"",
                    ex.targetException
                )
            }
        }

        private fun isBaseTable(type: Type): Boolean {
            if (type is Class<*>) {
                if (BaseTable::class.java.isAssignableFrom(type)) {
                    return true
                }
                val kotlinBaseTableType = K_BASE_TABLE_TYPE
                if (kotlinBaseTableType != null &&
                    kotlinBaseTableType.isAssignableFrom(type)
                ) {
                    return true
                }
            }
            val tableType: Class<*> =
                if (type is Class<*>) {
                    type
                } else {
                    (type as ParameterizedType).rawType as Class<*>
                }
            return BaseTable::class.java.isAssignableFrom(tableType)
        }
    }

    class EntityTableHandleImpl : WeakJoinHandleImpl, WeakJoinHandle.EntityTableHandle {

        private val weakJoinLambda: WeakJoinLambda?

        override val sourceType: ImmutableType

        override val targetType: ImmutableType

        private val hasSourceWrapper: Boolean

        private val hasTargetWrapper: Boolean

        internal constructor(
            sourceType: ImmutableType,
            targetType: ImmutableType,
            hasSourceWrapper: Boolean,
            hasTargetWrapper: Boolean,
            weakJoin: WeakJoin<TableLike<*>, TableLike<*>>
        ) : super(weakJoin) {
            this.weakJoinLambda = null
            this.sourceType = sourceType
            this.targetType = targetType
            this.hasSourceWrapper = hasSourceWrapper
            this.hasTargetWrapper = hasTargetWrapper
        }

        constructor(
            weakJoinLambda: WeakJoinLambda,
            hasSourceWrapper: Boolean,
            hasTargetWrapper: Boolean,
            weakJoin: WeakJoin<TableLike<*>, TableLike<*>>
        ) : super(weakJoin) {
            this.weakJoinLambda = weakJoinLambda
            this.sourceType = ImmutableType.get(weakJoinLambda.sourceType)
            this.targetType = ImmutableType.get(weakJoinLambda.targetType)
            this.hasSourceWrapper = hasSourceWrapper
            this.hasTargetWrapper = hasTargetWrapper
        }

        override fun hashCode(): Int =
            weakJoinLambda?.hashCode() ?: weakJoinType.hashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other !is EntityTableHandleImpl) {
                return false
            }
            if (weakJoinLambda != null) {
                return weakJoinLambda == other.weakJoinLambda
            }
            return weakJoinType === other.weakJoinType
        }

        override fun toString(): String =
            "WeakJoinHandle.EntityTable{weakJoin=$weakJoin}"

        @Suppress("UNCHECKED_CAST")
        override fun createPredicate(
            source: TableLike<*>,
            target: TableLike<*>,
            statement: AbstractMutableStatementImpl
        ): Predicate? {
            var src: TableLike<*> = source
            var tgt: TableLike<*> = target
            if (src is BaseTable) {
                src = BaseTableProxies.wrap(src)
            }
            if (tgt is BaseTable) {
                tgt = BaseTableProxies.wrap(tgt)
            }
            if (weakJoin is KWeakJoinImplementor<*, *>) {
                @Suppress("UNCHECKED_CAST")
                val implementor = weakJoin as KWeakJoinImplementor<Any, Any>
                return implementor.on(
                    if (src is TableProxy<*>) {
                        (src as TableProxy<Any>).__unwrap()!!
                    } else {
                        src as Table<Any>
                    },
                    if (tgt is TableProxy<*>) {
                        (tgt as TableProxy<Any>).__unwrap()!!
                    } else {
                        tgt as Table<Any>
                    },
                    statement
                )
            }
            return weakJoin.on(
                if (hasSourceWrapper) {
                    disableJoinWrapped(src, JOIN_ERROR_REASON)
                } else {
                    UntypedJoinDisabledTableProxy(src as TableImplementor<Any>, JOIN_ERROR_REASON)
                },
                if (hasTargetWrapper) {
                    disableJoinWrapped(tgt, JOIN_ERROR_REASON)
                } else {
                    UntypedJoinDisabledTableProxy(tgt as TableImplementor<Any>, JOIN_ERROR_REASON)
                }
            )
        }

        companion object {

            private val JOIN_ERROR_REASON: String =
                "it is forbidden in the implementation of \"" +
                    WeakJoin::class.java.name +
                    "\""

            private val CACHE: ClassCache<WeakJoinHandle> =
                ClassCache { create(it) }

            @Suppress("UNCHECKED_CAST")
            private fun create(weakJoinType: Class<*>): WeakJoinHandle {
                val typeArguments = Generics.getTypeArguments(weakJoinType, WeakJoin::class.java)
                if (typeArguments.isEmpty()) {
                    throw IllegalArgumentException(
                        "Illegal class \"${weakJoinType.name}\", generic arguments are missing"
                    )
                }
                val sourceTableType = typeArguments[0]
                val targetTableType = typeArguments[1]
                val sourceType = Generics.getTypeArguments(sourceTableType, Table::class.java)[0]
                val targetType = Generics.getTypeArguments(targetTableType, Table::class.java)[0]
                if (sourceType !is Class<*> || !sourceType.isAnnotationPresent(Entity::class.java)) {
                    throw IllegalArgumentException(
                        "Illegal class \"" +
                            weakJoinType.name +
                            "\", the source type is not entity"
                    )
                }
                if (targetType !is Class<*> || !targetType.isAnnotationPresent(Entity::class.java)) {
                    throw IllegalArgumentException(
                        "Illegal class \"" +
                            weakJoinType.name +
                            "\", the target type is not entity"
                    )
                }
                val hasSourceWrapper = TableProxies.tableWrapperClass(sourceType) != null
                val hasTargetWrapper = TableProxies.tableWrapperClass(targetType) != null
                val constructor: Constructor<WeakJoin<TableLike<*>, TableLike<*>>> = try {
                    weakJoinType.getDeclaredConstructor() as
                        Constructor<WeakJoin<TableLike<*>, TableLike<*>>>
                } catch (ex: NoSuchMethodException) {
                    throw IllegalArgumentException(
                        "No default constructor can be found in \"" +
                            weakJoinType.name +
                            "\""
                    )
                }
                constructor.isAccessible = true
                val weakJoin: WeakJoin<TableLike<*>, TableLike<*>> = try {
                    constructor.newInstance()
                } catch (ex: InstantiationException) {
                    throw IllegalArgumentException(
                        "Cannot create instance of \"" +
                            weakJoinType.name +
                            "\"",
                        ex
                    )
                } catch (ex: IllegalAccessException) {
                    throw IllegalArgumentException(
                        "Cannot create instance of \"" +
                            weakJoinType.name +
                            "\"",
                        ex
                    )
                } catch (ex: InvocationTargetException) {
                    throw IllegalArgumentException(
                        "Cannot create instance of \"" +
                            weakJoinType.name +
                            "\"",
                        ex.targetException
                    )
                }
                return EntityTableHandleImpl(
                    ImmutableType.get(sourceType),
                    ImmutableType.get(targetType),
                    hasSourceWrapper,
                    hasTargetWrapper,
                    weakJoin
                )
            }

            @Suppress("UNCHECKED_CAST")
            private fun disableJoinWrapped(
                table: TableLike<*>,
                reason: String
            ): TableLike<*> {
                val proxy = TableProxies.wrap<Table<*>>(table as Table<*>) as TableProxy<Any>
                return proxy.__disableJoin<TableProxy<Any>>(reason)
            }
        }
    }

    open class BaseTableHandleImpl(
        private val weakJoinLambda: WeakJoinLambda?,
        weakJoin: WeakJoin<TableLike<*>, TableLike<*>>
    ) : WeakJoinHandleImpl(weakJoin), WeakJoinHandle.BaseTableHandle {

        @Suppress("UNCHECKED_CAST")
        override fun createPredicate(
            source: TableLike<*>,
            target: TableLike<*>,
            statement: AbstractMutableStatementImpl
        ): Predicate? {
            if (weakJoin is KWeakJoinImplementor<*, *>) {
                val implementor = weakJoin as KWeakJoinImplementor<Any, Any>
                return implementor.on(
                    source as TableLike<Any>,
                    target as TableLike<Any>,
                    statement
                )
            }
            return weakJoin.on(
                wrapBaseTable(source),
                wrapBaseTable(target)
            )
        }

        private fun wrapBaseTable(table: TableLike<*>): TableLike<*> =
            if (table is BaseTable) BaseTableProxies.wrap(table) else table

        override fun hashCode(): Int =
            weakJoinLambda?.hashCode() ?: weakJoinType.hashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other !is BaseTableHandleImpl) {
                return false
            }
            if (weakJoinLambda != null) {
                return weakJoinLambda == other.weakJoinLambda
            }
            return weakJoinType === other.weakJoinType
        }

        override fun toString(): String =
            "WeakBaseTableJoinHandle{weakJoin=$weakJoin}"
    }
}
