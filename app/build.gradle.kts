plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val vc = (project.findProperty("vc") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "com.tiendita.iptv"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.tiendita.iptv"
        minSdk = 21
        targetSdk = 34
        versionCode = vc
        versionName = "1.0." + vc
    }

    signingConfigs {
        create("release") {
            storeFile = file("clave.jks")
            storePassword = "tiendita2026"
            keyAlias = "tiendita"
            keyPassword = "tiendita2026"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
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
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
}
