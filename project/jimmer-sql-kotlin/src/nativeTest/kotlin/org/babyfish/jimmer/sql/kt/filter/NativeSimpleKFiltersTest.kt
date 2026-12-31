package org.babyfish.jimmer.sql.kt.filter

import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.compat.emptyPlatformSortedMap

private class FilterModel
private class FilterHolder(val child: FilterModel?)

private class NormalFilter : KFilter<FilterModel> {
    override fun filter(args: KFilterArgs<FilterModel>) {}
}

private class ShardingFilter : KShardingFilter<FilterModel> {
    override fun filter(args: KFilterArgs<FilterModel>) {}
}

class NativeSimpleKFiltersTest {
    @Test
    fun testRegistrationAndShardingLookup() {
        val filters = SimpleKFilters()
        val normal = NormalFilter()
        val sharding = ShardingFilter()
        filters.register(FilterModel::class, normal)
        assertSame(normal, filters.getFilter(FilterModel::class))
        assertNull(filters.getFilter(FilterModel::class, true))

        filters.register(FilterModel::class, sharding)
        assertSame(sharding, filters.getFilter(FilterModel::class))
        assertSame(sharding, filters.getFilter(FilterModel::class, true))

        filters.registerTarget(FilterHolder::child, normal)
        assertSame(normal, filters.getTargetFilter(FilterHolder::child))

        val dsl = KFilterDsl(filters)
        assertSame(filters, dsl.filterManager)
        dsl.disable(normal)
        assertSame(sharding, filters.getFilter(FilterModel::class))
        assertNull(filters.getTargetFilter(FilterHolder::child))
        dsl.enable(normal)
        assertSame(normal, filters.getTargetFilter(FilterHolder::child))
        dsl.disable(sharding)
        assertNull(filters.getFilter(FilterModel::class))
        dsl.enable(sharding)
        assertSame(sharding, filters.getFilter(FilterModel::class))
        dsl.disableByTypes(ShardingFilter::class)
        assertNull(filters.getFilter(FilterModel::class))
        dsl.enableByTypes(ShardingFilter::class)
        assertSame(sharding, filters.getFilter(FilterModel::class))
        val modelType = ImmutableType.newBuilder("1", FilterModel::class)
            .id(0, "id", Int::class)
            .build()
        dsl.setBehavior(modelType, LogicalDeletedBehavior.IGNORED)
        assertSame(LogicalDeletedBehavior.IGNORED, filters.getBehavior(modelType))
        val modelProp = modelType.props.getValue("id")
        dsl.setBehavior(modelProp, LogicalDeletedBehavior.REVERSED)
        assertSame(LogicalDeletedBehavior.REVERSED, filters.getBehavior(modelProp))
        dsl.setBehavior(modelType, LogicalDeletedBehavior.DEFAULT)
        assertSame(LogicalDeletedBehavior.DEFAULT, filters.getBehavior(modelType))
        assertSame(LogicalDeletedBehavior.REVERSED, filters.getBehavior(modelProp))

        val ref: Ref<PlatformSortedMap<String, Any>?> = Ref.of(emptyPlatformSortedMap())
        filters.registerParameterMapRef(FilterModel::class, ref)
        assertSame(ref, filters.getParameterMapRef(FilterModel::class))
        filters.registerTargetParameterMapRef(FilterHolder::child, ref)
        assertSame(ref, filters.getTargetParameterMapRef(FilterHolder::child))
    }
}
