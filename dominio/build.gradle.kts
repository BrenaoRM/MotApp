import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Regras de dinheiro, datas, importação e leitura de notificação: Kotlin puro, sem Android.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.android.lint)
    `java-test-fixtures`
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
        // Barra API do Java que o Android 8 não tem: a partir do Java 9 quase nada existe lá, e o lint não olha este módulo
        freeCompilerArgs.add("-Xjdk-release=8")
    }
}

dependencies {
    // As entidades levam as anotações do Room; o banco em si fica em :dados
    api(libs.androidx.room.common)
    // No aparelho quem fornece o org.json é o Android
    compileOnly(libs.org.json)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}

val modeloDeExtrato = rootProject.file("dados/src/main/assets/ia/extrato/modelo_extrato.json")

tasks.test {
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    inputs.file(modeloDeExtrato).withPathSensitivity(PathSensitivity.NONE)
    systemProperty("modelo.extrato", modeloDeExtrato.path)
}
