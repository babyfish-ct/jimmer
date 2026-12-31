package org.babyfish.jimmer.sql.filter

import org.babyfish.jimmer.sql.ast.table.Props

/**
 *
 * This interface should only be used by Java, kotlin developers can use `KAssociationIntegrityAssuranceFilter<E>`
 *
 * The user's commitment to ensure that the filtered fields of two associated objects are the same.
 *
 * Let's look at an example with the following defined entities:
 * ```
 * &#64;MappedSupperclass
 * public interface TenantAware {
 *     String tenant()
 * }
 * ```
 *
 * ```
 * &#64;Entity
 * public interface Department extends TenantAware {
 *     ...
 * }
 * ```
 *
 * ```
 * &#64;Entity
 * public interface Employee extends TenantAware {
 *     &#64;ManyToOne
 *     Department department(); // Nonnull many-to-one association
 *     ...
 * }
 * ```
 *
 * Here both Department and Employee support multi-tenancy, with a defined filter:
 * ```
 * &#64;Entity
 * public interface TenantAwareFilter extends AssociationIntegrityAssuranceFilter&lt;TenantAwareProps&gt; {
 *     &#64;Override
 *     public void filter(FilterArgs&lt;P&gt; args) {
 *         ...
 *     }
 * }
 * ```
 *
 * This filter implements the `AssociationIntegrityAssuranceFilter` interface.
 * This indicates the user's commitment that associated `Department` and `Employee` objects must belong to
 * the same tenant, `Department` and `Employee` objects belonging to different tenants will never be associated.
 * If the many-to-one association `Employee.department` could not be null without the filter,
 * then with this filter applied to both `Department` and `Employee` sides, this association also cannot be null.
 *
 * @param P Filtered type, it is often a type decorated by `@[org.babyfish.jimmer.sql.MappedSuperclass]`.
 */
interface AssociationIntegrityAssuranceFilter<P : Props> : Filter<P>
