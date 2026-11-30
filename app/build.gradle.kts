import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Assinatura de release: lê keystore.properties (local) ou variáveis de ambiente (GitHub Actions).
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun secret(prop: String, env: String): String? =
    (keystoreProps.getProperty(prop) ?: System.getenv(env))?.takeIf { it.isNotBlank() }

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
        // Anúncios Start.io. ID do portal.start.io: variável STARTAPP_APP_ID (GitHub Actions) ou startappAppId em keystore.properties.
        // Sem ID usa o ID de DEMONSTRAÇÃO da Start.io (só anúncios de teste). ADS_ENABLED=false gera um app sem anúncios.
        val startappId = secret("startappAppId", "STARTAPP_APP_ID")
            ?: (project.findProperty("startappAppId") as String?)?.trim()?.takeIf { it.isNotEmpty() }   // gradle.properties (não é segredo)
            ?: "205489527"
        buildConfigField("String", "STARTAPP_APP_ID", "\"$startappId\"")
        buildConfigField("boolean", "ADS_ENABLED", (secret("adsEnabled", "ADS_ENABLED") != "false").toString())
        // true = anúncios de TESTE da Start.io (build de teste ou debug). Na release oficial é false.
        buildConfigField("boolean", "TEST_ADS", (System.getenv("TEST_BUILD") == "true").toString())
    }

    signingConfigs {
        create("release") {
            val path = secret("storeFile", "KEYSTORE_FILE")
            if (path != null) {
                storeFile = rootProject.file(path)
                storePassword = secret("storePassword", "KEYSTORE_PASSWORD")
                keyAlias = secret("keyAlias", "KEY_ALIAS")
                keyPassword = secret("keyPassword", "KEY_PASSWORD")
            }
        }
        // Chave só para builds de TESTE (sem secrets): está no repositório, qualquer pessoa a tem. NUNCA para publicar.
        create("teste") {
            storeFile = rootProject.file("teste-assinatura.keystore")
            storePassword = "android"
            keyAlias = "mbteste"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            buildConfigField("boolean", "TEST_ADS", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (secret("storeFile", "KEYSTORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("release")
            } else if (System.getenv("TEST_BUILD") == "true") {
                // build de teste: R8 ligado como na versão final, mas chave de teste e outro nome de pacote (instala ao lado do app real)
                signingConfig = signingConfigs.getByName("teste")
                applicationIdSuffix = ".teste"
                versionNameSuffix = "-teste"
            }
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
