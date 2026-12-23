import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Regras de dinheiro, datas, importação e leitura de notificação: Kotlin puro, sem Android.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.android.lint)
    `java-test-fixtures`
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
        // Barra API do Java que não existe no Android mais antigo que o app aceita
        freeCompilerArgs.add("-Xjdk-release=11")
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

val modeloDeExtrato = rootProject.file("app/src/main/assets/ia/extrato/modelo_extrato.json")

tasks.test {
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    inputs.file(modeloDeExtrato).withPathSensitivity(PathSensitivity.NONE)
    systemProperty("modelo.extrato", modeloDeExtrato.path)
}
