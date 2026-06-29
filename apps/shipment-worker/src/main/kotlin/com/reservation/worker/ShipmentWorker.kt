package com.reservation.worker

import com.reservation.worker.domain.WmsClient
import com.reservation.worker.domain.WmsTimeoutException
import com.reservation.worker.infrastructure.ShipmentClaimRepository
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * Commit 5: 출고 워커. 결제 응답 경로와 분리된 별도 프로세스에서 PENDING 출고 요청을 처리한다.
 *
 *  1) PENDING 조회
 *  2) PENDING -> SENDING 조건부 claim (여러 워커가 동시에 잡아도 하나만 성공)
 *  3) WMS 전송
 *  4) 결과 반영: 성공=SENT, timeout=UNKNOWN(미확정), 그 외 실패=FAILED_RETRYABLE
 */
@Component
class ShipmentWorker(
    private val claimRepository: ShipmentClaimRepository,
    private val wmsClient: WmsClient,
    @Value("\${shipment.worker.batch-size:10}") private val batchSize: Int,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${shipment.worker.poll-delay:1000}")
    fun dispatchPending() {
        val ids = claimRepository.findClaimableIds(batchSize)
        for (id in ids) {
            // claim 에 실패하면(다른 워커가 먼저 잡음) 건너뛴다.
            if (!claimRepository.claim(id)) continue
            dispatchOne(id)
        }
    }

    fun dispatchOne(id: Long) {
        val target = claimRepository.findTarget(id) ?: return
        try {
            val result = wmsClient.requestShipment(target.orderId, target.productId, target.quantity)
            claimRepository.markSent(id, result.wmsShipmentId)
            log.info("[출고] SENT: id={}, wmsShipmentId={}", id, result.wmsShipmentId)
        } catch (e: WmsTimeoutException) {
            // timeout 은 실패가 아니라 미확정. 출고됐는지 알 수 없으므로 UNKNOWN 으로 남긴다.
            claimRepository.markUnknown(id)
            log.warn("[출고] UNKNOWN(timeout): id={} — 재조회/운영 재처리 대상", id, e)
        } catch (e: Exception) {
            claimRepository.markFailedRetryable(id)
            log.error("[출고] FAILED_RETRYABLE: id={}", id, e)
        }
    }
}
