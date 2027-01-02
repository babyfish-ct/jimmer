package org.babyfish.jimmer.sql.kt.common.model.embedded

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.isEmbedded
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.kt.common.model.embedded.dto.DynamicRectInput
import org.babyfish.jimmer.sql.kt.common.model.embedded.dto.RectFlatView
import org.babyfish.jimmer.sql.kt.common.model.embedded.dto.RectFoldView
import org.babyfish.jimmer.sql.kt.common.model.embedded.dto.RectView
import org.babyfish.jimmer.sql.kt.common.model.embedded.dto.ReusableTransformInput
import org.babyfish.jimmer.sql.kt.common.model.embedded.dto.TransformFlatView
import org.babyfish.jimmer.sql.kt.common.model.embedded.dto.TransformSpecification
import org.babyfish.jimmer.sql.kt.common.model.embedded.dto.TransformView
import org.babyfish.jimmer.sql.kt.common.model.embedded.dto.TransformView2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun point(x: Long, y: Long): Point = new(Point::class).by {
    this.x = x
    this.y = y
}

private fun rect(
    leftTop: Point = point(1, 2),
    rightBottom: Point? = point(11, 22)
): Rect = new(Rect::class).by {
    this.leftTop = leftTop
    this.rightBottom = rightBottom
}

private fun location(host: String = "localhost", port: Int? = 8080): Location =
    new(Location::class).by {
        this.host = host
        this.port = port
    }

private fun transform(
    id: Long = 1L,
    source: Rect = rect(),
    target: Rect = rect(point(10, 20), point(30, 40))
): Transform = new(Transform::class).by {
    this.id = id
    this.source = source
    this.target = target
}

class CommonEmbeddedModelTest {

    @Test
    fun testPointEntityAndFormula() {
        val point = point(3, 4)
        assertEquals(3L, point.x)
        assertEquals(4L, point.y)
        assertEquals(5.0, point.distance)
        val type = (point as ImmutableSpi).__type()
        assertEquals(setOf("x", "y", "distance"), type.props.keys)
        assertTrue(type.isEmbeddable)
        assertFalse(type.isEntity)
        assertEquals(ImmutablePropCategory.SCALAR, type.getProp("x").category)
        assertEquals(ImmutablePropCategory.SCALAR, type.getProp("distance").category)
        assertEquals("distance", PointProps.DISTANCE.unwrap().name)
        assertEquals(type, PointProps.X.unwrap().declaringType)
    }

    @Test
    fun testRectEntityAndAreaFormula() {
        val rect = rect(point(1, 2), point(11, 22))
        assertEquals(1L, rect.leftTop.x)
        assertEquals(22L, rect.rightBottom?.y)
        assertEquals(200L, rect.area)
        val nullableRect = rect(rightBottom = null)
        assertEquals(null, nullableRect.area)
        val type = (rect as ImmutableSpi).__type()
        assertEquals(setOf("leftTop", "rightBottom", "area"), type.props.keys)
        assertTrue(type.isEmbeddable)
        assertTrue(type.getProp("leftTop").isEmbedded(EmbeddedLevel.SCALAR))
        assertEquals(type, RectProps.LEFT_TOP.unwrap().declaringType)
        assertEquals("area", RectProps.AREA.unwrap().name)
    }

    @Test
    fun testLocationEmbeddable() {
        val location = location()
        assertEquals("localhost", location.host)
        assertEquals(8080, location.port)
        val nullable = location(host = "remote", port = null)
        assertEquals("remote", nullable.host)
        assertEquals(null, nullable.port)
        val type = (location as ImmutableSpi).__type()
        assertEquals(setOf("host", "port"), type.props.keys)
        assertTrue(type.isEmbeddable)
        assertEquals("localhost", location().host)
    }

    @Test
    fun testTransformEntityAndSourceLeftTopFormula() {
        val source = rect(point(1, 2), point(3, 4))
        val transform = transform(source = source)
        assertEquals(1L, transform.id)
        assertEquals(source, transform.source)
        assertEquals(10L, transform.target.leftTop.x)
        assertEquals(1L, transform.sourceLeftTop.x)
        assertEquals(2L, transform.sourceLeftTop.y)
        val type = (transform as ImmutableSpi).__type()
        assertEquals(setOf("id", "source", "target", "sourceLeftTop"), type.props.keys)
        assertTrue(type.isEntity)
        assertTrue(type.getProp("source").isEmbedded(EmbeddedLevel.SCALAR))
        assertTrue(type.getProp("target").isEmbedded(EmbeddedLevel.SCALAR))
        assertEquals("sourceLeftTop", TransformProps.SOURCE_LEFT_TOP.unwrap().name)
        assertEquals("source", TransformProps.SOURCE.unwrap().name)
    }

    @Test
    fun testRectViewDto() {
        val view = RectView(
            RectView.TargetOf_leftTop(1, 2),
            RectView.TargetOf_rightBottom(11, 22)
        )
        assertEquals(1L, view.leftTop.x)
        assertEquals(22L, view.rightBottom?.y)
        val copy = view.copy(rightBottom = null)
        assertEquals(null, copy.rightBottom)
        assertEquals(22L, view.rightBottom?.y)
        assertEquals(view, RectView(RectView.TargetOf_leftTop(1, 2), RectView.TargetOf_rightBottom(11, 22)))
        assertEquals(view.hashCode(), RectView(RectView.TargetOf_leftTop(1, 2), RectView.TargetOf_rightBottom(11, 22)).hashCode())
        assertTrue(view.toString().contains("RectView("))
        val rect = view.toImmutable()
        assertEquals(1L, rect.leftTop.x)
        assertEquals(11L, rect.rightBottom?.x)
        assertEquals(RectView(rect(point(1, 2), point(11, 22))), view)
        assertNotNull(RectView.METADATA)
    }

