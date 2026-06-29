import org.springframework.boot.gradle.tasks.bundling.BootJar

plugins {
    id("org.springframework.boot")
}

dependencies {
    implementation(project(":modules:jpa"))
    implementation(project(":modules:redis"))

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    testImplementation(testFixtures(project(":modules:jpa")))
    testImplementation(testFixtures(project(":modules:redis")))
}

// 이 모듈만 실행 가능한 BootJar 를 만든다. (BootJar 는 Jar 의 하위 타입이므로 특정 태스크명으로 지정)
tasks.named<Jar>("jar") { enabled = false }
tasks.named<BootJar>("bootJar") { enabled = true }
