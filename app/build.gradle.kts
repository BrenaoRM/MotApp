plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/**
 * Resolve o versionName no momento do build, em vez de depender de alguém
 * lembrar de editar esse arquivo toda vez que uma release é publicada.
 */
fun resolverVersionName(): String {
    System.getenv("GITHUB_REF_NAME")
        ?.takeIf { it.startsWith("v") && it.getOrNull(1)?.isDigit() == true }
        ?.let { return it.removePrefix("v") }

    System.getenv("APP_VERSION_NAME")
        ?.takeIf { it.isNotBlank() }
        ?.let { return it.removePrefix("v") }

    // Utiliza a API nativa de Providers do Gradle, compatível com o Configuration Cache
    return try {
        val saidaGit = providers.exec {
            commandLine("git", "describe", "--tags", "--abbrev=0")
            isIgnoreExitValue = true
        }.standardOutput.asText.get().trim()

        if (saidaGit.startsWith("v")) {
            saidaGit.removePrefix("v")
        } else {
            "1.0.19-dev"
        }
    } catch (_: Exception) {
        "1.0.19-dev"
    }
}

/** maior*10000 + menor*100 + correção (1.5 -> 10500, 1.0.83 -> 10083). Nunca pode diminuir. */
fun resolverVersionCode(versionName: String): Int {
    val numeros = versionName.substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
    if (numeros.isEmpty()) return 1
    return numeros[0] * 10000 + numeros.getOrElse(1) { 0 } * 100 + numeros.getOrElse(2) { 0 }
}

android {
    namespace = "com.example.financacelular"
    compileSdk = libs.versions.compileSdk.get().toInt()
    // O :app tira os símbolos de depuração do .so do :ia: sem o mesmo NDK, o APK cresce uns 12 MB sem avisar
    ndkVersion = libs.versions.ndk.get()

    // --- CONFIGURAÇÃO DA ASSINATURA OFICIAL ---
    signingConfigs {
        create("release") {
            // Lê as variáveis de ambiente que o GitHub Actions vai injetar
            val storeFileEnv = System.getenv("SIGNING_STORE_FILE")
            if (!storeFileEnv.isNullOrBlank()) {
                storeFile = file(storeFileEnv)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    defaultConfig {
        applicationId = "com.example.financacelular"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionName = resolverVersionName()
        versionCode = resolverVersionCode(versionName!!)

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // O mesmo limite do :ia, para os .so que vierem de outras bibliotecas
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            // --- ATRIBUI A ASSINATURA À RELEASE ---
            signingConfig = signingConfigs.getByName("release")

            // R8: encolhe e otimiza o código; regras para o Drive e o login em proguard-rules.pro
            optimization {
                enable = true
                keepRules {
                    files.add(file("proguard-rules.pro"))
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // .so comprimido dentro do APK: download menor (extraído na instalação)
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // A falha mostra a mensagem do assert no log (no CI não há como abrir o relatório)
            test.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}

dependencies {
    implementation(project(":dominio"))
    implementation(project(":dados"))
    implementation(project(":ia"))
    implementation(project(":design"))

    // Google Sign-In e Play Services
    implementation(libs.play.services.auth)

    // Google API Client para acesso ao Drive AppData
    implementation(libs.google.api.services.drive) {
        exclude(group = "org.apache.httpcomponents")
    }
    implementation(libs.google.api.client.android) {
        exclude(group = "org.apache.httpcomponents")
    }

    // Credential Manager do Android (para Google Sign-In moderno)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.biometric)

    testImplementation(testFixtures(project(":dominio")))
    testImplementation(libs.junit)
    // Nos testes JVM o org.json do android.jar é só um stub
    testImplementation(libs.org.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.espresso.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}