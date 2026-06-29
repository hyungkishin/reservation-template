plugins {
    `java-test-fixtures`
}

dependencies {
    api("org.springframework.boot:spring-boot-starter-data-redis")

    // 통합테스트가 공유하는 Testcontainers Redis 설정 (@ServiceConnection)
    testFixturesApi("org.springframework.boot:spring-boot-starter-test")
    testFixturesApi("org.springframework.boot:spring-boot-testcontainers")
    testFixturesApi("org.testcontainers:testcontainers")
    testFixturesApi("org.testcontainers:testcontainers-junit-jupiter")
}
