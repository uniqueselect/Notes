plugins {
    id("com.android.application")
}

android {
    namespace = "com.unique.select.notes"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.unique.select.notes"
        minSdk = 19
        targetSdk = 37
        versionCode = 83
        versionName = "3.0.27"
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
