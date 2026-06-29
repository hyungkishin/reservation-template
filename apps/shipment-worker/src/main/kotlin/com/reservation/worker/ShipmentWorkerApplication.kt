package com.reservation.worker

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

/**
 * 출고 워커 앱. 결제 응답 경로(order-api)와 분리된 별도 프로세스로, PENDING 출고 요청을 폴링해 WMS 로 전송한다.
 */
@SpringBootApplication
@EnableScheduling
class ShipmentWorkerApplication

fun main(args: Array<String>) {
    runApplication<ShipmentWorkerApplication>(*args)
}
