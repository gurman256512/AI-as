plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.example.snake"
    compileSdk = 35
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    defaultConfig {
        applicationId = "com.example.chessbluetooth"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.0"
    }
}
dependencies {
    implementation("com.github.bhlangonijr:chesslib:1.3.4")
}