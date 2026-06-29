package com.reservation.interfaces.api.order

import com.reservation.domain.order.OrderService
import com.reservation.interfaces.api.ApiResponse
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Commit 1: 컨트롤러가 OrderService(@Transactional) 를 직접 호출한다.
 * Commit 2 에서 OrderFacade(트랜잭션 없음)가 이 자리를 대신한다.
 */
@RestController
@RequestMapping("/api/v1/orders")
class OrderV1Controller(
    private val orderService: OrderService,
) {
    @PostMapping
    fun placeOrder(
        @Valid @RequestBody request: OrderV1Dto.PlaceOrderRequest,
    ): ApiResponse<OrderV1Dto.OrderResponse> =
        orderService.placeOrder(request.toCommand())
            .let { OrderV1Dto.OrderResponse.from(it) }
            .let { ApiResponse.success(it) }
}
