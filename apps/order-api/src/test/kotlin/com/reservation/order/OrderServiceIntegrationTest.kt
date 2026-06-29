package com.reservation.order

import com.reservation.domain.order.OrderService
import com.reservation.domain.order.OrderStatus
import com.reservation.domain.order.PlaceOrderCommand
import com.reservation.jooq.Tables.ORDERS
import com.reservation.jooq.Tables.PAYMENT
import com.reservation.jpa.testcontainers.MySqlTestContainerConfig
import com.reservation.support.error.CoreException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

/**
 * Commit 1: 가장 단순한 주문/결제 흐름의 정상 동작과 재고 부족 처리를 검증한다.
 * (조회는 jOOQ 로 직접 읽어 확인)
 */
@SpringBootTest
@Import(MySqlTestContainerConfig::class)
class OrderServiceIntegrationTest(
    @Autowired private val orderService: OrderService,
    @Autowired private val dsl: DSLContext,
) {
    private val seededProductId = 1L

    @Test
    fun `주문하면 주문과 결제가 저장되고 PAYMENT_COMPLETED 가 된다`() {
        val orderId = "order-${UUID.randomUUID()}"

        val result = orderService.placeOrder(PlaceOrderCommand(orderId, seededProductId, 2))

        assertThat(result.status).isEqualTo(OrderStatus.PAYMENT_COMPLETED)
        assertThat(result.amount).isEqualTo(200_000L)
        assertThat(result.pgTransactionId).startsWith("PG-")

        val savedStatus = dsl.select(ORDERS.STATUS).from(ORDERS)
            .where(ORDERS.ORDER_ID.eq(orderId)).fetchOne(ORDERS.STATUS)
        assertThat(savedStatus).isEqualTo("PAYMENT_COMPLETED")

        val savedPgTx = dsl.select(PAYMENT.PG_TRANSACTION_ID).from(PAYMENT)
            .where(PAYMENT.ORDER_ID.eq(orderId)).fetchOne(PAYMENT.PG_TRANSACTION_ID)
        assertThat(savedPgTx).isEqualTo(result.pgTransactionId)
    }

    @Test
    fun `재고보다 많이 주문하면 OUT_OF_STOCK 이다`() {
        val orderId = "order-${UUID.randomUUID()}"

        assertThatThrownBy {
            orderService.placeOrder(PlaceOrderCommand(orderId, seededProductId, 1_000_000))
        }.isInstanceOf(CoreException::class.java)
    }
}
