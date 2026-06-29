package com.reservation.infrastructure.order

import com.reservation.domain.order.Order
import com.reservation.domain.order.OrderRepository
import com.reservation.domain.order.OrderStatus
import com.reservation.domain.order.PlaceOrderResult
import com.reservation.jooq.Tables.ORDERS
import com.reservation.jooq.Tables.PAYMENT
import org.jooq.DSLContext
import org.springframework.stereotype.Component

/**
 * 하이브리드 어댑터: 저장은 JPA, 멱등 조회는 jOOQ(orders + payment 조인).
 */
@Component
class OrderRepositoryImpl(
    private val orderJpaRepository: OrderJpaRepository,
    private val dsl: DSLContext,
) : OrderRepository {
    override fun save(order: Order): Order = orderJpaRepository.save(order)

    override fun findResult(orderId: String): PlaceOrderResult? =
        dsl.select(ORDERS.STATUS, ORDERS.AMOUNT, PAYMENT.PG_TRANSACTION_ID)
            .from(ORDERS)
            .leftJoin(PAYMENT).on(PAYMENT.ORDER_ID.eq(ORDERS.ORDER_ID))
            .where(ORDERS.ORDER_ID.eq(orderId))
            .fetchOne { r ->
                PlaceOrderResult(
                    orderId = orderId,
                    status = OrderStatus.valueOf(r[ORDERS.STATUS]),
                    pgTransactionId = r[PAYMENT.PG_TRANSACTION_ID] ?: "",
                    amount = r[ORDERS.AMOUNT],
                )
            }
}
