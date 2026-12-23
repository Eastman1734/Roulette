import java.util.Properties

plugins { id("com.android.application") }

// The release key is kept outside the repository. Without it the build falls back to the debug key.
val signingDir = File(System.getProperty("user.home"), ".roulette-signing")
val signingFile = File(signingDir, "signing.properties")
android {
    namespace = "dev.roulette.watch"
    compileSdk = 36
    defaultConfig { applicationId = "dev.roulette.watch"; minSdk = 30; targetSdk = 36; versionCode = 4; versionName = "1.2" }
    signingConfigs {
        if (signingFile.isFile) create("release") {
            val p = Properties().apply { signingFile.inputStream().use { load(it) } }
            storeFile = File(signingDir, p.getProperty("storeFile"))
            storePassword = p.getProperty("password")
            keyAlias = p.getProperty("alias")
            keyPassword = p.getProperty("password")
        }
    }
    buildTypes { getByName("release") { signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
