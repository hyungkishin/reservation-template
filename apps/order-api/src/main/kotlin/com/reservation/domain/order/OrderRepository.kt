package com.reservation.domain.order

interface OrderRepository {
    fun save(order: Order): Order
}
