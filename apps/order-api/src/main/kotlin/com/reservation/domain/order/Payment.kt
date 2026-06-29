package com.reservation.domain.order

import com.reservation.jpa.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.time.LocalDateTime

@Entity
@Table(name = "payment")
class Payment(
    orderId: String,
    pgTransactionId: String?,
    amount: Long,
    status: PaymentStatus,
    approvedAt: LocalDateTime?,
) : BaseEntity() {
    @Column(name = "order_id", nullable = false, unique = true)
    var orderId: String = orderId
        protected set

    @Column(name = "pg_transaction_id")
    var pgTransactionId: String? = pgTransactionId
        protected set

    @Column(name = "amount", nullable = false)
    var amount: Long = amount
        protected set

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: PaymentStatus = status
        protected set

    @Column(name = "approved_at")
    var approvedAt: LocalDateTime? = approvedAt
        protected set
}
