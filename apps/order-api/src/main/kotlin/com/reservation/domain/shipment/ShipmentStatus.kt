package com.reservation.domain.shipment

/**
 * 출고 요청 상태. Commit 4 에서는 PENDING 만 기록한다. 나머지 전이는 Commit 5 워커가 담당한다.
 */
enum class ShipmentStatus {
    /** 미전송. 워커가 집어가기 전. */
    PENDING,

    /** 워커가 claim 해서 WMS 전송 중. */
    SENDING,

    /** WMS 전송 성공. */
    SENT,

    /** WMS timeout 등으로 성공/실패가 불확실. 실패가 아니라 "미확정" — 이후 조회/운영 재처리 대상. */
    UNKNOWN,

    /** 명확한 실패. 재시도 가능. */
    FAILED_RETRYABLE,
}
