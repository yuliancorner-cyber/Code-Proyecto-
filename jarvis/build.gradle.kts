// Archivo de compilacion del modulo "jarvis": la app JARVIS (asistente personal).
// Es una app INDEPENDIENTE de FocusZone: otro identificador, otros datos.

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.jarvis.app"
    compileSdk = 35

    defaultConfig {
        // "Matricula" de la app en el celular. Distinta de la de FocusZone,
        // asi que las dos conviven sin problema.
        applicationId = "com.jarvis.app"
        minSdk = 26
        targetSdk = 35

        // versionCode DEBE subir en cada APK que instales encima de otro.
        versionCode = 11
        versionName = "0.8.1"

        manifestPlaceholders["appName"] = "JARVIS"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Solo celulares de 64 bits ARM (casi todos, incluido tu Xiaomi): las
        // librerias nativas de voz e IA ocupan mucho por cada arquitectura.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        // Version final firmada, para usar a diario (igual que en FocusZone).
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        // Version de pruebas que instala Android Studio con Run: una app aparte
        // ("JARVIS Dev") para no pisar los datos de la version final.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
            manifestPlaceholders["appName"] = "JARVIS Dev"
        }
    }

    lint {
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }


    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            // Las pruebas con Robolectric necesitan los recursos (iconos, textos).
            isIncludeAndroidResources = true
            all {
                // Por defecto las pruebas de pantallas solo comprueban que todo
                // se dibuja. Con  -Pscreenshots  ademas guardan las imagenes en
                // jarvis/build/screenshots (ver README).
                it.systemProperty("roborazzi.test.record", providers.gradleProperty("screenshots").isPresent)
                it.maxHeapSize = "2g"
                // Ruta de un modelo .litertlm para probar la IA del celular en el PC
                // (opcional, ver LocalAiTest).
                it.systemProperty("jarvis.aiModel", providers.gradleProperty("aiModel").getOrElse(""))
                // LiteRT-LM de escritorio necesita Java 25: -PaiJava=/ruta/al/jdk-25
                providers.gradleProperty("aiJava").orNull?.let { home -> it.executable = "$home/bin/java" }
            }
        }
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // "Hey Jarvis": modelos de deteccion de la palabra de activacion.
    implementation(libs.onnxruntime.android)
    // IA dentro del celular (gratis y sin internet): modelos .litertlm.
    implementation(libs.litertlm.android)
    constraints {
        // LiteRT-LM trae lifecycle 2.10, que a su vez sube Compose runtime a 1.9.
        // Se fija aqui para que la app y las pruebas del PC usen las mismas
        // versiones (las pruebas no cargan LiteRT-LM para Android).
        implementation("androidx.lifecycle:lifecycle-runtime:2.10.0")
    }

    // Base de datos Room: tareas, habitos, rutina y notas.
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    testImplementation(libs.junit)
    // org.json viene dentro de Android, pero las pruebas corren en el PC.
    testImplementation(libs.org.json)
    // Pruebas que necesitan "un Android": base de datos, alarmas y pantallas.
    testImplementation(composeBom)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    // ONNX Runtime de escritorio: las pruebas de "Hey Jarvis" corren en el PC.
    testImplementation(libs.onnxruntime.jvm)
    // LiteRT-LM de escritorio: prueba la IA del celular con un modelo real.
    testImplementation(libs.litertlm.jvm)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.ui.test.junit4)
}

// Version de Java para la que se compila el codigo Kotlin (antes "kotlinOptions").
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

// En las pruebas del PC se usan ONNX Runtime y LiteRT-LM de escritorio en lugar
// de las versiones para Android (traen librerias nativas que solo funcionan en
// el celular).
configurations.configureEach {
    if (name.contains("UnitTest") && name.endsWith("RuntimeClasspath")) {
        exclude(group = "com.microsoft.onnxruntime", module = "onnxruntime-android")
        exclude(group = "com.google.ai.edge.litertlm", module = "litertlm-android")
        exclude(group = "com.google.ai.edge.litert", module = "litert")
        exclude(group = "com.google.ai.edge.litert", module = "litert-gpu")
    }
}
