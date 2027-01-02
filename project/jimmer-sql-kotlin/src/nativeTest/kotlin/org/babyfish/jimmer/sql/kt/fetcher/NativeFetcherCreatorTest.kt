package org.babyfish.jimmer.sql.kt.fetcher

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private class FetcherModel

class NativeFetcherCreatorTest {
    @Test
    fun testNewFetcher() {
        val creator = newFetcher(FetcherModel::class)
        assertEquals(FetcherModel::class, creator.type)
        assertEquals(creator, newFetcher(FetcherModel::class))
        assertEquals(creator.hashCode(), newFetcher(FetcherModel::class).hashCode())
        assertFalse(creator == newFetcher(String::class))
        assertEquals(true, creator.toString().contains("FetcherModel"))
    }
}
