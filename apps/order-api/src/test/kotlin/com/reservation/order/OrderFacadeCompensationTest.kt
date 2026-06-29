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
import com.reservation.domain.order.PlaceOrderResult
import com.reservation.domain.order.ReservationResult
import com.reservation.domain.order.StockConfirmHistory
import com.reservation.domain.order.StockConfirmHistoryRepository
import com.reservation.domain.order.StockReservationService
import com.reservation.domain.product.ProductRepository
import com.reservation.domain.product.ProductSummary
import com.reservation.domain.shipment.ShipmentRequest
import com.reservation.domain.shipment.ShipmentRequestRepository
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

/**
 * Commit 2~3 실패/보상 경로 (순수 단위 테스트, 가짜 협력자).
 */
class OrderFacadeCompensationTest {

    private class FakeProductRepository : ProductRepository {
        override fun findSummary(productId: Long) = ProductSummary(productId, 100_000, 100)
    }

    private class RecordingStockReservation(
        private val result: ReservationResult = ReservationResult.RESERVED,
    ) : StockReservationService {
        var reserveCount = 0
        var releaseCount = 0
        override fun reserve(productId: Long, orderId: String, quantity: Int, initialStock: Int): ReservationResult {
            reserveCount++
            return result
        }
        override fun release(productId: Long, orderId: String) {
            releaseCount++
        }
    }

    private class FakeOrderRepository(private val saveBehavior: (Order) -> Order) : OrderRepository {
        override fun save(order: Order): Order = saveBehavior(order)
        override fun findResult(orderId: String): PlaceOrderResult? = null
    }

    private class ApprovingThenCancelFailingGateway : PaymentGateway {
        var cancelAttempts = 0
        override fun approve(command: PaymentApproveCommand) = PaymentApproveResult("PG-test", LocalDateTime.now())
        override fun cancel(pgTransactionId: String) {
            cancelAttempts++
            throw RuntimeException("PG 취소 실패(모사)")
        }
    }

    private class ApproveFailingGateway : PaymentGateway {
        var cancelAttempts = 0
        override fun approve(command: PaymentApproveCommand): PaymentApproveResult =
            throw RuntimeException("PG 승인 실패(모사)")
        override fun cancel(pgTransactionId: String) {
            cancelAttempts++
        }
    }

    private class NoopPaymentRepository : PaymentRepository {
        override fun save(payment: Payment): Payment = payment
    }

    private class NoopStockConfirmHistoryRepository : StockConfirmHistoryRepository {
        override fun save(history: StockConfirmHistory): StockConfirmHistory = history
    }

    private class NoopShipmentRequestRepository : ShipmentRequestRepository {
        override fun save(shipmentRequest: ShipmentRequest): ShipmentRequest = shipmentRequest
    }

    private class RecordingCompensationLogRepository : CompensationLogRepository {
        val saved = mutableListOf<CompensationLog>()
        override fun save(log: CompensationLog): CompensationLog {
            saved.add(log)
            return log
        }
    }

    @Test
    fun `confirm 실패 후 PG 취소마저 실패하면 compensation_log 기록 + 선점 복구`() {
        val gateway = ApprovingThenCancelFailingGateway()
        val reservation = RecordingStockReservation()
        val compLogRepo = RecordingCompensationLogRepository()
        val confirmTx = OrderConfirmTxService(
            FakeOrderRepository { throw RuntimeException("DB 저장 실패(모사)") },
            NoopPaymentRepository(),
            NoopStockConfirmHistoryRepository(),
            NoopShipmentRequestRepository(),
        )
        val facade = OrderFacade(
            FakeProductRepository(),
            FakeOrderRepository { it },
            reservation,
            gateway,
            confirmTx,
            CompensationService(compLogRepo),
        )

        assertThatThrownBy { facade.placeOrder(PlaceOrderCommand("order-x", 1L, 1)) }
            .isInstanceOf(RuntimeException::class.java)

        assertThat(gateway.cancelAttempts).isEqualTo(1)
        assertThat(compLogRepo.saved).hasSize(1)
        assertThat(reservation.releaseCount).isEqualTo(1)
    }

    @Test
    fun `PG 승인이 실패하면 재고 선점을 복구한다`() {
        val gateway = ApproveFailingGateway()
        val reservation = RecordingStockReservation()
        val confirmTx = OrderConfirmTxService(
            FakeOrderRepository { it },
            NoopPaymentRepository(),
            NoopStockConfirmHistoryRepository(),
            NoopShipmentRequestRepository(),
        )
        val facade = OrderFacade(
            FakeProductRepository(),
            FakeOrderRepository { it },
            reservation,
            gateway,
            confirmTx,
            CompensationService(RecordingCompensationLogRepository()),
        )

        assertThatThrownBy { facade.placeOrder(PlaceOrderCommand("order-y", 1L, 1)) }
            .isInstanceOf(RuntimeException::class.java)

        assertThat(reservation.reserveCount).isEqualTo(1)
        assertThat(reservation.releaseCount).isEqualTo(1)
        assertThat(gateway.cancelAttempts).isEqualTo(0)
    }
}
