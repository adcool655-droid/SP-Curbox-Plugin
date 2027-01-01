plugins { id("com.android.application") }

android {
    namespace = "dev.adcoller.spgoal"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.adcoller.spgoal"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    buildFeatures { aidl = true }
}
