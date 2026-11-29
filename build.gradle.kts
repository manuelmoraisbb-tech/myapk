plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mbanimes.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mbanimes.app"
        minSdk = 24
        targetSdk = 36
        // versionCode tem de subir a cada envio para a Play Store: no CI usa o nº da execução.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull()
            ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "1.4.0"
        // Endereço do site (muda aqui se mudares de domínio)
        buildConfigField("String", "SITE_URL", "\"https://mb-animes.ct.ws\"")
        // false = o site usa index.php?r=/rota (sem rewrite, como no InfinityFree); true = URLs bonitos (/catalogo)
        buildConfigField("boolean", "PRETTY_URLS", "false")
        // Versão de teste: ID de demonstração da Start.io (só anúncios de teste, sem receita).
        buildConfigField("String", "STARTAPP_APP_ID", "\"205489527\"")
        buildConfigField("boolean", "ADS_ENABLED", "true")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation("androidx.media3:media3-ui:1.6.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil:2.7.0")
    implementation("com.startapp:inapp-sdk:5.4.0")   // Start.io (anúncios)
}
