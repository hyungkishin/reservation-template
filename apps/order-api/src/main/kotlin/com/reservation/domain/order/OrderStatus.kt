package com.reservation.domain.order

enum class OrderStatus {
    /** 결제 승인까지 완료된 상태. Commit 1 에서는 이 상태로 바로 저장한다. */
    PAYMENT_COMPLETED,
}
