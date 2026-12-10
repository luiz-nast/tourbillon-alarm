plugins {
    id("com.android.library")
}

// O jogo: o núcleo em Kotlin puro (pacote jogo) e a tela (pacote jogo.tela). Ver ARQUITETURA.md
android {
    namespace = "com.implacavel.alarme.jogo"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
