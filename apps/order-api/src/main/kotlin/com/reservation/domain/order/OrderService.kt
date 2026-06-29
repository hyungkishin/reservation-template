package com.reservation.domain.order

import com.reservation.domain.product.ProductRepository
import com.reservation.support.error.CoreException
import com.reservation.support.error.ErrorType
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Commit 1: 가장 단순한 주문/결제 흐름.
 *
 * ⚠ 의도적 안티패턴: 재고 확인 → PG 승인 → 주문/결제 저장을 "하나의 @Transactional" 안에서 처리한다.
 *    - PG 승인 호출(approve)이 트랜잭션 안에 있으므로, PG RTT(수백 ms~수 초) 동안 DB 커넥션을 계속 점유한다.
 *    - 외부 PG 가 느려지거나 timeout 나면 트랜잭션 시간이 그대로 늘어나 커넥션 풀이 고갈될 수 있다.
 *    - 실서비스 구조로는 위험하다. Commit 2 에서 PG 승인을 트랜잭션 밖으로 분리한다.
 */
@Component
class OrderService(
    private val productRepository: ProductRepository,
    private val orderRepository: OrderRepository,
    private val paymentRepository: PaymentRepository,
    private val paymentGateway: PaymentGateway,
) {
    @Transactional
    fun placeOrder(command: PlaceOrderCommand): PlaceOrderResult {
        // 1. 재고/가격 조회 (jOOQ 조회)
        val product = productRepository.findSummary(command.productId)
            ?: throw CoreException(ErrorType.NOT_FOUND, "[productId=${command.productId}] 상품을 찾을 수 없습니다.")

        // 2. 재고 확인 (아직 차감/선점은 하지 않는다 → 동시성 하 oversell 가능. Commit 3 에서 Redis 선점으로 해결)
        if (product.stock < command.quantity) {
            throw CoreException(ErrorType.OUT_OF_STOCK, "재고 부족: 재고=${product.stock}, 요청=${command.quantity}")
        }
        val amount = product.price * command.quantity

        // 3. PG 승인 (★ 외부 호출이 트랜잭션 안에 있다 — RTT 동안 DB 커넥션 점유)
        val pg = paymentGateway.approve(PaymentApproveCommand(command.orderId, amount))

        // 4. 주문 저장 (JPA 쓰기)
        val order = orderRepository.save(
            Order(
                orderId = command.orderId,
                productId = command.productId,
                quantity = command.quantity,
                amount = amount,
                status = OrderStatus.PAYMENT_COMPLETED,
            ),
        )

        // 5. 결제 저장 (JPA 쓰기)
        paymentRepository.save(
            Payment(
                orderId = command.orderId,
                pgTransactionId = pg.pgTransactionId,
                amount = amount,
                status = PaymentStatus.APPROVED,
                approvedAt = pg.approvedAt,
            ),
        )

        return PlaceOrderResult(order.orderId, order.status, pg.pgTransactionId, amount)
    }
}

data class PlaceOrderCommand(
    val orderId: String,
    val productId: Long,
    val quantity: Int,
)

data class PlaceOrderResult(
    val orderId: String,
    val status: OrderStatus,
    val pgTransactionId: String,
    val amount: Long,
)
