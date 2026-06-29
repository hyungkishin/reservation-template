package com.reservation.domain.shipment

interface ShipmentRequestRepository {
    fun save(shipmentRequest: ShipmentRequest): ShipmentRequest
}
