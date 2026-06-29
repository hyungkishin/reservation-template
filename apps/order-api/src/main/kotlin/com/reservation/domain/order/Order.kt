package com.reservation.domain.order

import com.reservation.jpa.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table

@Entity
@Table(name = "orders")
class Order(
    orderId: String,
    productId: Long,
    quantity: Int,
    amount: Long,
    status: OrderStatus,
) : BaseEntity() {
    /** 클라이언트가 부여하는 비즈니스 키(멱등 키). DB unique 로 중복 주문을 막는다(Commit 3 에서 본격 활용). */
    @Column(name = "order_id", nullable = false, unique = true)
    var orderId: String = orderId
        protected set

    @Column(name = "product_id", nullable = false)
    var productId: Long = productId
        protected set

    @Column(name = "quantity", nullable = false)
    var quantity: Int = quantity
        protected set

    @Column(name = "amount", nullable = false)
    var amount: Long = amount
        protected set

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: OrderStatus = status
        protected set
}
