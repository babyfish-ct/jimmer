package org.babyfish.jimmer.sql.cache

/**
 * This interface should be implemented by user-defined `CacheFactory`
 */
fun interface FilterStateAware {

    /**
     * This method is invoked by Jimmer, it can be ignored by user.
     * @param filterState
     */
    fun setFilterState(filterState: FilterState)
}
