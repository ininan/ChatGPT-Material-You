plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "io.fj.md3valdi"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.fj.md3valdi"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    // 目标 APK 里的 Valdi 组件类以桩形式参与编译，运行时由 app classloader 提供真实定义
    sourceSets["main"].java.srcDir(rootProject.file("stub/src/main/java"))
}

dependencies {
    compileOnly(files("libs/xposed-api-82.jar"))
    implementation("com.google.android.material:material:1.12.0")
}
