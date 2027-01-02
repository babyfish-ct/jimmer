package org.babyfish.jimmer.sql.fetcher

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.fetcher.Fetchers
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf

private data class DtoMetadataEntity(val id: Long)

private class HandWrittenDtoView(
    val id: Long
) : View<DtoMetadataEntity> {
    override fun toEntity(): DtoMetadataEntity = DtoMetadataEntity(id)
}

class DtoMetadataNativeTest {

    @Test
    fun testHandWrittenViewMetadataRegistration() {
        val entityType = ImmutableType.newBuilder("native.dto.entity", DtoMetadataEntity::class)
            .id(0, "id", Long::class)
            .build()
        val fetcher = Fetchers.of<DtoMetadataEntity>(entityType)
        val metadata = DtoMetadata(
            HandWrittenDtoView::class,
            fetcher,
            { HandWrittenDtoView(it.id) }
        )
        assertSame(HandWrittenDtoView::class, metadata.dtoType)
        assertSame(fetcher, metadata.fetcher)
        assertEquals(7L, metadata.converter.apply(DtoMetadataEntity(7L)).id)
        assertSame(
            metadata,
            DtoMetadata.of<DtoMetadataEntity, HandWrittenDtoView>(HandWrittenDtoView::class)
        )
        @Suppress("UNCHECKED_CAST")
        val platformType = platformClassOf(HandWrittenDtoView::class) as PlatformClass<HandWrittenDtoView>
        assertSame(
            metadata,
            DtoMetadata.of<DtoMetadataEntity, HandWrittenDtoView>(platformType)
        )
    }

    @Test
    fun testExplicitRegistrationWithTypeLessMetadata() {
        val entityType = ImmutableType.newBuilder("native.dto.entity2", DtoMetadataEntity::class)
            .id(0, "id", Long::class)
            .build()
        val metadata = DtoMetadata<DtoMetadataEntity, HandWrittenDtoView>(
            Fetchers.of(entityType),
            { HandWrittenDtoView(it.id) }
        )
        assertNull(metadata.dtoType)
        val registered = DtoMetadata.register(HandWrittenDtoView::class, metadata)
        assertSame(metadata, registered)
        val resolved = DtoMetadata.of<DtoMetadataEntity, HandWrittenDtoView>(HandWrittenDtoView::class)
        assertEquals(HandWrittenDtoView::class, resolved.dtoType)
        assertEquals(metadata, resolved)
    }
}
