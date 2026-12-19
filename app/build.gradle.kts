plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.lira.furchannel"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.lira.furchannel"
        minSdk = 26
        targetSdk = 36
        versionCode = 9
        versionName = "0.8.0-early"

        // 开放平台凭据：CI 用 Repository secret 注入，绝不写进仓库
        val vdpId = System.getenv("VDP_APP_ID") ?: ""
        val vdpSecret = System.getenv("VDP_APP_SECRET") ?: ""
        buildConfigField("String", "VDP_APP_ID", "\"$vdpId\"")
        buildConfigField("String", "VDP_APP_SECRET", "\"$vdpSecret\"")
    }

    signingConfigs {
        // 固定签名：仓库内的 keystore，保证每次 CI 构建的证书一致，
        // 版本之间可以直接覆盖安装、不丢数据（登录态、收藏、设置都在 prefs 里）。
        create("stable") {
            storeFile = file("keystore/furchannel.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "furchannel2026"
            keyAlias = System.getenv("KEY_ALIAS") ?: "furchannel"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "furchannel2026"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("stable")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("stable")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.2")

    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.webkit:webkit:1.11.0")
    // 原生地图（不需要任何 API Key），用于聚会点位
    implementation("org.osmdroid:osmdroid-android:6.1.18")
}
