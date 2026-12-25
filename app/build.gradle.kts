plugins { id("com.android.application") }

android {
    namespace = "br.com.safira"
    compileSdk { version = release(36) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "br.com.safira"
        minSdk = 26
        targetSdk = 28          // Android 9, o mesmo do tablet
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    testBuildType = "release"

    buildTypes {
        release {
            isMinifyEnabled = false
            // Uso pessoal, instalado por cabo: assina com a chave de testes deste PC.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // O modelo de voz ja e um zip: nao adianta comprimir de novo.
    androidResources { noCompress += "zip" }
    packaging { resources.excludes += "META-INF/**" }
    lint { checkReleaseBuilds = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    testImplementation("junit:junit:4.13.2")
}