    @Test
    fun testRectFlatAndFoldDtos() {
        val flat = RectFlatView(ltX = 1, ltY = 2, rbX = 11, rbY = 22)
        assertEquals(1L, flat.ltX)
        assertEquals(22L, flat.rbY)
        val rect = flat.toImmutable()
        assertEquals(1L, rect.leftTop.x)
        assertEquals(11L, rect.rightBottom?.x)
        val copy = flat.copy(ltX = 5)
        assertEquals(5L, copy.ltX)
        assertEquals(1L, flat.ltX)

        val fold = RectFoldView(
            RectFoldView.TargetOf_leftTopPoint(1, 2),
            RectFoldView.TargetOf_rightBottomPoint(11, 22)
        )
        assertEquals(1L, fold.leftTopPoint.x)
        assertEquals(22L, fold.rightBottomPoint.y)
        val folded = fold.toImmutable()
        assertEquals(2L, folded.leftTop.y)
        assertEquals(11L, folded.rightBottom?.x)
        assertNotNull(RectFlatView.METADATA)
        assertNotNull(RectFoldView.METADATA)
    }

    @Test
    fun testDynamicRectInputDto() {
        val input = DynamicRectInput(
            DynamicRectInput.TargetOf_leftTop(x = 1, y = 2),
            DynamicRectInput.TargetOf_rightBottom(x = null, y = 22)
        )
        assertEquals(1L, input.leftTop.x)
        assertEquals(2L, input.leftTop.y)
        assertTrue(input.isRightBottomLoaded)
        assertTrue(input.leftTop.isXLoaded)
        assertTrue(input.leftTop.isYLoaded)
        assertFalse(input.rightBottom?.isXLoaded ?: true)
        val rect = input.toImmutable()
        assertEquals(1L, rect.leftTop.x)
        assertEquals(22L, rect.rightBottom?.y)
        assertNotNull(DynamicRectInput.METADATA)
    }

    @Test
    fun testTransformViewDtos() {
        val transform = transform()
        val view = TransformView(transform)
        assertEquals(1L, view.id)
        assertEquals(1L, view.source.leftTop.x)
        assertEquals(40L, view.target.rightBottom?.y)
        val view2 = TransformView2(transform)
        assertEquals(200L, view2.source.area)
        assertEquals(40L, view2.target.rightBottom?.y)
        assertEquals(1L, view2.source.leftTop.x)
        assertTrue(view.toString().contains("TransformView("))
        assertNotNull(TransformView.METADATA)
        assertNotNull(TransformView2.METADATA)
    }

    @Test
    fun testTransformFlatViewDto() {
        val transform = transform()
        val flat = TransformFlatView(transform)
        assertEquals(1L, flat.id)
        assertEquals(1L, flat.sourceX1)
        assertEquals(2L, flat.sourceY1)
        assertEquals(11L, flat.sourceX2)
        assertEquals(22L, flat.sourceY2)
        assertEquals(10L, flat.targetX1)
        assertEquals(20L, flat.targetY1)
        assertEquals(30L, flat.targetX2)
        assertEquals(40L, flat.targetY2)
        val copy = flat.copy(id = 2L)
        assertEquals(2L, copy.id)
        assertEquals(1L, flat.id)
        assertNotNull(TransformFlatView.METADATA)
    }

    @Test
    fun testReusableTransformInputDto() {
        val input = ReusableTransformInput(
            1L,
            DynamicRectInput(
                DynamicRectInput.TargetOf_leftTop(x = 1, y = 2),
                DynamicRectInput.TargetOf_rightBottom(x = 3, y = 4)
            )
        )
        assertEquals(1L, input.id)
        assertEquals(1L, input.source.leftTop.x)
        val transform = input.toEntity()
        assertEquals(1L, transform.id)
        assertEquals(1L, transform.source.leftTop.x)
        assertEquals(4L, transform.source.rightBottom?.y)
        assertNotNull(ReusableTransformInput.METADATA)
    }

    @Test
    fun testTransformSpecificationDto() {
        val spec = TransformSpecification(minX = 1L, maxX = 10L)
        assertEquals(1L, spec.minX)
        assertEquals(10L, spec.maxX)
        val copy = spec.copy(maxX = 20L)
        assertEquals(20L, copy.maxX)
        assertEquals(10L, spec.maxX)
        assertEquals(spec, TransformSpecification(1L, 10L))
        assertEquals(spec.hashCode(), TransformSpecification(1L, 10L).hashCode())
        assertTrue(spec.toString().contains("TransformSpecification("))
        assertNotNull(spec.copy(minX = 2L))
    }

    @Test
    fun testEmbeddedDtosJsonBindingShape() {
        val view = RectView(
            RectView.TargetOf_leftTop(1, 2),
            RectView.TargetOf_rightBottom(3, 4)
        )
        assertEquals(view, view.copy())
        assertNotNull(RectView.METADATA.converter)
    }
}
