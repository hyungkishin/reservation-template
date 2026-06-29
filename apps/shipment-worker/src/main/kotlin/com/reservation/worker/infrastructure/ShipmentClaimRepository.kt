package com.reservation.worker.infrastructure

import com.reservation.jooq.Tables.SHIPMENT_REQUEST
import com.reservation.worker.domain.ShipmentStatus
import org.jooq.DSLContext
import org.springframework.stereotype.Component
import java.time.LocalDateTime

data class ShipmentTarget(
    val id: Long,
    val orderId: String,
    val productId: Long,
    val quantity: Int,
)

/**
 * 출고 요청에 대한 jOOQ 조건부 update(claim)와 상태 전이.
 * 핵심: PENDING -> SENDING 전이를 조건부 update 로 처리해, 여러 워커가 동시에 잡아도 하나만 성공한다.
 */
@Component
class ShipmentClaimRepository(
    private val dsl: DSLContext,
) {
    /** 처리 대상(PENDING) id 목록. */
    fun findClaimableIds(limit: Int): List<Long> =
        dsl.select(SHIPMENT_REQUEST.ID)
            .from(SHIPMENT_REQUEST)
            .where(SHIPMENT_REQUEST.STATUS.eq(ShipmentStatus.PENDING.name))
            .orderBy(SHIPMENT_REQUEST.ID.asc())
            .limit(limit)
            .fetch(SHIPMENT_REQUEST.ID)

    /**
     * PENDING -> SENDING 조건부 claim. 영향 행이 1이면 이 워커가 점유에 성공한 것.
     * 동시에 여러 워커가 같은 행을 claim 해도 update ... where status='PENDING' 이 한 번만 1행을 바꾼다.
     */
    fun claim(id: Long): Boolean {
        val now = LocalDateTime.now()
        val affected = dsl.update(SHIPMENT_REQUEST)
            .set(SHIPMENT_REQUEST.STATUS, ShipmentStatus.SENDING.name)
            .set(SHIPMENT_REQUEST.ATTEMPT_COUNT, SHIPMENT_REQUEST.ATTEMPT_COUNT.plus(1))
            .set(SHIPMENT_REQUEST.LAST_ATTEMPT_AT, now)
            .set(SHIPMENT_REQUEST.UPDATED_AT, now)
            .where(SHIPMENT_REQUEST.ID.eq(id))
            .and(SHIPMENT_REQUEST.STATUS.eq(ShipmentStatus.PENDING.name))
            .execute()
        return affected == 1
    }

    fun findTarget(id: Long): ShipmentTarget? =
        dsl.select(SHIPMENT_REQUEST.ORDER_ID, SHIPMENT_REQUEST.PRODUCT_ID, SHIPMENT_REQUEST.QUANTITY)
            .from(SHIPMENT_REQUEST)
            .where(SHIPMENT_REQUEST.ID.eq(id))
            .fetchOne { r ->
                ShipmentTarget(
                    id = id,
                    orderId = r[SHIPMENT_REQUEST.ORDER_ID],
                    productId = r[SHIPMENT_REQUEST.PRODUCT_ID],
                    quantity = r[SHIPMENT_REQUEST.QUANTITY],
                )
            }

    fun markSent(id: Long, wmsShipmentId: String) {
        val now = LocalDateTime.now()
        dsl.update(SHIPMENT_REQUEST)
            .set(SHIPMENT_REQUEST.STATUS, ShipmentStatus.SENT.name)
            .set(SHIPMENT_REQUEST.WMS_SHIPMENT_ID, wmsShipmentId)
            .set(SHIPMENT_REQUEST.UPDATED_AT, now)
            .where(SHIPMENT_REQUEST.ID.eq(id))
            .execute()
    }

    /** WMS timeout: 실패가 아니라 미확정. 이후 조회/운영 재처리 대상으로 남긴다. */
    fun markUnknown(id: Long) = updateStatus(id, ShipmentStatus.UNKNOWN)

    fun markFailedRetryable(id: Long) = updateStatus(id, ShipmentStatus.FAILED_RETRYABLE)

    private fun updateStatus(id: Long, status: ShipmentStatus) {
        val now = LocalDateTime.now()
        dsl.update(SHIPMENT_REQUEST)
            .set(SHIPMENT_REQUEST.STATUS, status.name)
            .set(SHIPMENT_REQUEST.UPDATED_AT, now)
            .where(SHIPMENT_REQUEST.ID.eq(id))
            .execute()
    }
}
