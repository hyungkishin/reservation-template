package com.reservation.infrastructure.example

import com.reservation.domain.example.ExampleModel
import com.reservation.domain.example.ExampleRepository
import com.reservation.jooq.Tables.EXAMPLE
import org.jooq.DSLContext
import org.springframework.stereotype.Component

/**
 * 하이브리드 어댑터: 쓰기는 JPA(JpaRepository), 조회는 jOOQ(DSLContext).
 */
@Component
class ExampleRepositoryImpl(
    private val exampleJpaRepository: ExampleJpaRepository,
    private val dsl: DSLContext,
) : ExampleRepository {

    override fun save(example: ExampleModel): ExampleModel =
        exampleJpaRepository.save(example)

    override fun findNameById(id: Long): String? =
        dsl.select(EXAMPLE.NAME)
            .from(EXAMPLE)
            .where(EXAMPLE.ID.eq(id))
            .and(EXAMPLE.DELETED_AT.isNull)
            .fetchOne(EXAMPLE.NAME)
}
