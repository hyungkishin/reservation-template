rootProject.name = "reservation-template"

pluginManagement {
    val kotlinVersion: String by settings
    val springBootVersion: String by settings
    val springDependencyManagementVersion: String by settings
    val jooqVersion: String by settings

    repositories {
        gradlePluginPortal()
        mavenCentral()
    }

    resolutionStrategy {
        eachPlugin {
            when (requested.id.id) {
                "org.jetbrains.kotlin.jvm",
                "org.jetbrains.kotlin.plugin.spring",
                "org.jetbrains.kotlin.plugin.jpa",
                -> useVersion(kotlinVersion)
                "org.springframework.boot" -> useVersion(springBootVersion)
                "io.spring.dependency-management" -> useVersion(springDependencyManagementVersion)
                "org.jooq.jooq-codegen-gradle" -> useVersion(jooqVersion)
            }
        }
    }
}

include(
    ":apps:order-api",
    ":apps:shipment-worker",
    ":modules:jpa",
    ":modules:redis",
)
