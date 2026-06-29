package com.reservation.order

import com.reservation.application.order.OrderFacade
import com.reservation.domain.order.CompensationLog
import com.reservation.domain.order.CompensationLogRepository
import com.reservation.domain.order.CompensationService
import com.reservation.domain.order.Order
import com.reservation.domain.order.OrderConfirmTxService
import com.reservation.domain.order.OrderRepository
import com.reservation.domain.order.Payment
import com.reservation.domain.order.PaymentApproveCommand
import com.reservation.domain.order.PaymentApproveResult
import com.reservation.domain.order.PaymentGateway
import com.reservation.domain.order.PaymentRepository
import com.reservation.domain.order.PlaceOrderCommand
import com.reservation.domain.order.StockConfirmHistory
import com.reservation.domain.order.StockConfirmHistoryRepository
import com.reservation.domain.product.ProductRepository
import com.reservation.domain.product.ProductSummary
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

/**
 * Commit 2 보상 경로(순수 단위 테스트, 가짜 협력자):
 * PG 승인 성공 → DB 저장 실패 → PG 취소(보상)마저 실패 → compensation_log 가 PENDING 으로 기록된다.
 */
class OrderFacadeCompensationTest {

    private class FakeProductRepository : ProductRepository {
        override fun findSummary(productId: Long) = ProductSummary(productId, 100_000, 100)
    }

    private class CancelFailingPaymentGateway : PaymentGateway {
        var cancelAttempts = 0
        override fun approve(command: PaymentApproveCommand) =
            PaymentApproveResult("PG-test", LocalDateTime.now())
        override fun cancel(pgTransactionId: String) {
            cancelAttempts++
            throw RuntimeException("PG 취소 실패(모사)")
        }
    }

    private class FailingOrderRepository : OrderRepository {
        override fun save(order: Order): Order = throw RuntimeException("DB 저장 실패(모사)")
    }

    private class NoopPaymentRepository : PaymentRepository {
        override fun save(payment: Payment): Payment = payment
    }

    private class NoopStockConfirmHistoryRepository : StockConfirmHistoryRepository {
        override fun save(history: StockConfirmHistory): StockConfirmHistory = history
    }

    private class RecordingCompensationLogRepository : CompensationLogRepository {
        val saved = mutableListOf<CompensationLog>()
        override fun save(log: CompensationLog): CompensationLog {
            saved.add(log)
            return log
        }
    }

    @Test
    fun `취소마저 실패하면 compensation_log 가 기록된다`() {
        val gateway = CancelFailingPaymentGateway()
        val compLogRepo = RecordingCompensationLogRepository()
        val confirmTx = OrderConfirmTxService(
            FailingOrderRepository(),
            NoopPaymentRepository(),
            NoopStockConfirmHistoryRepository(),
        )
        val facade = OrderFacade(
            FakeProductRepository(),
            gateway,
            confirmTx,
            CompensationService(compLogRepo),
        )

        assertThatThrownBy {
            facade.placeOrder(PlaceOrderCommand("order-x", 1L, 1))
        }.isInstanceOf(RuntimeException::class.java)

        assertThat(gateway.cancelAttempts).isEqualTo(1)
        assertThat(compLogRepo.saved).hasSize(1)
        assertThat(compLogRepo.saved.first().orderId).isEqualTo("order-x")
    }
}
