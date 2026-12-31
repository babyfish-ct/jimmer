package org.babyfish.jimmer.sql.event

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface DatabaseEvent {

    /**
     * Is the value of specified property changed.
     * @param prop The specified property
     * @return Is the value of specified property changed
     * - If the current event is [EntityEvent],
     *   returns whether the declaring type of specified property
     *   is assignable from the entity type of current event object
     *   and whether the value of specified property is changed.
     * - If the current event is [AssociationEvent]
     *   returns whether the specified property is [AssociationEvent.getImmutableProp]
     */
    fun isChanged(prop: ImmutableProp): Boolean

    /**
     * Is the value of specified property changed
     * @param prop The specified property
     * @return Is the value of specified property changed
     * - If the current event is [EntityEvent],
     *   returns whether the declaring type of specified property
     *   is assignable from the entity type of current event object
     *   and whether the value of specified property is changed.
     * - If the current event is [AssociationEvent]
     *   returns whether the specified property is [AssociationEvent.getImmutableProp]
     */
    fun isChanged(prop: TypedProp<*, *>): Boolean

    /**
     * Determine whether the trigger for sending the current event is within
     * a transaction or based on binlog
     *
     * - If the event is fired by binlog trigger, returns null
     * - If the event is fired by transaction trigger, returns current trigger
     *
     * Notes, If you use jimmer in spring-boot and accept events with `@EventListener`,
     * it will be very important to determine whether this property is null.
     * Because once the `triggerType` of `SqlClient` is set to `BOTH`, the same event
     * will be notified twice.
     *
     * @return The current connection or null
     */
    val connection: SqlConnection?

    val reason: Any?

    val isEvict: Boolean
}
