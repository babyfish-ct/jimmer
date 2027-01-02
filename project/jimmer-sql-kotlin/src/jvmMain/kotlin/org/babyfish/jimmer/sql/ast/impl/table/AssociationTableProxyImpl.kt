package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.impl.util.TypeCache
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.AssociatedPredicate
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.table.AssociationTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.spi.AbstractTypedTable
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import java.util.function.Function

open class AssociationTableProxyImpl<SE : Any, ST : Table<SE>, TE : Any, TT : Table<TE>>(
    type: AssociationType
) : AbstractTypedTable<Association<SE, TE>>(type),
    AssociationTable<SE, ST, TE, TT>,
    TableProxy<Association<SE, TE>> {

    override fun source(): ST = TableProxies.fluent<ST>(joinOperation<ST>("source"))

    override fun target(): TT = TableProxies.fluent<TT>(joinOperation<TT>("target"))

    override fun asTableEx(): TableEx<Association<SE, TE>> = this

    override fun <P : TableProxy<Association<SE, TE>>> __disableJoin(reason: String): P {
        throw UnsupportedOperationException()
    }

    override fun __baseTableOwner(baseTableOwner: BaseTableOwner?): TableProxy<Association<SE, TE>> {
        throw UnsupportedOperationException()
    }

    override fun __joinType(): JoinType = JoinType.INNER

    override fun <XT : Table<*>> exists(prop: String, block: Function<XT, Predicate>): Predicate? = null

    @Suppress("UNCHECKED_CAST")
    override fun <XT : Table<*>> exists(prop: ImmutableProp, block: Function<XT, Predicate>): Predicate =
        AssociatedPredicate(this, prop, block as Function<Table<*>, Predicate?>)

    companion object {

        private val CACHE: TypeCache<AssociationTableProxyImpl<*, *, *, *>> =
            TypeCache({ type -> AssociationTableProxyImpl<Any, Table<Any>, Any, Table<Any>>(type as AssociationType) }, false)

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <SE : Any, ST : Table<SE>, TE : Any, TT : Table<TE>> table(
            associationType: AssociationType
        ): AssociationTable<SE, ST, TE, TT> =
            CACHE.get(associationType) as AssociationTableProxyImpl<SE, ST, TE, TT>
    }
}
