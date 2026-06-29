package com.reservation.infrastructure.product

import com.reservation.domain.product.ProductRepository
import com.reservation.domain.product.ProductSummary
import com.reservation.jooq.Tables.PRODUCT
import org.jooq.DSLContext
import org.springframework.stereotype.Component

/**
 * 조회 어댑터: 필요한 컬럼만 선택해 ProductSummary 로 매핑 (jOOQ).
 */
@Component
class ProductRepositoryImpl(
    private val dsl: DSLContext,
) : ProductRepository {
    override fun findSummary(productId: Long): ProductSummary? =
        dsl.select(PRODUCT.ID, PRODUCT.PRICE, PRODUCT.STOCK)
            .from(PRODUCT)
            .where(PRODUCT.ID.eq(productId))
            .and(PRODUCT.DELETED_AT.isNull)
            .fetchOne { r -> ProductSummary(r[PRODUCT.ID], r[PRODUCT.PRICE], r[PRODUCT.STOCK]) }
}
