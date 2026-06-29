package com.reservation.interfaces.api.order

import com.reservation.domain.order.OrderStatus
import com.reservation.domain.order.PlaceOrderCommand
import com.reservation.domain.order.PlaceOrderResult
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank

class OrderV1Dto {
    data class PlaceOrderRequest(
        @field:NotBlank val orderId: String,
        @field:Min(1) val productId: Long,
        @field:Min(1) val quantity: Int,
    ) {
        fun toCommand() = PlaceOrderCommand(orderId, productId, quantity)
    }

    data class OrderResponse(
        val orderId: String,
        val status: OrderStatus,
        val pgTransactionId: String,
        val amount: Long,
    ) {
        companion object {
            fun from(result: PlaceOrderResult) =
                OrderResponse(result.orderId, result.status, result.pgTransactionId, result.amount)
        }
    }
}
