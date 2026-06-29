package com.reservation.domain.order

import java.time.LocalDateTime

/** 주문 요청 유스케이스 입력. */
data class PlaceOrderCommand(
    val orderId: String,
    val productId: Long,
    val quantity: Int,
)

/** 주문 확정 트랜잭션 입력. PG 승인이 끝난 뒤 DB 에 확정 저장할 정보. */
data class ConfirmOrderCommand(
    val orderId: String,
    val productId: Long,
    val quantity: Int,
    val amount: Long,
    val pgTransactionId: String,
    val approvedAt: LocalDateTime,
)

/** 주문 결과. */
data class PlaceOrderResult(
    val orderId: String,
    val status: OrderStatus,
    val pgTransactionId: String,
    val amount: Long,
)
