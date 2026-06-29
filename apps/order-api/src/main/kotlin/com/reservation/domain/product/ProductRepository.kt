package com.reservation.domain.product

/**
 * 상품 조회 포트. Commit 1 에서는 재고 확인 + 가격 계산을 위한 요약 조회만 필요하다.
 * 조회는 jOOQ 로 구현한다.
 */
interface ProductRepository {
    fun findSummary(productId: Long): ProductSummary?
}

data class ProductSummary(
    val productId: Long,
    val price: Long,
    val stock: Int,
)
