package com.reservation.domain.order

/**
 * 재고 선점 포트. DB 트랜잭션 "밖"에서, 원자적으로 재고를 선점/복구한다.
 * 구현은 Redis Lua 스크립트(infra)로 한다.
 */
interface StockReservationService {
    /**
     * 재고를 원자적으로 선점한다.
     * @param initialStock stock 키가 아직 없을 때 DB 재고로 1회 초기화하기 위한 값
     */
    fun reserve(productId: Long, orderId: String, quantity: Int, initialStock: Int): ReservationResult

    /** 선점을 복구(반환)한다. 멱등 — 이미 만료/복구됐어도 안전하다. */
    fun release(productId: Long, orderId: String)
}

enum class ReservationResult {
    /** 선점 성공. */
    RESERVED,

    /** 같은 orderId 가 이미 선점함(멱등 경로). */
    ALREADY_RESERVED,

    /** 재고 부족. */
    OUT_OF_STOCK,
}
