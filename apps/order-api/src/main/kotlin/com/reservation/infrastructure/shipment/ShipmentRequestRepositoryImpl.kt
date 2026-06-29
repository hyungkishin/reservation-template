package com.reservation.infrastructure.shipment

import com.reservation.domain.shipment.ShipmentRequest
import com.reservation.domain.shipment.ShipmentRequestRepository
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Component

interface ShipmentRequestJpaRepository : JpaRepository<ShipmentRequest, Long>

@Component
class ShipmentRequestRepositoryImpl(
    private val jpaRepository: ShipmentRequestJpaRepository,
) : ShipmentRequestRepository {
    override fun save(shipmentRequest: ShipmentRequest): ShipmentRequest = jpaRepository.save(shipmentRequest)
}
