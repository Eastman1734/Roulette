plugins { id("com.android.application") }
android {
    namespace = "dev.roulette.watch"
    compileSdk = 36
    defaultConfig { applicationId = "dev.roulette.watch"; minSdk = 30; targetSdk = 36; versionCode = 1; versionName = "0.1-probe" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
