package com.reservation.application.order

import com.reservation.domain.order.CompensationService
import com.reservation.domain.order.ConfirmOrderCommand
import com.reservation.domain.order.OrderConfirmTxService
import com.reservation.domain.order.OrderRepository
import com.reservation.domain.order.PaymentApproveCommand
import com.reservation.domain.order.PaymentGateway
import com.reservation.domain.order.PlaceOrderCommand
import com.reservation.domain.order.PlaceOrderResult
import com.reservation.domain.order.ReservationResult
import com.reservation.domain.order.StockReservationService
import com.reservation.domain.product.ProductRepository
import com.reservation.support.error.CoreException
import com.reservation.support.error.ErrorType
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Commit 3: Redis 재고 선점 추가. **@Transactional 없음.**
 *
 * 흐름(전부 DB 트랜잭션 밖에서 조율):
 *  1) Redis 재고 선점(원자적) — 멱등 처리 포함
 *  2) PG 승인 — 실패 시 선점 복구
 *  3) 짧은 확정 트랜잭션 — 실패 시 PG 취소 보상 + 선점 복구
 */
@Component
class OrderFacade(
    private val productRepository: ProductRepository,
    private val orderRepository: OrderRepository,
    private val stockReservationService: StockReservationService,
    private val paymentGateway: PaymentGateway,
    private val orderConfirmTxService: OrderConfirmTxService,
    private val compensationService: CompensationService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun placeOrder(command: PlaceOrderCommand): PlaceOrderResult {
        val product = productRepository.findSummary(command.productId)
            ?: throw CoreException(ErrorType.NOT_FOUND, "[productId=${command.productId}] 상품을 찾을 수 없습니다.")
        val amount = product.price * command.quantity

        // 1. Redis 재고 선점 (DB 트랜잭션 밖, 원자적)
        when (stockReservationService.reserve(command.productId, command.orderId, command.quantity, product.stock)) {
            ReservationResult.OUT_OF_STOCK ->
                throw CoreException(ErrorType.OUT_OF_STOCK, "재고가 부족합니다.")

            ReservationResult.ALREADY_RESERVED ->
                // 멱등: 같은 orderId 재요청. 완료된 주문이면 그 결과를 그대로 반환(중복 결제 방지).
                return orderRepository.findResult(command.orderId)
                    ?: throw CoreException(ErrorType.CONFLICT, "이미 처리 중인 주문입니다: ${command.orderId}")

            ReservationResult.RESERVED -> { /* 진행 */ }
        }

        // 2. PG 승인 (트랜잭션 밖). 실패하면 선점을 복구한다.
        val pg = try {
            paymentGateway.approve(PaymentApproveCommand(command.orderId, amount))
        } catch (e: Exception) {
            log.warn("PG 승인 실패 → 재고 선점 복구. orderId={}", command.orderId, e)
            stockReservationService.release(command.productId, command.orderId)
            throw e
        }

        // 3. 주문 확정 (짧은 트랜잭션). 실패하면 PG 취소 보상 + 선점 복구.
        return try {
            orderConfirmTxService.confirm(
                ConfirmOrderCommand(
                    orderId = command.orderId,
                    productId = command.productId,
                    quantity = command.quantity,
                    amount = amount,
                    pgTransactionId = pg.pgTransactionId,
                    approvedAt = pg.approvedAt,
                ),
            )
        } catch (e: Exception) {
            compensate(command.orderId, pg.pgTransactionId, e)
            stockReservationService.release(command.productId, command.orderId)
            throw e
        }
    }

    /** PG 승인 성공 후 DB 저장 실패 → PG 취소 보상. 취소마저 실패하면 재처리 이력으로 남긴다. */
    private fun compensate(orderId: String, pgTransactionId: String, cause: Exception) {
        log.warn("PG 승인 후 DB 저장 실패 → 보상(PG 취소) 시도. orderId={}", orderId, cause)
        try {
            paymentGateway.cancel(pgTransactionId)
            log.info("보상(PG 취소) 성공. orderId={}", orderId)
        } catch (cancelError: Exception) {
            log.error("보상(PG 취소)마저 실패 → compensation_log 기록(재처리 대상). orderId={}", orderId, cancelError)
            compensationService.recordFailedCancel(
                orderId = orderId,
                pgTransactionId = pgTransactionId,
                reason = "confirm 실패: ${cause.message} / 취소 실패: ${cancelError.message}",
            )
        }
    }
}
