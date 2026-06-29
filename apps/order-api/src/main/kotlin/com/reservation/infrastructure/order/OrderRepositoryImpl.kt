package com.reservation.infrastructure.order

import com.reservation.domain.order.Order
import com.reservation.domain.order.OrderRepository
import org.springframework.stereotype.Component

/**
 * 쓰기 어댑터: 주문 저장은 JPA.
 */
@Component
class OrderRepositoryImpl(
    private val orderJpaRepository: OrderJpaRepository,
) : OrderRepository {
    override fun save(order: Order): Order = orderJpaRepository.save(order)
}
