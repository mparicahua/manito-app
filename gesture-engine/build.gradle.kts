import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Motor de gestos: Kotlin/JVM puro, sin dependencias de Android ni de MediaPipe (design.md §3, RNF-11).
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
    alias(libs.plugins.ktlint)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    // Formato JSON de las grabaciones de puntos de la mano (RF-12). Kotlin puro, sin Android.
    implementation(libs.kotlinx.serialization.json)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Cobertura mínima del motor: 80 % de líneas (RNF-12, RNF-13).
kover {
    reports {
        verify {
            rule {
                minBound(80)
            }
        }
    }
}

ktlint {
    version.set(libs.versions.ktlint)
}
