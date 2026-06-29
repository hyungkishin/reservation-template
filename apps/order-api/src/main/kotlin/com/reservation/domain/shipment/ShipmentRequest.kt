package com.reservation.domain.shipment

import com.reservation.jpa.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table

/**
 * 미전송 출고 요청 이력. 주문 확정 트랜잭션 안에서 PENDING 으로 저장된다.
 * 쓰기(PENDING insert)는 order-api 의 JPA, 상태 전이(claim/완료)는 워커의 jOOQ 조건부 update 가 담당한다.
 */
@Entity
@Table(name = "shipment_request")
class ShipmentRequest(
    orderId: String,
    productId: Long,
    quantity: Int,
    status: ShipmentStatus,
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

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: ShipmentStatus = status
        protected set
}
