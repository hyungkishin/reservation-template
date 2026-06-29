package com.reservation.domain.order

interface PaymentRepository {
    fun save(payment: Payment): Payment
}
