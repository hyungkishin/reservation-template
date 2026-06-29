package com.reservation.domain.order

import com.reservation.domain.shipment.ShipmentRequest
import com.reservation.domain.shipment.ShipmentRequestRepository
import com.reservation.domain.shipment.ShipmentStatus
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Commit 2~4: 주문 확정만 담당하는 "짧은 DB 트랜잭션". 외부 RTT 0, 순수 DB write 만.
 *
 * 트랜잭션 안에 포함:
 *  - 주문 상태 PAYMENT_COMPLETED
 *  - 결제 승인 정보
 *  - 재고 확정 이력
 *  - (Commit 4) 출고 요청 이력 PENDING  ← 결제 완료 후 출고 이벤트 유실 방지
 *
 * 트랜잭션 안에 절대 넣지 않음: PG 승인/취소, Redis, WMS 호출.
 */
@Component
class OrderConfirmTxService(
    private val orderRepository: OrderRepository,
    private val paymentRepository: PaymentRepository,
    private val stockConfirmHistoryRepository: StockConfirmHistoryRepository,
    private val shipmentRequestRepository: ShipmentRequestRepository,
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
        // 출고 요청 이력을 같은 트랜잭션에 PENDING 으로 저장한다.
        // WMS 호출은 트랜잭션 밖(워커)에서 처리하지만, "출고를 보내야 한다"는 사실은 여기서 함께 커밋해 유실을 막는다.
        shipmentRequestRepository.save(
            ShipmentRequest(
                orderId = command.orderId,
                productId = command.productId,
                quantity = command.quantity,
                status = ShipmentStatus.PENDING,
            ),
        )
        return PlaceOrderResult(order.orderId, order.status, command.pgTransactionId, command.amount)
    }
}
