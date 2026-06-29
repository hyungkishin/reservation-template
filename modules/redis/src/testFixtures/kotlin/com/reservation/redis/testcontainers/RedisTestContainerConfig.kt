package com.reservation.redis.testcontainers

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.containers.GenericContainer
import org.testcontainers.utility.DockerImageName

/**
 * 통합테스트용 Redis 7 컨테이너. @ServiceConnection(name = "redis") 로 spring.data.redis.* 가 자동 연결된다.
 */
@TestConfiguration(proxyBeanMethods = false)
class RedisTestContainerConfig {
    @Bean
    @ServiceConnection(name = "redis")
    fun redisContainer(): GenericContainer<*> =
        GenericContainer(DockerImageName.parse("redis:7"))
            .withExposedPorts(6379)
}
