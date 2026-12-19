plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 由 GitHub Actions 传入：构建号、版本名、仓库名（用于应用内检查更新）
val vCode = (findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 1
val vName = (findProperty("appVersionName") as String?) ?: "1.0.0"
val ghRepo = (findProperty("ghRepo") as String?) ?: ""

android {
    namespace = "com.example.mediagen"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.mediagen"
        minSdk = 29
        targetSdk = 34
        versionCode = vCode
        versionName = vName
        buildConfigField("String", "GH_REPO", "\"$ghRepo\"")
    }
    buildFeatures { buildConfig = true }

    // 固定签名：保证每次构建的安装包签名一致，才能覆盖安装 / 应用内更新
    signingConfigs {
        create("app") {
            storeFile = file("mediagen.jks")
            storePassword = "mediagen123"
            keyAlias = "mediagen"
            keyPassword = "mediagen123"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("app") }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("app")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
