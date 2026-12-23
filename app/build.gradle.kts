plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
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
    // NDK e CMake do llama.cpp (MotorLlm); o CI instala as mesmas versões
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

        // ONNX Runtime só no arm64 (celulares atuais); em outras ABIs o modelo não abre e a IA desliga sozinha
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        // llama.cpp estático dentro de libmotor_llm.so (ver src/main/cpp/CMakeLists.txt)
        externalNativeBuild {
            cmake {
                arguments += listOf("-DGGML_OPENMP=OFF", "-DLLAMA_CURL=OFF", "-DBUILD_SHARED_LIBS=OFF")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = libs.versions.cmake.get()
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
    // .so comprimido dentro do APK: o ONNX Runtime cai de ~33 MB para ~12 MB no download (extraído na instalação)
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
            // `-Dexportar.fatos=<saida.jsonl>` liga o ExportarFatosParaTreino (dados de treino do LLM)
            providers.systemProperty("exportar.fatos").orNull?.let { test.systemProperty("exportar.fatos", it) }
            // exportar.cenarios=<saida.jsonl> (e exportar.quantos=N): cenários do gerador de conversas
            for (nome in listOf("exportar.cenarios", "exportar.quantos")) {
                providers.systemProperty(nome).orNull?.let { test.systemProperty(nome, it) }
            }
        }
    }
    // Os schemas exportados do Room (schemas/) chegam ao teste de migração como assets do build debug
    // (o Robolectric lê os assets do app; a release não leva os schemas)
    sourceSets {
        getByName("debug").assets.directories.add("$projectDir/schemas")
        // Arquivos de exemplo dos testes também visíveis nos testes no aparelho
        getByName("androidTest").resources.directories.add("$projectDir/src/test/resources")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":dominio"))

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
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material.icons)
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