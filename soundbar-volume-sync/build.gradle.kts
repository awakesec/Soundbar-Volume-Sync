plugins { id("com.android.application") }

android {
    namespace = "app.soundbarvolumesync"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.soundbarvolumesync"
        minSdk = 33
        targetSdk = 34
        versionCode = 1
        versionName = "0.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies { testImplementation("junit:junit:4.13.2") }
