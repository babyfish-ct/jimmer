package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.PlatformConsumer

interface Fetcher<E> {

    val javaClass: PlatformClass<E>

    val immutableType: ImmutableType

    val fieldMap: Map<String, Field>

    @NewChain
    fun allScalarFields(): Fetcher<E>

    @NewChain
    fun allReferenceFields(): Fetcher<E>

    /**
     * allScalars + allForeignKeys
     * @return A new fetcher
     */
    @NewChain
    fun allTableFields(): Fetcher<E>

    /**
     * Fetch a property without child fetcher,
     * for associated property, that means fetch id-only object
     * @param prop Propery name
     * @return A new fetcher
     */
    @NewChain
    fun add(prop: String?): Fetcher<E>

    /**
     * Fetch a property with child fetcher,
     * error will be raised if the specified property is not association
     * @param prop Property name
     * @param childFetcher Deeper child fetcher for associated objects
     * @return A new fetcher
     */
    @NewChain
    fun add(
        prop: String?,
        childFetcher: Fetcher<*>?
    ): Fetcher<E>

    /**
     * Fetch a property with child fetcher and more configuration,
     * error will be raised if the specified property is not association
     * @param prop Property name
     * @param childFetcher Deeper child fetcher for associated objects
     * @param loaderBlock An optional lambda expression that lets the user set more configurations
     * @return A new fetcher
     */
    @NewChain
    fun add(
        prop: String?,
        childFetcher: Fetcher<*>?,
        loaderBlock: PlatformConsumer<out FieldConfig<*, out Table<*>>>?
    ): Fetcher<E>

    @NewChain
    fun addRecursion(
        prop: String?,
        loaderBlock: PlatformConsumer<out FieldConfig<*, out Table<*>>>?
    ): Fetcher<E>

    /**
     * Fetch association directly based on foreign key, the associated object has only id property
     * @param prop Property name
     * @param referenceType Reference type which has 2 choices
     *
     * - DEFAULT: The associated will filtered by global filters(include built-lt logical deleted filter)
     * - RAW: Raw value of foreign key
     *
     * If the property is not an association directly based on foreign key, this argument will be ignored
     * @return A new fetcher
     */
    @NewChain
    fun add(prop: String?, referenceType: IdOnlyFetchType?): Fetcher<E>

    /**
     * Unfetch a property
     * @param prop Property name
     * @return A new fetcher
     */
    @NewChain
    fun remove(prop: String?): Fetcher<E>

    fun toString(multiLine: Boolean): String
}
