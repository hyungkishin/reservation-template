import org.jooq.meta.jaxb.Logging

plugins {
    id("org.jooq.jooq-codegen-gradle")
    `java-test-fixtures`
}

val jooqVersion: String by project

dependencies {
    // 영속성: JPA(쓰기) + jOOQ(조회/조건부 update). 두 앱이 공유하므로 api 로 노출한다.
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    api("org.springframework.boot:spring-boot-starter-jooq")

    // 스키마 단일 소스: Flyway 마이그레이션 SQL
    // Boot 4 는 autoconfigure 를 기술별 모듈로 분리했고 Flyway 는 전용 starter 가 없으므로,
    // 오토컨피그 모듈(spring-boot-flyway)을 명시적으로 넣어야 마이그레이션이 실행된다.
    api("org.springframework.boot:spring-boot-flyway")
    api("org.flywaydb:flyway-mysql")

    runtimeOnly("com.mysql:mysql-connector-j")

    // codegen 전용: DB 없이 Flyway SQL(DDL) 파싱으로 jOOQ 코드 생성
    jooqCodegen("org.jooq:jooq-meta-extensions:$jooqVersion")

    // 두 앱의 통합테스트가 공유하는 Testcontainers MySQL 설정 (@ServiceConnection)
    // Testcontainers 2.0 부터 모듈 좌표가 testcontainers-* 로 바뀌었다.
    testFixturesApi("org.springframework.boot:spring-boot-starter-test")
    testFixturesApi("org.springframework.boot:spring-boot-testcontainers")
    testFixturesApi("org.testcontainers:testcontainers-mysql")
    testFixturesApi("org.testcontainers:testcontainers-junit-jupiter")
}

// jOOQ codegen: 마이그레이션 SQL 을 입력으로, DB 연결 없이 Record/Table 만 생성한다.
// - POJO 생성 OFF  (= persistence entity 제외, 매핑은 손으로 쓴 Kotlin DTO 가 담당)
// - 쓰기는 JPA @Entity, 조회/조건부 update 는 여기 생성된 Table/Record 사용
jooq {
    configuration {
        logging = Logging.WARN
        generator {
            database {
                name = "org.jooq.meta.extensions.ddl.DDLDatabase"
                properties {
                    property {
                        key = "scripts"
                        value = "src/main/resources/db/migration/*.sql"
                    }
                    property {
                        // Flyway 버전 순서(V1, V2 ...)대로 DDL 적용
                        key = "sort"
                        value = "flyway"
                    }
                    property {
                        key = "unqualifiedSchema"
                        value = "none"
                    }
                    property {
                        // 소문자 snake_case 스키마. MySQL(Linux)은 테이블명이 대소문자 구분이므로
                        // 생성 식별자를 소문자로 맞춰 Flyway DDL(소문자)과 정확히 일치시킨다.
                        key = "defaultNameCase"
                        value = "lower"
                    }
                }
            }
            generate {
                isPojos = false
                isDaos = false
                isRecords = true
                isJavaTimeTypes = true
                isFluentSetters = true
            }
            target {
                packageName = "com.reservation.jooq"
            }
        }
    }
}

// 생성된 Java 소스를 Kotlin 컴파일 전에 먼저 만들고, 메인 소스셋/컴파일에 연결한다.
val jooqGeneratedDir = layout.buildDirectory.dir("generated-sources/jooq")
sourceSets.named("main") {
    java.srcDir(jooqGeneratedDir)
}
tasks.named("compileKotlin") {
    dependsOn(tasks.named("jooqCodegen"))
}
tasks.named<JavaCompile>("compileJava") {
    dependsOn(tasks.named("jooqCodegen"))
}
