package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.meta.PropId

/**
 * Internal contract between generated draft implementations and the Jimmer runtime.
 * Application code should use generated draft APIs or [org.babyfish.jimmer.DraftObjects] instead.
 *
 * Property IDs can identify a property by index or name. Loaded state determines whether a value
 * is available; visibility independently controls whether the property is exposed by serialization.
 * Drafts are mutable during construction and must not be modified after successful resolution.
 * The list-draft accessors manage runtime caches rather than property values.
 */
interface DraftSpi : Draft, ImmutableSpi {

    /**
     * Unloads a property according to its generated loaded-state rules.
     * For a stored property, this removes its loaded state and clears any cached list draft.
     * Unloading a view can unload its base property; computed properties can have no independently
     * controllable loaded state. Unloading is distinct from assigning a loaded `null` value.
     *
     * @param prop the property ID, identified by index or name
     * @throws IllegalArgumentException if the property is not recognized by the generated unload implementation
     * @throws IllegalStateException if this draft has already been resolved
     */
    fun __unload(prop: PropId)

    /**
     * Unloads a property by name, with the same loaded-state and cache semantics as [__unload].
     *
     * @param prop the property name
     * @throws IllegalArgumentException if the property is not recognized by the generated unload implementation
     * @throws IllegalStateException if this draft has already been resolved
     */
    fun __unload(prop: String)

    /**
     * Assigns a value using the property's generated write rules, including type checks and validation.
     * Writing a stored property marks it loaded; writing an ID view updates its backing association.
     * Assignments to computed properties without generated write support can be ignored.
     * Use [__unload] to remove loaded state instead of assigning `null`.
     *
     * @param prop the property ID, identified by index or name
     * @param value the new value, or `null` when permitted by the property's write rules
     * @throws IllegalArgumentException if the property is unknown or the value violates its write rules
     * @throws ClassCastException if the value has an incompatible runtime type
     */
    fun __set(prop: PropId, value: Any?)

    /**
     * Assigns a property by name, with the same write rules as [__set].
     *
     * @param prop the property name
     * @param value the new value, or `null` when permitted by the property's write rules
     * @throws IllegalArgumentException if the property is unknown or the value violates its write rules
     * @throws ClassCastException if the value has an incompatible runtime type
     */
    fun __set(prop: String, value: Any?)

    /**
     * Changes a property's visibility without changing its value or loaded state.
     * Hiding a property does not unload it, and showing an unloaded property does not load it.
     *
     * @param prop the property ID, identified by index or name
     * @param show whether the property should be visible to serialization
     * @throws IllegalArgumentException if property validation rejects the ID
     * @throws IllegalStateException if this draft has already been resolved
     */
    fun __show(prop: PropId, show: Boolean)

    /**
     * Changes a property's visibility by name, with the same semantics as [__show].
     *
     * @param prop the property name
     * @param show whether the property should be visible to serialization
     * @throws IllegalArgumentException if property validation rejects the name
     * @throws IllegalStateException if this draft has already been resolved
     */
    fun __show(prop: String, show: Boolean)

    /**
     * Returns the context that owns this draft and coordinates related object and list drafts.
     * A generated context-free builder has no owning context.
     *
     * @return the owning context, or `null` for a context-free builder
     */
    fun __draftContext(): DraftContext?

    /**
     * Returns the cached draft for a stored list property without creating one or loading the property.
     * Index-based and named IDs address the same cache. The cache is specific to this owner and property,
     * even when multiple properties share the same base list.
     *
     * @param prop the property ID, identified by index or name
     * @return the cached list draft, or `null` if no draft is cached or the property has no stored list value
     *         (including an unknown property)
     */
    fun __getListDraft(prop: PropId): ListDraft<*>?

    /**
     * Updates the runtime cache for a stored list property without assigning its value or changing its loaded state.
     * Index-based and named IDs address the same cache. A cached draft must correspond to this property's
     * current base list; replacement or unloading of that value invalidates the cache.
     *
     * @param prop the property ID, identified by index or name
     * @param draft the property-local list draft to cache, or `null` to clear the cache
     * @throws IllegalArgumentException if the property is unknown or has no stored list value
     */
    fun __setListDraft(prop: PropId, draft: ListDraft<*>?)

    /**
     * Resolves this context-backed draft to its immutable value, resolving loaded nested drafts and applying validation.
     * Properties that were not loaded remain unloaded. An unchanged draft can reuse its original immutable value.
     * A successful result is cached, so subsequent calls return the same instance.
     *
     * Runtime callers should normally use [DraftContext.resolveObject], which also checks
     * whether the draft can be resolved in the calling context. After successful resolution,
     * the draft must no longer be edited.
     *
     * @return the immutable value represented by this draft
     * @throws org.babyfish.jimmer.CircularReferenceException if resolution encounters a circular draft dependency
     * @throws IllegalArgumentException if a nested draft belongs to an incompatible context
     */
    fun __resolve(): Any

    /**
     * Reports whether this draft has a cached result from successful resolution.
     * This method does not resolve the draft and returns `false` while its first resolution is in progress.
     *
     * @return `true` if an immutable result has been cached, otherwise `false`
     */
    fun __isResolved(): Boolean
}
