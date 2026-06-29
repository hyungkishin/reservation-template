package com.reservation.order

import com.reservation.application.order.OrderFacade
import com.reservation.domain.order.OrderStatus
import com.reservation.domain.order.PlaceOrderCommand
import com.reservation.infrastructure.payment.PaymentGatewayMock
import com.reservation.jooq.Tables.ORDERS
import com.reservation.jooq.Tables.PAYMENT
import com.reservation.jooq.Tables.STOCK_CONFIRM_HISTORY
import com.reservation.jpa.testcontainers.MySqlTestContainerConfig
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

/**
 * Commit 2: Facade(트랜잭션 없음) + OrderConfirmTxService(짧은 트랜잭션) 흐름과 보상 경로를 검증한다.
 */
@SpringBootTest
@Import(MySqlTestContainerConfig::class)
class OrderFacadeIntegrationTest(
    @Autowired private val orderFacade: OrderFacade,
    @Autowired private val paymentGatewayMock: PaymentGatewayMock,
    @Autowired private val dsl: DSLContext,
) {
    private val seededProductId = 1L

    @Test
    fun `주문하면 주문·결제·재고확정이력이 한 트랜잭션으로 저장된다`() {
        val orderId = "order-${UUID.randomUUID()}"

        val result = orderFacade.placeOrder(PlaceOrderCommand(orderId, seededProductId, 2))

        assertThat(result.status).isEqualTo(OrderStatus.PAYMENT_COMPLETED)
        assertThat(result.amount).isEqualTo(200_000L)

        assertThat(rowCount(ORDERS, orderId)).isEqualTo(1)
        assertThat(rowCount(PAYMENT, orderId)).isEqualTo(1)
        assertThat(rowCount(STOCK_CONFIRM_HISTORY, orderId)).isEqualTo(1)
    }

    @Test
    fun `PG 승인 후 DB 저장이 실패하면 PG 취소 보상이 호출된다`() {
        // 같은 orderId 로 한 번 더 주문하면 order_id unique 위반으로 확정 트랜잭션이 실패한다.
        val orderId = "order-${UUID.randomUUID()}"
        orderFacade.placeOrder(PlaceOrderCommand(orderId, seededProductId, 1))
        val cancelBefore = paymentGatewayMock.cancelCount.get()

        assertThatThrownBy {
            orderFacade.placeOrder(PlaceOrderCommand(orderId, seededProductId, 1))
        }.isInstanceOf(Exception::class.java)

        // 두 번째 시도는 PG 승인은 됐지만 DB 저장이 실패 → 보상(PG 취소)이 한 번 호출된다.
        assertThat(paymentGatewayMock.cancelCount.get()).isEqualTo(cancelBefore + 1)
        // 주문은 여전히 1건만 존재(중복 저장 안 됨).
        assertThat(rowCount(ORDERS, orderId)).isEqualTo(1)
    }

    private fun rowCount(table: org.jooq.Table<*>, orderId: String): Int =
        dsl.fetchCount(dsl.selectFrom(table).where(table.field("order_id", String::class.java)!!.eq(orderId)))
}
