package com.reservation.domain.order

import java.time.LocalDateTime

/**
 * PG(외부 결제) 포트. MSA 가정상 별도 서비스지만 in-process mock 으로 구현한다.
 * 이 호출은 네트워크 RTT 를 동반하는 외부 호출이라는 점이 핵심이다.
 */
interface PaymentGateway {
    fun approve(command: PaymentApproveCommand): PaymentApproveResult

    /** 보상: 승인된 결제를 취소한다. 이 호출 자체도 실패할 수 있다. */
    fun cancel(pgTransactionId: String)
}

data class PaymentApproveCommand(
    val orderId: String,
    val amount: Long,
)

data class PaymentApproveResult(
    val pgTransactionId: String,
    val approvedAt: LocalDateTime,
)
