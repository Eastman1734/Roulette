plugins { id("com.android.application") }
android {
    namespace = "dev.roulette.watch"
    compileSdk = 36
    defaultConfig { applicationId = "dev.roulette.watch"; minSdk = 30; targetSdk = 36; versionCode = 3; versionName = "1.1" }
    // Non-debuggable build for the release; signed with the local debug key for sideloading.
    buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("debug") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
