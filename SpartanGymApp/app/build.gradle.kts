plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.saasgym.app"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.saasgym.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // ID del cliente OAuth «Web» de Google Cloud (el mismo GOOGLE_CLIENT_ID de la API).
        // Vacío: el botón «Continuar con Google» no aparece. Se pasa con
        // -PSAASGYM_GOOGLE_WEB_CLIENT_ID=… o en gradle.properties.
        val googleWebClientId = project.findProperty("SAASGYM_GOOGLE_WEB_CLIENT_ID") as String? ?: ""
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${googleWebClientId}\"")
    }

    buildTypes {
        debug {
            val debugApiBaseUrl = project.findProperty("SAASGYM_API_BASE_URL_DEBUG") as String?
                ?: "http://10.0.2.2:8080/"
            buildConfigField("String", "API_BASE_URL", "\"${debugApiBaseUrl}\"")
        }
        release {
            isMinifyEnabled = false
            val releaseApiBaseUrl = project.findProperty("SAASGYM_API_BASE_URL_RELEASE") as String?
                ?: "https://spartangym-api.onrender.com/"
            buildConfigField("String", "API_BASE_URL", "\"${releaseApiBaseUrl}\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Las pruebas de pantalla en la JVM necesitan los recursos y el manifiesto de la app.
    testOptions { unitTests.isIncludeAndroidResources = true }
}

// El esquema de cada versión de la base local se guarda en el repositorio: con él se prueban las migraciones.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // 1. BOM de Jetpack Compose (Version Catalog)
    implementation(platform(libs.androidx.compose.bom))

    // 2. Dependencias de UI y Material 3 originales
    implementation(libs.androidx.activity.compose)
    implementation("androidx.biometric:biometric:1.1.0")
    // Entrar con la cuenta de Google del teléfono (Credential Manager).
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // 3. ESTA ES LA DEPENDENCIA EXTRA PARA LOS ICONOS
    implementation("androidx.compose.material:material-icons-extended")

    // 4. LIBRERÍAS PARA CONECTAR CON LA API (Retrofit y Gson)
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")

    // 5. LIBRERÍAS PARA ARQUITECTURA MVVM
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.6.2")

    // 6. DATASTORE (Para guardar el Token JWT en el teléfono)

    // 7. BASE LOCAL (Room) Y SUBIDA EN SEGUNDO PLANO (WorkManager)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
