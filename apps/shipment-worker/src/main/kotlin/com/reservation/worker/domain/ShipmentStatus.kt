package com.reservation.worker.domain

/**
 * 출고 상태(워커 관점). order-api 와 별도 서비스이므로 자체 정의한다(값은 같은 문자열을 공유).
 */
enum class ShipmentStatus {
    PENDING,
    SENDING,
    SENT,
    UNKNOWN,
    FAILED_RETRYABLE,
}
