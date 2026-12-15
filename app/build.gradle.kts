plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

val heartAssetsDir = layout.buildDirectory.dir("generated/heartAssets")

android {
    namespace = "com.unfold.heart"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.unfold.heart"
        minSdk = 35
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters.add("arm64-v8a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        noCompress += listOf("glb", "usdz")
    }
    // 心脏模型和 parts.json 的唯一来源是仓库根目录的 assets/heart/，
    // 构建时只把 App 需要的文件同步进 APK（预览图、HRA 原始文件等不打包）。
    sourceSets["main"].assets.srcDir(heartAssetsDir)
}

val syncHeartAssets by tasks.registering(Sync::class) {
    from(rootProject.file("assets/heart")) {
        include("heart-with-vessels.glb", "parts.json", "ATTRIBUTION.md", "audio/*.wav")
    }
    into(heartAssetsDir.map { it.dir("heart") })
}
tasks.named("preBuild") { dependsOn(syncHeartAssets) }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.design)
    implementation(libs.spatial.ui.sense)
    implementation(libs.spatial.ui.tracking)
    implementation(libs.androidx.ui.tooling)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.ui.tooling.preview)
}

configurations.all {
    resolutionStrategy {
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}
