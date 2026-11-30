package org.babyfish.jimmer.sql;

import kotlin.annotation.AnnotationTarget;

import java.lang.annotation.*;

/**
 * Optimistic-lock version of an entity.
 *
 * <p>In an entity inheritance hierarchy, the version must be declared by the
 * root entity or inherited by that root from a mapped superclass. Derived
 * entities use the same version and cannot introduce their own, including
 * through an additional mapped superclass. For JOINED inheritance, the
 * version column belongs to the root table and protects changes to all
 * tables of the entity.</p>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@kotlin.annotation.Target(allowedTargets = AnnotationTarget.PROPERTY)
@Target(ElementType.METHOD)
public @interface Version {}
