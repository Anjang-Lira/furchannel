plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * Wear OS 适配版：兽名片（手表）。
 *
 * 跟手机版是同一个仓库、同一套数据层，但是独立包名 com.lira.furchannel.wear，
 * 所以两个 App 可以同时装在配对的手机上、互不覆盖。
 *
 * 三条硬约束贯穿这个模块：
 * 1. 不碰 WebView —— 手机版靠隐藏 WebView 抓网页版首屏，手表上那是几十兆内存加持续唤醒，
 *    这里只用公开的 JSON 接口（/api/today/feed 匿名可读）。
 * 2. 图一律按像素降采样 —— 手表屏幕 408px，请求 300px 的图就够，别把手机尺寸的原图解码进内存。
 * 3. 不做后台轮询 —— 手表电池只有 300mAh 出头，刷新只发生在你打开页面的那一刻。
 */
android {
    namespace = "com.lira.furchannel.wear"

    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.lira.furchannel.wear"
        // Pixel Watch 2 出厂是 Wear OS 4（API 33），下限放到 30 兼容更多表
        minSdk = 30
        targetSdk = 36
        versionCode = 37
        versionName = "0.9.2-wear"

        val vdpId = System.getenv("VDP_APP_ID") ?: ""
        val vdpSecret = System.getenv("VDP_APP_SECRET") ?: ""
        buildConfigField("String", "VDP_APP_ID", "\"$vdpId\"")
        buildConfigField("String", "VDP_APP_SECRET", "\"$vdpSecret\"")
    }

    signingConfigs {
        // 跟手机版共用同一份 keystore，省一份口令管理；包名不同，天然是两个 App
        create("stable") {
            storeFile = file("../app/keystore/furchannel.jks")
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
            // 之前发的是 assembleDebug 产物：不裁剪、不压缩、还带着 ui-tooling，
            // 42MB 的包里真正跑的逻辑可能只有十分之一。手表是 2 核 + 小内存，
            // debug 版里 Compose 的每个 lambda 都还有额外调试开销，滚动自然发涩。
            // 打开 R8 + 资源裁剪后：包体大幅下降，字节码内联/去虚化也一并生效。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
        // AppScaffold / PagerScaffold / ScreenScaffold / TransformingLazyColumn 这一套
        // 在 1.7.2 里还挂着实验注解，但正是官方文档推荐的写法，全模块统一放行
        optIn.add("androidx.wear.compose.material3.ExperimentalWearComposeMaterial3Api")
        optIn.add("androidx.wear.compose.foundation.ExperimentalWearFoundationApi")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")

    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Wear OS 原生 MD3：AppScaffold / PagerScaffold / ScreenScaffold / TimeText / ScrollIndicator
    // 这一套是官方文档给的骨架层级，自己手搓导航条怎么都不像系统应用
    implementation("androidx.wear.compose:compose-material3:1.7.2")
    implementation("androidx.wear.compose:compose-foundation:1.7.2")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("io.coil-kt:coil-compose:2.7.0")

    // 名片二维码：跟手机版同一套编码，纯本地算，不发请求
    implementation("com.google.zxing:core:3.5.3")
}
