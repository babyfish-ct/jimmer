package org.babyfish.jimmer.sql.fetcher

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.compat.PlatformConsumer

private class SimpleFetcherModel
private class SimpleFetcherChild

class NativeSimpleFetcherTest {
    @Test
    fun testSimpleFetcherFields() {
        val type = ImmutableType.newBuilder("1", SimpleFetcherModel::class)
            .id(0, "id", Int::class)
            .add(1, "simpleFetcherName", ImmutablePropCategory.SCALAR, String::class, true)
            .build()
        val fetcher = Fetchers.of<SimpleFetcherModel>(type)
            .add("simpleFetcherName")
        assertNotNull(fetcher.fieldMap["simpleFetcherName"])
        assertTrue(fetcher.fieldMap["simpleFetcherName"]!!.isSimpleField)
        val all = fetcher.allScalarFields()
        assertTrue(all.fieldMap.containsKey("simpleFetcherName"))
        assertEquals(fetcher.immutableType, all.immutableType)
        val configured = Fetchers.of<SimpleFetcherModel>(type).add(
            "simpleFetcherName",
            null,
            PlatformConsumer { config -> config.batch(7) }
        )
        assertEquals(7, configured.fieldMap.getValue("simpleFetcherName").batchSize)

        val childType = ImmutableType.newBuilder("1", SimpleFetcherChild::class)
            .id(0, "id", Int::class)
            .build()
        val parentType = ImmutableType.newBuilder("1", SimpleFetcherModel::class)
            .id(0, "id", Int::class)
            .add(
                1,
                "simpleFetcherChild",
                ImmutablePropCategory.REFERENCE,
                SimpleFetcherChild::class,
                true
            )
            .build()
        val childFetcher = Fetchers.of<SimpleFetcherChild>(childType)
        val refFetcher = Fetchers.of<SimpleFetcherModel>(parentType)
            .allReferenceFields()
        assertTrue(refFetcher.fieldMap.containsKey("simpleFetcherChild"))
        val nested = refFetcher.add("simpleFetcherChild", childFetcher)
        assertEquals(childFetcher, nested.fieldMap.getValue("simpleFetcherChild").childFetcher)
        val removed = nested.remove("simpleFetcherChild")
        assertEquals(null, removed.fieldMap["simpleFetcherChild"])

        val recursive = Fetchers.of<SimpleFetcherModel>(parentType).addRecursion(
            "simpleFetcherChild",
            null
        )
        val recursiveField = recursive.fieldMap.getValue("simpleFetcherChild")
        assertNotNull(recursiveField.recursionStrategy)
    }
}
