package com.reservation.jpa.testcontainers

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.containers.MySQLContainer
import org.testcontainers.utility.DockerImageName

/**
 * 통합테스트용 MySQL 8.0 컨테이너. @ServiceConnection 으로 datasource 가 자동 연결되고,
 * 그 위에서 Flyway 마이그레이션 → Hibernate validate 가 순서대로 실행된다.
 * 두 앱(order-api, shipment-worker)이 testFixtures 로 공유한다.
 */
@TestConfiguration(proxyBeanMethods = false)
class MySqlTestContainerConfig {
    @Bean
    @ServiceConnection
    fun mySqlContainer(): MySQLContainer<*> =
        MySQLContainer(DockerImageName.parse("mysql:8.0"))
            .withReuse(true)
}
