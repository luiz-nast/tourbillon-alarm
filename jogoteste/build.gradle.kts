plugins {
    id("com.android.application")
}

// Casca de teste do :jogo: applicationId próprio, nunca toca o do alarme
android {
    namespace = "com.implacavel.jogoteste"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.implacavel.jogoteste"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":jogo"))
}
