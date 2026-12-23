// Tudo o que o app grava ou lê fora da tela: banco, preferências, backup, agenda, planilha e atualização.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example.financacelular.dados"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // Sem isto a biblioteca assume o compileSdk
    testOptions {
        targetSdk = libs.versions.targetSdk.get().toInt()
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    }
    lint {
        targetSdk = libs.versions.targetSdk.get().toInt()
    }
    // Os schemas exportados do Room (schemas/) chegam ao teste de migração como assets do build debug
    // (o Robolectric lê os assets do app; a release não leva os schemas)
    sourceSets {
        getByName("debug").assets.directories.add("$projectDir/schemas")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    api(project(":dominio"))
    implementation(libs.androidx.core.ktx)
    // As telas não usam o Room, mas o AppDatabase que elas pedem é um RoomDatabase
    api(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    // Autorização da conta Google para o backup no Drive. Sem a parte de tela que ela traz (fragment e loader):
    // o :app declara a mesma biblioteca inteira
    implementation(libs.play.services.auth) {
        exclude(group = "androidx.fragment")
        exclude(group = "androidx.loader")
    }

    testImplementation(testFixtures(project(":dominio")))
    testImplementation(libs.junit)
    // Nos testes JVM o org.json do android.jar é só um stub
    testImplementation(libs.org.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)
}
