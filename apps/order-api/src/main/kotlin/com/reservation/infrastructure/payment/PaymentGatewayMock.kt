package com.reservation.infrastructure.payment

import com.reservation.domain.order.PaymentApproveCommand
import com.reservation.domain.order.PaymentApproveResult
import com.reservation.domain.order.PaymentGateway
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.util.UUID

/**
 * PG 결제 승인 mock. MSA 의 외부 PG 서비스를 별도 인스턴스 없이 in-process 로 흉내낸다.
 *
 * 핵심: approve 는 외부 네트워크 RTT 를 동반한다. 여기서는 sleep 으로 그 RTT 를 모사한다.
 * Commit 1 에서는 이 호출이 @Transactional 안에 있으므로, 이 sleep 시간만큼 DB 커넥션을 점유한다.
 */
@Component
class PaymentGatewayMock : PaymentGateway {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun approve(command: PaymentApproveCommand): PaymentApproveResult {
        log.info("[PG] 승인 요청: orderId={}, amount={}", command.orderId, command.amount)
        simulateRtt(APPROVE_RTT_MILLIS)
        val pgTransactionId = "PG-${UUID.randomUUID()}"
        log.info("[PG] 승인 완료: orderId={}, pgTxId={}", command.orderId, pgTransactionId)
        return PaymentApproveResult(pgTransactionId, LocalDateTime.now())
    }

    private fun simulateRtt(millis: Long) {
        try {
            Thread.sleep(millis)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    companion object {
        // 결제 RTT 모사값. connection timeout 한도(1분)보다 충분히 짧게 둔다.
        private const val APPROVE_RTT_MILLIS = 800L
    }
}
