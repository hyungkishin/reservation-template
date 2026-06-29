import org.springframework.boot.gradle.tasks.bundling.BootJar

plugins {
    id("org.springframework.boot")
}

dependencies {
    // 워커는 DB(jOOQ)만 필요하다. modules:jpa 가 jOOQ 생성 코드 + DSLContext + DataSource 를 공유한다.
    implementation(project(":modules:jpa"))

    testImplementation(testFixtures(project(":modules:jpa")))
}

tasks.named<Jar>("jar") { enabled = false }
tasks.named<BootJar>("bootJar") { enabled = true }
