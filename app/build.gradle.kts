import com.android.build.api.artifact.SingleArtifact
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI
import java.security.MessageDigest

// Aplicación Android. Con AGP 9 el soporte de Kotlin viene incluido; solo se añade el compilador de Compose.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.manito"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        applicationId = "dev.manito"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.2.0"
    }

    // Llave de depuración fija del proyecto: el CI firma cada APK igual y se instala encima del anterior sin
    // desinstalar (no hay que volver a activar la accesibilidad). Contraseña pública; no sirve para publicar.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        // Versión para Google Play (T8.6): R8 achica y ofusca el código y quita recursos sin uso. Se firma con la llave
        // de publicación, que no está en el repositorio; el CI compila el AAB sin firmar solo para medirlo.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // El modelo de MediaPipe se guarda sin comprimir para cargarlo directo desde los assets.
    androidResources {
        noCompress += "task"
    }

    testOptions {
        unitTests.all { it.useJUnitPlatform() }
    }

    lint {
        abortOnError = true
        checkDependencies = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(project(":gesture-engine"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.mediapipe.tasks.vision)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Modelo de MediaPipe (design.md §1): se descarga al compilar y se verifica su SHA-256. No se guarda en git.
val gestureModel = layout.projectDirectory.file("src/main/assets/gesture_recognizer.task")
val gestureModelUrl =
    "https://storage.googleapis.com/mediapipe-models/gesture_recognizer/gesture_recognizer/float16/1/gesture_recognizer.task"
val gestureModelSha256 = "97952348cf6a6a4915c2ea1496b4b37ebabc50cbbf80571435643c455f2b0482"

val downloadGestureModel by tasks.registering {
    description = "Descarga el modelo gesture_recognizer.task de MediaPipe a los assets"
    val target = gestureModel.asFile
    outputs.file(target)
    onlyIf { !target.exists() }
    doLast {
        target.parentFile.mkdirs()
        val bytes = URI(gestureModelUrl).toURL().openStream().use { it.readBytes() }
        val actual = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(actual == gestureModelSha256) { "El modelo descargado no coincide con su SHA-256 (llegó $actual)" }
        target.writeBytes(bytes)
    }
}

tasks.named("preBuild") { dependsOn(downloadGestureModel) }

/**
 * Falla si el manifiesto final (con el de cada biblioteca ya mezclado) pide acceso a la red: las imágenes nunca salen
 * del teléfono (RNF-1, T8.3). Mira el manifiesto final y no el nuestro, porque una dependencia podría añadirlo.
 */
abstract class VerificarSinInternet : DefaultTask() {
    @get:InputFile
    abstract val manifiesto: RegularFileProperty

    @TaskAction
    fun verificar() {
        val texto = manifiesto.get().asFile.readText()
        val prohibidos = listOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE")
        val encontrados = prohibidos.filter { permiso -> Regex("uses-permission[^>]*\"$permiso\"").containsMatchIn(texto) }
        check(encontrados.isEmpty()) { "El manifiesto final pide permisos de red: ${encontrados.joinToString()}" }
    }
}

androidComponents {
    onVariants { variant ->
        val nombre = "verificarSinInternet" + variant.name.replaceFirstChar { it.uppercase() }
        val tarea =
            tasks.register<VerificarSinInternet>(nombre) {
                description = "Comprueba que el manifiesto final de ${variant.name} no pide internet"
                manifiesto.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            }
        tasks.matching { it.name == "check" }.configureEach { dependsOn(tarea) }
    }
}
