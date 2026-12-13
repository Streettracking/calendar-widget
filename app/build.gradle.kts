plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.calendarwidget"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.calendarwidget"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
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
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

// Приложение работает только на Android Framework, поэтому сборка устойчива
// к версиям зависимостей. JUnit нужен только для тестов разбора фраз.
dependencies {
    testImplementation("junit:junit:4.13.2")
}
