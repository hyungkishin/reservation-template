package com.reservation.example

import com.reservation.application.example.ExampleFacade
import com.reservation.jpa.testcontainers.MySqlTestContainerConfig
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

/**
 * Commit 0 파이프라인 검증: Testcontainers MySQL 위에서 Flyway → Hibernate validate → JPA 쓰기 → jOOQ 조회까지 동작.
 */
@SpringBootTest
@Import(MySqlTestContainerConfig::class)
class ExampleIntegrationTest(
    @Autowired private val exampleFacade: ExampleFacade,
) {
    @Test
    fun `JPA로 저장하고 jOOQ로 조회한다`() {
        val created = exampleFacade.create("한정판 굿즈", "선착순 100개")

        val name = exampleFacade.getName(created.id)

        assertThat(name).isEqualTo("한정판 굿즈")
    }
}
