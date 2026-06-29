package com.reservation.order

import com.reservation.application.order.OrderFacade
import com.reservation.domain.order.OrderStatus
import com.reservation.domain.order.PlaceOrderCommand
import com.reservation.infrastructure.payment.PaymentGatewayMock
import com.reservation.jooq.Tables.ORDERS
import com.reservation.jooq.Tables.PAYMENT
import com.reservation.jooq.Tables.SHIPMENT_REQUEST
import com.reservation.jooq.Tables.STOCK_CONFIRM_HISTORY
import com.reservation.jpa.testcontainers.MySqlTestContainerConfig
import com.reservation.redis.testcontainers.RedisTestContainerConfig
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
 * Commit 3: Redis 재고 선점 + 멱등 처리를 포함한 주문 흐름을 검증한다.
 */
@SpringBootTest
@Import(MySqlTestContainerConfig::class, RedisTestContainerConfig::class)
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
        // 출고 요청 이력이 같은 트랜잭션에 PENDING 으로 저장된다.
        assertThat(rowCount(SHIPMENT_REQUEST, orderId)).isEqualTo(1)
        val shipmentStatus = dsl.select(SHIPMENT_REQUEST.STATUS).from(SHIPMENT_REQUEST)
            .where(SHIPMENT_REQUEST.ORDER_ID.eq(orderId)).fetchOne(SHIPMENT_REQUEST.STATUS)
        assertThat(shipmentStatus).isEqualTo("PENDING")
    }

    @Test
    fun `같은 orderId 재요청은 멱등 처리된다 - 같은 결과 반환, PG 재승인 없음, 중복 저장 없음`() {
        val orderId = "order-${UUID.randomUUID()}"
        val first = orderFacade.placeOrder(PlaceOrderCommand(orderId, seededProductId, 1))
        val approveCountAfterFirst = paymentGatewayMock.approveCount.get()

        val second = orderFacade.placeOrder(PlaceOrderCommand(orderId, seededProductId, 1))

        assertThat(second.orderId).isEqualTo(first.orderId)
        assertThat(second.pgTransactionId).isEqualTo(first.pgTransactionId)
        assertThat(paymentGatewayMock.approveCount.get()).isEqualTo(approveCountAfterFirst)
        assertThat(rowCount(ORDERS, orderId)).isEqualTo(1)
    }

    @Test
    fun `재고보다 많이 주문하면 OUT_OF_STOCK 이다`() {
        val orderId = "order-${UUID.randomUUID()}"

        assertThatThrownBy {
            orderFacade.placeOrder(PlaceOrderCommand(orderId, seededProductId, 1_000_000))
        }.isInstanceOf(CoreException::class.java)

        assertThat(rowCount(ORDERS, orderId)).isEqualTo(0)
    }

    private fun rowCount(table: org.jooq.Table<*>, orderId: String): Int =
        dsl.fetchCount(dsl.selectFrom(table).where(table.field("order_id", String::class.java)!!.eq(orderId)))
}
