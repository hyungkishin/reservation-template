package com.reservation.domain.order

interface StockConfirmHistoryRepository {
    fun save(history: StockConfirmHistory): StockConfirmHistory
}
