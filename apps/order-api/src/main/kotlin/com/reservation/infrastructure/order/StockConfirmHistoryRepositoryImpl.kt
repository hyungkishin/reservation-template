package com.reservation.infrastructure.order

import com.reservation.domain.order.StockConfirmHistory
import com.reservation.domain.order.StockConfirmHistoryRepository
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Component

interface StockConfirmHistoryJpaRepository : JpaRepository<StockConfirmHistory, Long>

@Component
class StockConfirmHistoryRepositoryImpl(
    private val jpaRepository: StockConfirmHistoryJpaRepository,
) : StockConfirmHistoryRepository {
    override fun save(history: StockConfirmHistory): StockConfirmHistory = jpaRepository.save(history)
}
