package com.reservation.domain.order

interface CompensationLogRepository {
    fun save(log: CompensationLog): CompensationLog
}
