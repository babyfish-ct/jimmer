package org.babyfish.jimmer.sql.kt.common.model.microservice

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.JoinTable
import org.babyfish.jimmer.sql.ManyToMany
import org.babyfish.jimmer.sql.ManyToOne
import org.babyfish.jimmer.sql.Table

@Entity(microServiceName = "order-item-service")
@Table(name = "COMMON_MS_ORDER_ITEM")
interface OrderItem {

    @Id
    val id: Long

    val name: String

    @ManyToOne
    val order: Order?

    @ManyToMany
    @JoinTable(
        name = "COMMON_MS_ORDER_ITEM_PRODUCT_MAPPING",
        joinColumnName = "ORDER_ITEM_ID",
        inverseJoinColumnName = "PRODUCT_ID"
    )
    val products: List<Product>
}
