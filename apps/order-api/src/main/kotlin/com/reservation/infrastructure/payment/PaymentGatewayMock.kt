package com.reservation.infrastructure.payment

import com.reservation.domain.order.PaymentApproveCommand
import com.reservation.domain.order.PaymentApproveResult
import com.reservation.domain.order.PaymentGateway
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * PG 결제 승인/취소 mock. MSA 의 외부 PG 서비스를 별도 인스턴스 없이 in-process 로 흉내낸다.
 *
 * 핵심: approve/cancel 는 외부 네트워크 RTT 를 동반한다. sleep 으로 RTT 를 모사한다.
 * Commit 2 부터 이 호출들은 트랜잭션 "밖"(Facade)에서 일어난다.
 */
@Component
class PaymentGatewayMock : PaymentGateway {
    private val log = LoggerFactory.getLogger(javaClass)

    // 테스트/관찰용 카운터 (보상 경로에서 cancel 이 실제로 호출됐는지 확인)
    val approveCount = AtomicInteger(0)
    val cancelCount = AtomicInteger(0)

    override fun approve(command: PaymentApproveCommand): PaymentApproveResult {
        log.info("[PG] 승인 요청: orderId={}, amount={}", command.orderId, command.amount)
        simulateRtt(APPROVE_RTT_MILLIS)
        approveCount.incrementAndGet()
        val pgTransactionId = "PG-${UUID.randomUUID()}"
        log.info("[PG] 승인 완료: orderId={}, pgTxId={}", command.orderId, pgTransactionId)
        return PaymentApproveResult(pgTransactionId, LocalDateTime.now())
    }

    override fun cancel(pgTransactionId: String) {
        log.info("[PG] 취소(보상) 요청: pgTxId={}", pgTransactionId)
        simulateRtt(CANCEL_RTT_MILLIS)
        cancelCount.incrementAndGet()
        log.info("[PG] 취소(보상) 완료: pgTxId={}", pgTransactionId)
    }

    private fun simulateRtt(millis: Long) {
        try {
            Thread.sleep(millis)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    companion object {
        // RTT 모사값. connection timeout 한도(1분)보다 충분히 짧게 둔다.
        private const val APPROVE_RTT_MILLIS = 800L
        private const val CANCEL_RTT_MILLIS = 500L
    }
}
