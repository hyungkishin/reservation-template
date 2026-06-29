package com.reservation.domain.example

/**
 * 도메인이 소유하는 포트. 구현(JPA 쓰기 + jOOQ 조회)은 infrastructure 에 둔다.
 */
interface ExampleRepository {
    fun save(example: ExampleModel): ExampleModel

    /** jOOQ 조회: 필요한 컬럼만 선택해 매핑한다. */
    fun findNameById(id: Long): String?
}
