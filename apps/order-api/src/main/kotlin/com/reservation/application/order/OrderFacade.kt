package com.reservation.application.order

import com.reservation.domain.order.CompensationService
import com.reservation.domain.order.ConfirmOrderCommand
import com.reservation.domain.order.OrderConfirmTxService
import com.reservation.domain.order.PaymentApproveCommand
import com.reservation.domain.order.PaymentGateway
import com.reservation.domain.order.PlaceOrderCommand
import com.reservation.domain.order.PlaceOrderResult
import com.reservation.domain.product.ProductRepository
import com.reservation.support.error.CoreException
import com.reservation.support.error.ErrorType
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Commit 2: 흐름 조율자. **@Transactional 을 붙이지 않는다.**
 *
 * 트랜잭션 밖에서: 재고/가격 조회, PG 승인, (실패 시) PG 취소 보상.
 * 트랜잭션 안에서: OrderConfirmTxService.confirm 만 (짧은 DB write).
 *
 * 핵심 시나리오: PG 승인은 성공했는데 DB 확정 저장이 실패할 수 있다.
 * 이때 PG 취소(보상)가 필요하고, 그 취소마저 실패할 수 있으므로 재처리 이력을 남긴다.
 */
@Component
class OrderFacade(
    private val productRepository: ProductRepository,
    private val paymentGateway: PaymentGateway,
    private val orderConfirmTxService: OrderConfirmTxService,
    private val compensationService: CompensationService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun placeOrder(command: PlaceOrderCommand): PlaceOrderResult {
        // 1. 재고/가격 조회 (트랜잭션 밖, jOOQ)
        val product = productRepository.findSummary(command.productId)
            ?: throw CoreException(ErrorType.NOT_FOUND, "[productId=${command.productId}] 상품을 찾을 수 없습니다.")

        // 2. 재고 확인
        if (product.stock < command.quantity) {
            throw CoreException(ErrorType.OUT_OF_STOCK, "재고 부족: 재고=${product.stock}, 요청=${command.quantity}")
        }
        val amount = product.price * command.quantity

        // 3. PG 승인 (★ 트랜잭션 밖)
        val pg = paymentGateway.approve(PaymentApproveCommand(command.orderId, amount))

        // 4. 주문 확정 (짧은 트랜잭션). 실패 시 PG 취소 보상.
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
