package com.reservation.worker

import com.reservation.jooq.Tables.SHIPMENT_REQUEST
import com.reservation.jpa.testcontainers.MySqlTestContainerConfig
import com.reservation.worker.domain.WmsClient
import com.reservation.worker.domain.WmsResult
import com.reservation.worker.domain.WmsTimeoutException
import com.reservation.worker.infrastructure.ShipmentClaimRepository
import org.assertj.core.api.Assertions.assertThat
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.test.context.TestPropertySource
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Commit 5: 워커의 조건부 claim 과 상태 전이(SENT/UNKNOWN/FAILED_RETRYABLE)를 검증한다.
 * - 마이그레이션 주체는 order-api 지만, 워커 단독 테스트라 여기서는 flyway 를 켜서 스키마를 만든다.
 */
@SpringBootTest
@Import(MySqlTestContainerConfig::class, ShipmentWorkerIntegrationTest.FakeWmsConfig::class)
@TestPropertySource(
    properties = [
        "spring.flyway.enabled=true",
        // 테스트 중 스케줄러가 끼어들지 않도록 폴링 주기를 매우 길게 둔다(수동 호출로 검증).
        "shipment.worker.poll-delay=3600000",
    ],
)
class ShipmentWorkerIntegrationTest(
    @Autowired private val worker: ShipmentWorker,
    @Autowired private val claimRepository: ShipmentClaimRepository,
    @Autowired private val dsl: DSLContext,
) {
    /**
     * 출고 결과를 orderId 접두사로 제어하는 fake WMS: timeout-* 는 timeout, fail-* 는 실패, 그 외 성공.
     */
    @TestConfiguration(proxyBeanMethods = false)
    class FakeWmsConfig {
        @Bean
        @Primary
        fun fakeWmsClient(): WmsClient = WmsClient { orderId, _, _ ->
            when {
                orderId.startsWith("timeout-") -> throw WmsTimeoutException("WMS timeout(모사)")
                orderId.startsWith("fail-") -> throw RuntimeException("WMS 실패(모사)")
                else -> WmsResult("WMS-${UUID.randomUUID()}")
            }
        }
    }

    @Test
    fun `PENDING 을 claim 해 WMS 전송 성공하면 SENT 가 된다`() {
        val id = insertPending("ok-${UUID.randomUUID()}")

        worker.dispatchPending()

        assertThat(statusOf(id)).isEqualTo("SENT")
        assertThat(wmsShipmentIdOf(id)).startsWith("WMS-")
    }

    @Test
    fun `WMS timeout 은 실패가 아니라 UNKNOWN 으로 남는다`() {
        val id = insertPending("timeout-${UUID.randomUUID()}")

        worker.dispatchPending()

        assertThat(statusOf(id)).isEqualTo("UNKNOWN")
    }

    @Test
    fun `WMS 명확한 실패는 FAILED_RETRYABLE 이다`() {
        val id = insertPending("fail-${UUID.randomUUID()}")

        worker.dispatchPending()

        assertThat(statusOf(id)).isEqualTo("FAILED_RETRYABLE")
    }

    @Test
    fun `여러 워커가 동시에 claim 해도 하나만 성공한다`() {
        val id = insertPending("concurrent-${UUID.randomUUID()}")
        val threadCount = 10
        val pool = Executors.newFixedThreadPool(threadCount)
        val ready = CountDownLatch(1)
        val successes = AtomicInteger(0)

        val futures = (1..threadCount).map {
            pool.submit {
                ready.await()
                if (claimRepository.claim(id)) successes.incrementAndGet()
            }
        }
        ready.countDown()
        futures.forEach { it.get() }
        pool.shutdown()

        assertThat(successes.get()).isEqualTo(1)
        assertThat(statusOf(id)).isEqualTo("SENDING")
    }

    private fun insertPending(orderId: String): Long {
        val now = LocalDateTime.now()
        return dsl.insertInto(SHIPMENT_REQUEST)
            .set(SHIPMENT_REQUEST.ORDER_ID, orderId)
            .set(SHIPMENT_REQUEST.PRODUCT_ID, 1L)
            .set(SHIPMENT_REQUEST.QUANTITY, 1)
            .set(SHIPMENT_REQUEST.STATUS, "PENDING")
            .set(SHIPMENT_REQUEST.ATTEMPT_COUNT, 0)
            .set(SHIPMENT_REQUEST.CREATED_AT, now)
            .set(SHIPMENT_REQUEST.UPDATED_AT, now)
            .returning(SHIPMENT_REQUEST.ID)
            .fetchOne()!![SHIPMENT_REQUEST.ID]
    }

    private fun statusOf(id: Long): String? =
        dsl.select(SHIPMENT_REQUEST.STATUS).from(SHIPMENT_REQUEST)
            .where(SHIPMENT_REQUEST.ID.eq(id)).fetchOne(SHIPMENT_REQUEST.STATUS)

    private fun wmsShipmentIdOf(id: Long): String? =
        dsl.select(SHIPMENT_REQUEST.WMS_SHIPMENT_ID).from(SHIPMENT_REQUEST)
            .where(SHIPMENT_REQUEST.ID.eq(id)).fetchOne(SHIPMENT_REQUEST.WMS_SHIPMENT_ID)
}
