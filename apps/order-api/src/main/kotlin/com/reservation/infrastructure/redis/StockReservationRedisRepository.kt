package com.reservation.infrastructure.redis

import com.reservation.domain.order.ReservationResult
import com.reservation.domain.order.StockReservationService
import com.reservation.support.error.CoreException
import com.reservation.support.error.ErrorType
import org.springframework.core.io.ClassPathResource
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Component

/**
 * Redis 재고 선점 어댑터. Lua 스크립트로 "재고 확인 + 차감"을 원자적으로 처리한다.
 * - stock:{productId}        재고 카운터
 * - reservation:{orderId}    선점 마킹(멱등 키) + TTL(결제 이탈/장애 시 자동 회수)
 */
@Component
class StockReservationRedisRepository(
    private val redis: StringRedisTemplate,
) : StockReservationService {

    private val reserveScript: RedisScript<Long> =
        RedisScript.of(ClassPathResource("redis/reserve_stock.lua"), Long::class.javaObjectType)
    private val releaseScript: RedisScript<Long> =
        RedisScript.of(ClassPathResource("redis/release_stock.lua"), Long::class.javaObjectType)

    override fun reserve(productId: Long, orderId: String, quantity: Int, initialStock: Int): ReservationResult {
        val keys = listOf(stockKey(productId), reservationKey(orderId))
        val code = redis.execute(
            reserveScript,
            keys,
            quantity.toString(),
            TTL_SECONDS.toString(),
            initialStock.toString(),
        )
        return when (code) {
            1L -> ReservationResult.RESERVED
            2L -> ReservationResult.ALREADY_RESERVED
            -1L -> ReservationResult.OUT_OF_STOCK
            else -> throw CoreException(ErrorType.INTERNAL_ERROR, "예상치 못한 선점 결과 코드: $code")
        }
    }

    override fun release(productId: Long, orderId: String) {
        redis.execute(releaseScript, listOf(stockKey(productId), reservationKey(orderId)))
    }

    private fun stockKey(productId: Long) = "stock:$productId"
    private fun reservationKey(orderId: String) = "reservation:$orderId"

    companion object {
        // 선점 TTL. 결제 이탈/서버 장애 시 이 시간이 지나면 자동으로 회수된다.
        private const val TTL_SECONDS = 300L
    }
}
