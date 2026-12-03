import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.samadfood.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.samadfood.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 36
        versionName = "5.4"
    }

    // امضای انتشار: از فایل keystore.properties (روی کامپیوتر) یا متغیرهای محیطی (GitHub Actions) خوانده می‌شود
    val props = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { stream -> this.load(stream) }
    }
    fun cfg(key: String, env: String): String? = props.getProperty(key) ?: System.getenv(env)
    val storePath = cfg("storeFile", "KEYSTORE_FILE")
    signingConfigs {
        if (storePath != null) {
            create("release") {
                storeFile = rootProject.file(storePath)
                storePassword = cfg("storePassword", "KEYSTORE_PASSWORD")
                keyAlias = cfg("keyAlias", "KEY_ALIAS")
                keyPassword = cfg("keyPassword", "KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (storePath != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // بررسی lint هنگام ساخت انتشار فایل‌های اضافه از dl.google.com می‌گیرد (در ایران گاهی باز نمی‌شود)؛ برای ساخت APK لازم نیست
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
