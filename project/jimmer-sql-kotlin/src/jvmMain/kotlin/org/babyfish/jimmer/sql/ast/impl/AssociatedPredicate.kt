package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.associated.VirtualPredicate
import org.babyfish.jimmer.sql.ast.impl.query.MutableSubQueryImpl
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RootTableResolver
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import java.util.function.Function

open class AssociatedPredicate(
    parentTable: Table<*>,
    prop: ImmutableProp,
    private val block: Function<Table<*>, Predicate?>
) : AbstractPredicate(), VirtualPredicate {

    private val parenTable: Table<*> = parentTable

    private val prop: ImmutableProp = normalizeProp(parentTable, prop)

    override fun accept(visitor: AstVisitor) {
        throw UnsupportedOperationException("`${javaClass.name}` does not support `accept`")
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        throw UnsupportedOperationException("`${javaClass.name}` does not support `renderTo`")
    }

    override fun precedence(): Int {
        throw UnsupportedOperationException("`${javaClass.name}` does not support `precedence`")
    }

    override fun getTableImplementor(resolver: RootTableResolver): TableImplementor<*> =
        if (parenTable is TableImplementor<*>) {
            parenTable
        } else {
            (parenTable as TableProxy<*>).__resolve(resolver)
        }

    override fun getSubKey(): Any = prop.name

    override fun determineHasVirtualPredicate(): Boolean = true

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
        ctx.resolveVirtualPredicate(this)

    override fun toFinalPredicate(
        parent: AbstractMutableStatementImpl,
        virtualPredicates: MutableList<VirtualPredicate>,
        op: VirtualPredicate.Op
    ): Predicate? {
        val query: MutableSubQueryImpl
        val table: Table<*>
        if (parenTable is TableImplementor<*>) {
            query = MutableSubQueryImpl(parent, prop.targetType)
            table = query.getTable()
        } else {
            val proxy: TableProxy<*> = TableProxies.fluent(prop.targetType.javaClass)
            query = MutableSubQueryImpl(parent, proxy)
            table = proxy
        }
        var hasUserPredicates = false
        val predicates: MutableList<Predicate?>
        if (op == VirtualPredicate.Op.AND) {
            predicates = ArrayList(virtualPredicates.size)
            predicates.add(null)
            for (virtualPredicate in virtualPredicates) {
                val predicate = (virtualPredicate as AssociatedPredicate).block.apply(table)
                if (predicate != null) {
                    predicates.add(predicate)
                    hasUserPredicates = true
                }
            }
            if (hasUserPredicates) {
                predicates[0] = table.inverseGetAssociatedId<Any?>(prop).eq(parenTable.getId<Any?>())
            }
        } else {
            val orPredicates = ArrayList<Predicate>(virtualPredicates.size)
            for (virtualPredicate in virtualPredicates) {
                val predicate = (virtualPredicate as AssociatedPredicate).block.apply(table)
                if (predicate != null) {
                    orPredicates.add(predicate)
                    hasUserPredicates = true
                }
            }
            if (hasUserPredicates) {
                predicates = ArrayList()
                predicates.add(table.inverseGetAssociatedId<Any?>(prop).eq(parenTable.getId<Any?>()))
                predicates.add(Predicate.or(*orPredicates.toTypedArray()))
            } else {
                predicates = ArrayList()
                predicates.add(table.inverseGetAssociatedId<Any?>(prop).eq(parenTable.getId<Any?>()))
            }
        }
        if (!hasUserPredicates) {
            return null
        }
        query.where(*predicates.toTypedArray())
        return query.exists()
    }

    companion object {

        private fun normalizeProp(parentTable: Table<*>, prop: ImmutableProp): ImmutableProp {
            var p = prop
            if (p.declaringType != parentTable.immutableType) {
                if (!p.declaringType.isAssignableFrom(parentTable.immutableType)) {
                    throw IllegalArgumentException(
                        "The property \"" +
                            p +
                            "\" does not belong to the current type \"" +
                            parentTable.immutableType +
                            "\""
                    )
                }
                p = parentTable.immutableType.getProp(p.name)
            }
            if (!p.isAssociation(TargetLevel.PERSISTENT)) {
                if (p.isTransient) {
                    throw IllegalArgumentException(
                        "\"" + p + "\" cannot be transient"
                    )
                }
                if (p.isRemote && p.mappedBy != null) {
                    throw IllegalArgumentException(
                        "\"" + p + "\" cannot be remote and reversed(with `mappedBy`)"
                    )
                }
                throw IllegalArgumentException(
                    "\"" +
                        p +
                        "\" is not association property of \"" +
                        parentTable.immutableType +
                        "\""
                )
            }
            return p
        }
    }
}
