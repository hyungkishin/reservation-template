package com.reservation.domain.order

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * 보상 이력 기록. PG 취소(보상)마저 실패했을 때, 재처리 대상으로 남긴다.
 * 본 트랜잭션(주문 확정)은 이미 롤백된 상태이므로 별도 트랜잭션으로 기록한다.
 */
@Component
class CompensationService(
    private val compensationLogRepository: CompensationLogRepository,
) {
    @Transactional
    fun recordFailedCancel(orderId: String, pgTransactionId: String?, reason: String?) {
        compensationLogRepository.save(
            CompensationLog(
                orderId = orderId,
                pgTransactionId = pgTransactionId,
                reason = reason,
                status = CompensationStatus.PENDING,
            ),
        )
    }
}
