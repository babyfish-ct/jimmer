package org.babyfish.jimmer.sql.fetcher

/**
 * FetchType for associations decorated by
 * [org.babyfish.jimmer.sql.ManyToOne]
 * or [org.babyfish.jimmer.sql.OneToOne]
 */
enum class ReferenceFetchType {

    /**
     * Use `jimmer.default-reference-fetch-type`
     */
    AUTO,

    /**
     * Use another batch query to fetch associated objects.
     */
    SELECT,

    /**
     * - If the association cache is enabled, query associated objects from cache
     * - otherwise, it is same to [JOIN_ALWAYS]
     */
    JOIN_IF_NO_CACHE,

    /**
     * Use `left join` to fetch nullable associated objects,
     * or `inner join` to fetch nonnull associated objects.
     *
     * Note
     * - The max join fetch depth is limited by `jimmer.max-join-fetch-depth`
     * - If here is conflict predicate join which is NOT in `or` predicate,
     * the fetch join and predicate join can be merged
     */
    JOIN_ALWAYS
}
