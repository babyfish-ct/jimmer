package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryReadSupport
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.query.TableUsageVisitor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.Objects
import java.util.function.Function

interface RealTable : Iterable<RealTable> {

    val tableLikeImplementor: TableLikeImplementor<*>

    val parent: RealTable?

    val key: Key

    val aliasKey: TableAliasKey

    val baseTableOwner: BaseTableOwner?

    fun child(key: Key): RealTable

    fun isOptimizableBridgeTo(child: RealTable, ctx: AstContext): Boolean

    fun isMappedIdColumnSource(ctx: AstContext): Boolean

    fun use(visitor: TableUsageVisitor)

    fun renderTo(builder: AbstractSqlBuilder<*>, cte: Boolean)

    fun renderColumn(
        builder: AbstractSqlBuilder<*>,
        columnName: String,
        foreignKeyInBaseQuery: Boolean,
        readSupport: BaseQueryReadSupport?,
        baseTableOwner: BaseTableOwner?
    )

    fun renderDefinition(
        builder: AbstractSqlBuilder<*>,
        definition: ColumnDefinition,
        foreignKeyInBaseQuery: Boolean,
        readSupport: BaseQueryReadSupport?,
        baseTableOwner: BaseTableOwner?
    )

    fun renderSelection(
        prop: ImmutableProp,
        rawId: Boolean,
        builder: AbstractSqlBuilder<*>,
        optionalDefinition: ColumnDefinition?,
        withPrefix: Boolean,
        asBlock: Function<Int, String>?,
        idViewAllowed: Boolean
    )

    fun renderJoinAsFrom(builder: SqlBuilder, mode: TableImplementor.RenderMode)

    class Key {

        val scope: JoinTypeMergeScope?

        val weakJoinHandle: WeakJoinHandle?

        val treatedType: ImmutableType?

        val joinName: String

        constructor(
            scope: JoinTypeMergeScope?,
            inverse: Boolean,
            joinProp: ImmutableProp?,
            weakJoinHandle: WeakJoinHandle?
        ) : this(scope, inverse, joinProp, weakJoinHandle, null)

        constructor(
            scope: JoinTypeMergeScope?,
            inverse: Boolean,
            joinProp: ImmutableProp?,
            weakJoinHandle: WeakJoinHandle?,
            treatedType: ImmutableType?
        ) {
            this.scope = scope
            this.weakJoinHandle = weakJoinHandle
            this.treatedType = treatedType
            this.joinName = when {
                treatedType != null -> "treatAs($treatedType)"
                joinProp == null -> ""
                inverse -> {
                    val opposite = joinProp.opposite
                    if (opposite != null) opposite.name else "←" + joinProp.name
                }
                else -> joinProp.name
            }
        }

        override fun hashCode(): Int {
            var result = System.identityHashCode(scope)
            result = 31 * result + joinName.hashCode()
            result = 31 * result + Objects.hashCode(weakJoinHandle)
            result = 31 * result + Objects.hashCode(treatedType)
            return result
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other == null || javaClass != other.javaClass) {
                return false
            }
            other as Key
            if (scope !== other.scope) {
                return false
            }
            if (joinName != other.joinName) {
                return false
            }
            return Objects.equals(weakJoinHandle, other.weakJoinHandle) &&
                treatedType === other.treatedType
        }

        override fun toString(): String =
            "Key{" +
                "scope=$scope" +
                ", joinName=$joinName" +
                ", weakJoinHandle=$weakJoinHandle" +
                ", treatedType=$treatedType" +
                "}"
    }
}
