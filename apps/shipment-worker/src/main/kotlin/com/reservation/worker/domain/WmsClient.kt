package com.reservation.worker.domain

/**
 * WMS(외부 창고) 포트. MSA 가정상 별도 서비스지만 in-process mock 으로 구현한다.
 */
fun interface WmsClient {
    fun requestShipment(orderId: String, productId: Long, quantity: Int): WmsResult
}

data class WmsResult(
    val wmsShipmentId: String,
)

/**
 * WMS 응답 timeout. **실패가 아니라 "미확정"** 이다 — 출고가 됐는지 안 됐는지 알 수 없다.
 * 따라서 워커는 이를 FAILED 가 아니라 UNKNOWN 으로 남긴다.
 */
class WmsTimeoutException(message: String) : RuntimeException(message)
