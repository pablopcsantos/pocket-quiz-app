plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "br.com.pocketquiz"
    compileSdk = 35
    defaultConfig {
        applicationId = "br.com.pocketquiz"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.1.2"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Keep separate signing certificates for test (debug) and distribution (release) APKs.
    // Never commit any keystore or password to the repository.
    val stableKeystorePath = System.getenv("ANDROID_STABLE_KEYSTORE_PATH")
    val releaseKeystorePath = System.getenv("ANDROID_RELEASE_KEYSTORE_PATH")
    signingConfigs {
        if (!stableKeystorePath.isNullOrBlank()) {
            create("stableTest") {
                val keystoreFile = file(stableKeystorePath)
                require(keystoreFile.isFile) {
                    "ANDROID_STABLE_KEYSTORE_PATH does not point to a file: $stableKeystorePath"
                }
                storeFile = keystoreFile
                storePassword = requireNotNull(System.getenv("ANDROID_STABLE_KEYSTORE_PASSWORD")) {
                    "ANDROID_STABLE_KEYSTORE_PASSWORD missing"
                }
                keyAlias = requireNotNull(System.getenv("ANDROID_STABLE_KEY_ALIAS")) {
                    "ANDROID_STABLE_KEY_ALIAS missing"
                }
                keyPassword = requireNotNull(System.getenv("ANDROID_STABLE_KEY_PASSWORD")) {
                    "ANDROID_STABLE_KEY_PASSWORD missing"
                }
            }
        }
        if (!releaseKeystorePath.isNullOrBlank()) {
            create("release") {
                val keystoreFile = file(releaseKeystorePath)
                require(keystoreFile.isFile) {
                    "ANDROID_RELEASE_KEYSTORE_PATH does not point to a file: $releaseKeystorePath"
                }
                storeFile = keystoreFile
                storePassword = requireNotNull(System.getenv("ANDROID_RELEASE_KEYSTORE_PASSWORD")) {
                    "ANDROID_RELEASE_KEYSTORE_PASSWORD missing"
                }
                keyAlias = requireNotNull(System.getenv("ANDROID_RELEASE_KEY_ALIAS")) {
                    "ANDROID_RELEASE_KEY_ALIAS missing"
                }
                keyPassword = requireNotNull(System.getenv("ANDROID_RELEASE_KEY_PASSWORD")) {
                    "ANDROID_RELEASE_KEY_PASSWORD missing"
                }
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (!stableKeystorePath.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("stableTest")
            }
        }
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = false
            if (!releaseKeystorePath.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    sourceSets {
        getByName("main") {
            // Inclui a pasta public/assets/aistudio nos assets empacotados no APK
            // para disponibilizar o banco de questões de exemplo (HRPP-2024_e074d6e6.json)
            // sem duplicar o arquivo no repositório.
            assets.srcDirs("src/main/assets", "../public/assets/aistudio")
        }
    }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
