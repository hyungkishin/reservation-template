package com.reservation.domain.order

import com.reservation.jpa.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table

enum class CompensationStatus {
    /** 보상(PG 취소) 재시도가 필요한 상태. 운영/배치 재처리 대상. */
    PENDING,
    /** 보상 완료. */
    DONE,
}

/**
 * 보상 이력. PG 승인 성공 후 DB 저장이 실패하고, 이어진 PG 취소(보상)마저 실패했을 때 남긴다.
 * "보상도 실패할 수 있으므로 운영 이력 또는 재처리 대상이 필요하다"를 표현하는 테이블.
 */
@Entity
@Table(name = "compensation_log")
class CompensationLog(
    orderId: String,
    pgTransactionId: String?,
    reason: String?,
    status: CompensationStatus,
) : BaseEntity() {
    @Column(name = "order_id", nullable = false)
    var orderId: String = orderId
        protected set

    @Column(name = "pg_transaction_id")
    var pgTransactionId: String? = pgTransactionId
        protected set

    @Column(name = "reason")
    var reason: String? = reason
        protected set

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: CompensationStatus = status
        protected set
}
