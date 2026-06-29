package com.reservation.infrastructure.order

import com.reservation.domain.order.CompensationLog
import com.reservation.domain.order.CompensationLogRepository
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Component

interface CompensationLogJpaRepository : JpaRepository<CompensationLog, Long>

@Component
class CompensationLogRepositoryImpl(
    private val jpaRepository: CompensationLogJpaRepository,
) : CompensationLogRepository {
    override fun save(log: CompensationLog): CompensationLog = jpaRepository.save(log)
}
