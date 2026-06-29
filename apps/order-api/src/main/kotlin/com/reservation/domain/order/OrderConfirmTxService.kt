package com.reservation.domain.order

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Commit 2: 주문 확정만 담당하는 "짧은 DB 트랜잭션".
 *
 * 트랜잭션 안에 포함: 주문 저장 / 결제 승인 정보 저장 / 재고 확정 이력 저장 (전부 순수 DB write, JPA).
 * 트랜잭션 안에 절대 넣지 않음: PG 승인/취소, Redis, WMS 등 외부 호출.
 */
@Component
class OrderConfirmTxService(
    private val orderRepository: OrderRepository,
    private val paymentRepository: PaymentRepository,
    private val stockConfirmHistoryRepository: StockConfirmHistoryRepository,
) {
    @Transactional
    fun confirm(command: ConfirmOrderCommand): PlaceOrderResult {
        val order = orderRepository.save(
            Order(
                orderId = command.orderId,
                productId = command.productId,
                quantity = command.quantity,
                amount = command.amount,
                status = OrderStatus.PAYMENT_COMPLETED,
            ),
        )
        paymentRepository.save(
            Payment(
                orderId = command.orderId,
                pgTransactionId = command.pgTransactionId,
                amount = command.amount,
                status = PaymentStatus.APPROVED,
                approvedAt = command.approvedAt,
            ),
        )
        stockConfirmHistoryRepository.save(
            StockConfirmHistory(
                orderId = command.orderId,
                productId = command.productId,
                quantity = command.quantity,
            ),
        )
        return PlaceOrderResult(order.orderId, order.status, command.pgTransactionId, command.amount)
    }
}
