package com.reservation.application.example

import com.reservation.domain.example.ExampleService
import org.springframework.stereotype.Component

/**
 * Facade: 트랜잭션 없음. 유스케이스 조합 + 표현 계층용 DTO 경계.
 * (주문 흐름에서 이 자리가 OrderFacade 의 조율 책임을 맡게 된다.)
 */
@Component
class ExampleFacade(
    private val exampleService: ExampleService,
) {
    fun create(name: String, description: String): ExampleResult =
        ExampleResult.from(exampleService.create(name, description))

    fun getName(id: Long): String = exampleService.getName(id)
}
