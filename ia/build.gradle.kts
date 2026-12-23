// IA do app, toda no aparelho: cálculos sobre os lançamentos, conversa e o modelo de linguagem (llama.cpp).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.example.financacelular.ia"
    compileSdk = libs.versions.compileSdk.get().toInt()
    // NDK e CMake do llama.cpp (MotorLlm); o CI instala as mesmas versões
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")

        // Só arm64 (celulares atuais); em outras ABIs o modelo não abre e a IA desliga sozinha
        ndk {
            abiFilters += "arm64-v8a"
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
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // Sem isto a biblioteca assume o compileSdk
    testOptions {
        targetSdk = libs.versions.targetSdk.get().toInt()
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // A falha mostra a mensagem do assert no log (no CI não há como abrir o relatório)
            test.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            // `-Dexportar.fatos=<saida.jsonl>` liga o ExportarFatosParaTreino (dados de treino do LLM)
            // exportar.cenarios=<saida.jsonl> (e exportar.quantos=N): cenários do gerador de conversas
            for (nome in listOf("exportar.fatos", "exportar.cenarios", "exportar.quantos")) {
                providers.systemProperty(nome).orNull?.let { test.systemProperty(nome, it) }
            }
        }
    }
    lint {
        targetSdk = libs.versions.targetSdk.get().toInt()
    }
}

dependencies {
    api(project(":dominio"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)

    testImplementation(testFixtures(project(":dominio")))
    testImplementation(libs.junit)
    // Nos testes JVM o org.json do android.jar é só um stub
    testImplementation(libs.org.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
