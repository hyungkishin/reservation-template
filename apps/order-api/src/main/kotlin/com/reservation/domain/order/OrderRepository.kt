package com.reservation.domain.order

interface OrderRepository {
    fun save(order: Order): Order

    /** 멱등 조회: 이미 완료된 주문이면 그 결과를 돌려준다(없으면 null). */
    fun findResult(orderId: String): PlaceOrderResult?
}
