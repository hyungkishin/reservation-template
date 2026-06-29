package com.reservation.interfaces.api.order

import com.reservation.application.order.OrderFacade
import com.reservation.interfaces.api.ApiResponse
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Commit 2: 컨트롤러 → OrderFacade(트랜잭션 없음) → OrderConfirmTxService(짧은 트랜잭션).
 */
@RestController
@RequestMapping("/api/v1/orders")
class OrderV1Controller(
    private val orderFacade: OrderFacade,
) {
    @PostMapping
    fun placeOrder(
        @Valid @RequestBody request: OrderV1Dto.PlaceOrderRequest,
    ): ApiResponse<OrderV1Dto.OrderResponse> =
        orderFacade.placeOrder(request.toCommand())
            .let { OrderV1Dto.OrderResponse.from(it) }
            .let { ApiResponse.success(it) }
}
