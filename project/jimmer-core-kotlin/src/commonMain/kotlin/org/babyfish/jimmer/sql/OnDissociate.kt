package org.babyfish.jimmer.sql

/**
 * The annotation can only be used on reference association
 * based on foreign key.
 *
 * When the parent object of some child objects is deleted,
 * or when some child objects of a parent object are dissociated:
 * - If the attribute of @OnDissociate is NONE, throw exception
 * - If the attribute of @OnDissociate is SET_NULL,
 *   the parent properties of child objects will be set null
 * - If the attribute of @OnDissociate is DELETE,
 *   the child objects will be deleted too.
 */
@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class OnDissociate(val value: DissociateAction)
