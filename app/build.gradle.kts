plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.syncrodrone.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.syncrodrone.app"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = "0.1"
    }

    signingConfigs {
        // Chave de TESTE fixa (só para os APKs de teste): cada APK novo instala
        // por cima do anterior, sem desinstalar. A loja vai usar outra chave.
        getByName("debug") {
            storeFile = file("teste.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            // R8: encolhe e embaralha o código da versão da loja (grátis, do próprio Android)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sem a chave da loja (secrets do GitHub), assina com a de teste para poder instalar e testar
            signingConfig = signingConfigs.findByName("loja") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true // BuildConfig.DEBUG: contas de teste só aparecem no APK de teste
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-splashscreen:1.0.1")
    // Avaliação na Play Store sem sair do app (In-App Review do Google)
    implementation("com.google.android.play:review-ktx:2.0.2")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Testes automáticos das regras (rodam no computador, sem celular)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
