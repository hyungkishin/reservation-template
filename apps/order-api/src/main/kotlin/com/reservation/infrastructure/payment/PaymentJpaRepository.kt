package com.reservation.infrastructure.payment

import com.reservation.domain.order.Payment
import org.springframework.data.jpa.repository.JpaRepository

interface PaymentJpaRepository : JpaRepository<Payment, Long>
