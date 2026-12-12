// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
import java.util.Properties

plugins {
    id("com.android.application")
}

// A chave de assinatura, descrita no keystore.properties da raiz do projeto.
// Sem esse arquivo, a versao de lancamento sai sem assinatura.
val chave = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { arquivo ->
    Properties().apply { arquivo.inputStream().use { load(it) } }
}

android {
    namespace = "io.github.lucasantoniocwb.vozliane"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "io.github.lucasantoniocwb.vozliane"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        // As quatro arquiteturas num pacote unico: o aplicativo instala tambem em
        // aparelhos de 32 bits.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86") }

        externalNativeBuild {
            cmake { arguments += "-DANDROID_STL=none" }   // a ponte JNI e' C puro
        }
    }

    signingConfigs {
        if (chave != null) {
            create("release") {
                storeFile = rootProject.file(chave.getProperty("storeFile"))
                storePassword = chave.getProperty("storePassword")
                keyAlias = chave.getProperty("keyAlias")
                keyPassword = chave.getProperty("keyPassword")
                enableV1Signing = false
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.1.2"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (chave != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    // A base de difones vai SEM COMPRESSAO, para ser mapeada em memoria direto de
    // dentro do instalador (ver MotorLiane). Sao dados de audio, quase
    // incompressiveis: comprimida, economizaria pouco e exigiria uma copia.
    androidResources {
        noCompress += "br4"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs { useLegacyPackaging = false }
        resources {
            excludes += setOf("kotlin/**", "META-INF/*.kotlin_module", "META-INF/*.version", "DebugProbesKt.bin")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}
