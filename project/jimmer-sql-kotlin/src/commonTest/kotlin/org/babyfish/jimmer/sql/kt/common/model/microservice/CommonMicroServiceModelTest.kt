package org.babyfish.jimmer.sql.kt.common.model.microservice

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.immutablePropIsRemote
import org.babyfish.jimmer.runtime.ImmutableSpi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun product(id: Long = 1L, name: String = "Book"): Product = new(Product::class).by {
    this.id = id
    this.name = name
}

private fun orderItem(
    id: Long = 2L,
    name: String = "Item",
    order: Order? = null,
    products: List<Product> = listOf(product())
): OrderItem = new(OrderItem::class).by {
    this.id = id
    this.name = name
    this.order = order
    this.products = products
}

private fun order(
    id: Long = 3L,
    name: String = "Order",
    orderItems: List<OrderItem> = listOf(orderItem())
): Order = new(Order::class).by {
    this.id = id
    this.name = name
    this.orderItems = orderItems
}

class CommonMicroServiceModelTest {

    @Test
    fun testMicroServiceEntities() {
        val product = product()
        val orderItem = orderItem()
        val order = order()
        assertEquals(1L, product.id)
        assertEquals("Book", product.name)
        assertEquals(2L, orderItem.id)
        assertEquals("Item", orderItem.name)
        assertEquals(1, orderItem.products.size)
        assertEquals("Book", orderItem.products.single().name)
        assertEquals(3L, order.id)
        assertEquals("Order", order.name)
        assertEquals(1, order.orderItems.size)
        assertEquals("Item", order.orderItems.single().name)
    }

    @Test
    fun testMicroServiceMetadata() {
        val orderType = (order() as ImmutableSpi).__type()
        val itemType = (orderItem() as ImmutableSpi).__type()
        val productType = (product() as ImmutableSpi).__type()
        assertEquals(setOf("id", "name", "orderItems"), orderType.props.keys)
        assertEquals(setOf("id", "name", "order", "products"), itemType.props.keys)
        assertEquals(setOf("id", "name", "orderItems"), productType.props.keys)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, orderType.getProp("orderItems").category)
        assertEquals(ImmutablePropCategory.REFERENCE, itemType.getProp("order").category)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, itemType.getProp("products").category)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, productType.getProp("orderItems").category)
        assertEquals(null, itemType.getProp("order").mappedBy)
        assertEquals(null, itemType.getProp("products").mappedBy)
        assertEquals("order", orderType.getProp("orderItems").mappedBy?.name)
        assertEquals("products", productType.getProp("orderItems").mappedBy?.name)
        assertNotNull(OrderProps.ORDER_ITEMS.unwrap())
        assertNotNull(OrderItemProps.PRODUCTS.unwrap())
        assertNotNull(ProductProps.ORDER_ITEMS.unwrap())
    }

    @Test
    fun testRemoteProperties() {
        assertTrue(immutablePropIsRemote(OrderProps.ORDER_ITEMS.unwrap()))
        assertTrue(immutablePropIsRemote(OrderItemProps.ORDER.unwrap()))
        assertTrue(immutablePropIsRemote(OrderItemProps.PRODUCTS.unwrap()))
        assertTrue(immutablePropIsRemote(ProductProps.ORDER_ITEMS.unwrap()))
        assertFalse(immutablePropIsRemote(OrderProps.ID.unwrap()))
        assertFalse(immutablePropIsRemote(OrderItemProps.NAME.unwrap()))
        assertFalse(immutablePropIsRemote(ProductProps.ID.unwrap()))
    }
}
