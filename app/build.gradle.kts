plugins {
    id("com.android.application")
}

android {
    namespace = "com.unique.select.notes"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.unique.select.notes"
        minSdk = 26
        targetSdk = 36
        versionCode = 19
        versionName = "2.6.3"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(fileTree("libs") { include("*.jar") })
}
