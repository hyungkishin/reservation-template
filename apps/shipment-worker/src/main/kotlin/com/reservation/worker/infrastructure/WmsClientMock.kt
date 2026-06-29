package com.reservation.worker.infrastructure

import com.reservation.worker.domain.WmsClient
import com.reservation.worker.domain.WmsResult
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * WMS 출고 mock. 외부 WMS 서비스를 in-process 로 흉내낸다(RTT 모사, 기본 성공).
 * timeout/실패 시나리오는 통합테스트에서 별도 fake 로 주입한다.
 */
@Component
class WmsClientMock : WmsClient {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun requestShipment(orderId: String, productId: Long, quantity: Int): WmsResult {
        log.info("[WMS] 출고 요청: orderId={}, productId={}, qty={}", orderId, productId, quantity)
        simulateRtt(WMS_RTT_MILLIS)
        val wmsShipmentId = "WMS-${UUID.randomUUID()}"
        log.info("[WMS] 출고 접수: orderId={}, wmsShipmentId={}", orderId, wmsShipmentId)
        return WmsResult(wmsShipmentId)
    }

    private fun simulateRtt(millis: Long) {
        try {
            Thread.sleep(millis)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    companion object {
        private const val WMS_RTT_MILLIS = 300L
    }
}
