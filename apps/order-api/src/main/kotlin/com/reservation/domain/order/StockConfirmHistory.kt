package com.reservation.domain.order

import com.reservation.jpa.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table

/**
 * 재고 확정 이력. 주문 확정 트랜잭션 안에서 주문/결제와 함께 저장된다.
 * (실제 재고 차감/선점은 Commit 3 의 Redis 가 담당. 여기서는 "이 주문이 재고를 확정했다"는 이력만 남긴다.)
 */
@Entity
@Table(name = "stock_confirm_history")
class StockConfirmHistory(
    orderId: String,
    productId: Long,
    quantity: Int,
) : BaseEntity() {
    @Column(name = "order_id", nullable = false, unique = true)
    var orderId: String = orderId
        protected set

    @Column(name = "product_id", nullable = false)
    var productId: Long = productId
        protected set

    @Column(name = "quantity", nullable = false)
    var quantity: Int = quantity
        protected set
}
